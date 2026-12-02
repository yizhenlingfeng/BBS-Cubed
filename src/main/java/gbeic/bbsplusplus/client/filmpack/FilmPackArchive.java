package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.BbsModelPackAccess;
import gbeic.bbsplusplus.client.modelpack.ModelPackArchive;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import mchorse.bbs_mod.data.storage.DataStorage;
import org.apache.commons.compress.archivers.zip.Zip64Mode;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;

import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.zip.CheckedInputStream;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;

import static gbeic.bbsplusplus.client.modelpack.ModelPackManifest.MODELS_PATH;

final class FilmPackArchive
{
    static final int MAX_ENTRIES = 50_000;
    static final int MAX_MANIFEST_BYTES = 8 << 20;
    static final long MAX_FILE_BYTES = 32L << 30;
    static final long MAX_TOTAL_BYTES = 64L << 30;

    record Result(Path films, Path models) {}

    interface SourceCheck
    {
        void run() throws IOException, InterruptedException;
    }

    private FilmPackArchive()
    {}

    static Result write(Path destination, FilmPackScan.Report report, FilmPackWorld.Snapshot world, boolean withModels,
        String minecraftVersion, String bbsVersion, SourceCheck check) throws IOException, InterruptedException
    {
        Path films = destination.toAbsolutePath().normalize();
        Path models = withModels ? companion(films) : null;
        checkTarget(films, withModels, world == null ? null : world.world());
        checkAssets(report);
        check.run();
        checkInterrupted();

        long bytes = report.bytes() + (world == null ? 0 : world.bytes());
        int entries = report.films().size() + report.assetFiles().size() + (world == null ? 0 : world.files().size()) + 1;
        if (entries > MAX_ENTRIES || bytes > MAX_TOTAL_BYTES)
        {
            throw new FilmPackScan.Problem("archive_limit", films.toString());
        }
        FilmPackManifest manifest = new FilmPackManifest(minecraftVersion, bbsVersion, report, world);
        byte[] manifestBytes = manifest.encode();
        if (manifestBytes.length > MAX_MANIFEST_BYTES || bytes + manifestBytes.length > MAX_TOTAL_BYTES)
        {
            throw new FilmPackScan.Problem("archive_limit", FilmPackManifest.PATH);
        }
        Map<String, FilmPackScan.Film> filmFiles = new LinkedHashMap<>();
        Map<String, Long> expected = new LinkedHashMap<>();
        Map<String, String> layout = new HashMap<>();
        add(expected, layout, FilmPackManifest.PATH, manifestBytes.length);
        for (FilmPackScan.Film film : report.films())
        {
            String path = manifest.filmPath(film.entry().name());
            add(expected, layout, path, film.entry().bytes());
            filmFiles.put(path, film);
        }
        for (var asset : report.assetFiles().entrySet())
        {
            add(expected, layout, asset.getKey(), asset.getValue().stamp().size());
        }

        if (world != null)
        {
            for (var file : world.files().entrySet())
            {
                add(expected, layout, world.prefix() + file.getKey(), file.getValue().size());
            }
        }

        try (Staging staging = new Staging(films.getParent()))
        {
            writeFilms(staging.films, filmFiles, report.assetFiles(), world, manifestBytes);
            verify(staging.films, expected, filmFiles, manifestBytes);
            if (models != null)
            {
                var modelPack = ModelPackArchive.scanFiles(report.localModels(), modelSources(report), bbsVersion,
                    BbsModelPackAccess::isModelResource);
                ModelPackArchive.write(staging.models, modelPack, BbsModelPackAccess::isModelResource);
            }
            checkAssets(report);
            if (world != null)
            {
                world.verify();
            }
            check.run();
            checkInterrupted();
            if (models == null)
            {
                publish(staging.films, films);
            }
            else
            {
                FilmPackScan.Stamp stagedModel = FilmPackScan.Stamp.read(staging.models);
                publish(staging.models, models);
                try
                {
                    publish(staging.films, films);
                }
                catch (IOException exception)
                {
                    try
                    {
                        if (stagedModel != null && stagedModel.equals(FilmPackScan.Stamp.read(models)))
                        {
                            Files.delete(models);
                        }
                    }
                    catch (IOException cleanup)
                    {
                        exception.addSuppressed(cleanup);
                    }
                    throw exception;
                }
            }
        }
        return new Result(films, models);
    }

    static void checkTarget(Path target, boolean withModels, FilmPackWorld world) throws IOException
    {
        Path path = target.toAbsolutePath().normalize();
        String name = path.getFileName().toString();
        if (name.length() <= 4 || !name.regionMatches(true, name.length() - 4, ".zip", 0, 4))
        {
            throw new FilmPackScan.Problem("archive_invalid", name);
        }
        Path directory = path.getParent().toRealPath();
        if (world != null && directory.startsWith(world.root().toRealPath()))
        {
            throw new FilmPackScan.Problem("target_inside_world", path.toString());
        }
        requireAvailable(path);
        if (withModels)
        {
            requireAvailable(companion(path));
        }
    }

    private static Path companion(Path film)
    {
        String name = film.getFileName().toString();
        return film.resolveSibling(name.substring(0, name.length() - 4) + "-models.zip");
    }

    private static Map<String, Path> modelSources(FilmPackScan.Report report)
    {
        Map<String, Path> files = new LinkedHashMap<>();
        for (var entry : report.assetFiles().entrySet())
        {
            String path = entry.getKey();
            for (int end = path.lastIndexOf('/'); end > MODELS_PATH.length(); end = path.lastIndexOf('/', end - 1))
            {
                if (path.startsWith(MODELS_PATH) && report.localModels().contains(path.substring(MODELS_PATH.length(), end)))
                {
                    files.put(path, entry.getValue().path());
                    break;
                }
            }
        }
        return files;
    }

    static void add(Map<String, Long> expected, Map<String, String> layout, String path, long bytes) throws IOException
    {
        ModelPackPaths.relative(path);
        if (bytes < 0 || bytes > MAX_FILE_BYTES)
        {
            throw new FilmPackScan.Problem("archive_limit", path);
        }
        if (expected.putIfAbsent(path, bytes) != null)
        {
            throw new FilmPackScan.Problem("path_conflict", path);
        }
        String folder = path;
        while (true)
        {
            String previous = layout.putIfAbsent(ModelPackPaths.fold(folder), folder);
            if (previous != null && (!previous.equals(folder) || folder.equals(path) || expected.containsKey(folder)))
            {
                throw new FilmPackScan.Problem("path_conflict", path);
            }
            int slash = folder.lastIndexOf('/');
            if (slash < 0)
            {
                break;
            }
            folder = folder.substring(0, slash);
        }
    }

    private static void writeFilms(Path archive, Map<String, FilmPackScan.Film> films,
        Map<String, FilmPackScan.AssetFile> assets, FilmPackWorld.Snapshot world, byte[] manifest) throws IOException, InterruptedException
    {
        try (ZipArchiveOutputStream zip = new ZipArchiveOutputStream(archive.toFile()))
        {
            zip.setEncoding(StandardCharsets.UTF_8.name());
            zip.setUseZip64(Zip64Mode.AsNeeded);
            openEntry(zip, FilmPackManifest.PATH);
            zip.write(manifest);
            zip.closeArchiveEntry();
            for (var film : films.entrySet())
            {
                checkInterrupted();
                openEntry(zip, film.getKey());
                FilmPackScan.writeFilm(new FilterOutputStream(zip)
                {
                    @Override
                    public void write(byte[] buffer, int offset, int length) throws IOException
                    {
                        this.out.write(buffer, offset, length);
                    }

                    @Override
                    public void close()
                    {}
                }, film.getValue().data());
                zip.closeArchiveEntry();
            }
            for (var entry : assets.entrySet())
            {
                checkInterrupted();
                FilmPackScan.AssetFile asset = entry.getValue();
                checkAsset(asset);
                openEntry(zip, entry.getKey());
                try (InputStream in = Files.newInputStream(asset.path(), LinkOption.NOFOLLOW_LINKS))
                {
                    copy(in, zip, asset.stamp().size(), asset.link().toString());
                }
                zip.closeArchiveEntry();
                checkAsset(asset);
            }
            if (world != null)
            {
                for (var file : world.files().entrySet())
                {
                    checkInterrupted();
                    String name = world.prefix() + file.getKey();
                    Path path = world.world().root().resolve(file.getKey());
                    checkStamp(file.getValue(), path, name);
                    openEntry(zip, name);
                    try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))
                    {
                        copy(input, zip, file.getValue().size(), name);
                    }
                    zip.closeArchiveEntry();
                    checkStamp(file.getValue(), path, name);
                }
            }
        }
    }

    private static void openEntry(ZipArchiveOutputStream zip, String name) throws IOException
    {
        ZipArchiveEntry entry = new ZipArchiveEntry(name);
        entry.setUnixMode(0100644);
        zip.putArchiveEntry(entry);
    }

    private static void verify(Path path, Map<String, Long> expected, Map<String, FilmPackScan.Film> films, byte[] manifest)
        throws IOException, InterruptedException
    {
        Map<String, Long> remaining = new HashMap<>(expected);
        try (ZipFile zip = new ZipFile(path.toFile(), StandardCharsets.UTF_8.name(), false))
        {
            var entries = zip.getEntries();
            while (entries.hasMoreElements())
            {
                checkInterrupted();
                ZipArchiveEntry entry = entries.nextElement();
                String name = entry.getName();
                Long bytes = remaining.remove(name);
                if (bytes == null || entry.getSize() != bytes || (entry.getUnixMode() & 0170000) != 0100000
                    || !zip.canReadEntryData(entry) || !Arrays.equals(entry.getRawName(), name.getBytes(StandardCharsets.UTF_8)))
                {
                    throw new FilmPackScan.Problem("archive_invalid", name);
                }
                try (var input = new CheckedInputStream(zip.getInputStream(entry), new CRC32()))
                {
                    if (name.equals(FilmPackManifest.PATH))
                    {
                        if (!Arrays.equals(manifest, input.readNBytes(manifest.length + 1)))
                        {
                            throw new FilmPackScan.Problem("archive_invalid", name);
                        }
                    }
                    else
                    {
                        copy(input, OutputStream.nullOutputStream(), bytes, name);
                    }
                    if (entry.getCrc() != input.getChecksum().getValue())
                    {
                        throw new FilmPackScan.Problem("archive_invalid", name);
                    }
                }
                FilmPackScan.Film film = films.get(name);
                if (film != null)
                {
                    try (var input = new GZIPInputStream(zip.getInputStream(entry)))
                    {
                        var data = DataStorage.readFromStream(new FilterInputStream(input)
                        {
                            @Override
                            public void close()
                            {}
                        });
                        if (!film.data().equals(data) || input.read() != -1)
                        {
                            throw new FilmPackScan.Problem("archive_invalid", name);
                        }
                    }
                }
            }
            if (!remaining.isEmpty())
            {
                throw new FilmPackScan.Problem("archive_invalid", remaining.keySet().iterator().next());
            }
        }
    }

    static void copy(InputStream in, OutputStream out, long bytes, String name) throws IOException, InterruptedException
    {
        byte[] buffer = new byte[64 * 1024];
        long size = 0;
        int count;
        while ((count = in.read(buffer)) != -1)
        {
            checkInterrupted();
            size += count;
            if (size > bytes)
            {
                throw new FilmPackScan.Problem("size_changed", name);
            }
            out.write(buffer, 0, count);
        }
        if (size != bytes)
        {
            throw new FilmPackScan.Problem("size_changed", name);
        }
    }

    static void checkAssets(FilmPackScan.Report report) throws IOException
    {
        for (var file : report.assetFiles().values())
        {
            checkAsset(file);
        }
    }

    private static void checkAsset(FilmPackScan.AssetFile file) throws IOException
    {
        checkStamp(file.stamp(), file.path(), file.link().toString());
    }

    private static void checkStamp(FilmPackScan.Stamp stamp, Path path, String name) throws IOException
    {
        if (!Objects.equals(stamp, FilmPackScan.Stamp.read(path)))
        {
            throw new FilmPackScan.Problem("source_changed", name);
        }
    }

    static void checkInterrupted() throws InterruptedException
    {
        if (Thread.currentThread().isInterrupted())
        {
            throw new InterruptedException();
        }
    }

    private static void requireAvailable(Path path) throws IOException
    {
        ModelPackPaths.relative(path.getFileName().toString());
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS))
        {
            throw new FilmPackScan.Problem("target_conflict", path.toString());
        }
    }

    private static void publish(Path staged, Path target) throws IOException
    {
        try
        {
            Files.move(staged, target);
        }
        catch (FileAlreadyExistsException exception)
        {
            throw new FilmPackScan.Problem("target_conflict", target.toString());
        }
    }

    private static final class Staging implements AutoCloseable
    {
        private final Path directory;
        private final Path films;
        private final Path models;

        Staging(Path parent) throws IOException
        {
            this.directory = Files.createTempDirectory(parent, ".bbs-film-pack-");
            this.films = this.directory.resolve("films.zip");
            this.models = this.directory.resolve("models.zip");
        }

        @Override
        public void close() throws IOException
        {
            try
            {
                Files.deleteIfExists(this.films);
            }
            finally
            {
                try
                {
                    Files.deleteIfExists(this.models);
                }
                finally
                {
                    Files.deleteIfExists(this.directory);
                }
            }
        }
    }
}
