package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.BbsModelPackAccess;
import gbeic.bbsplusplus.client.modelpack.ModelPackArchive;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import gbeic.bbsplusplus.client.particlepack.ParticlePackFiles;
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
import java.util.List;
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

    record Result(Path films, Path models, Path particles) {}

    interface SourceCheck
    {
        void run() throws IOException, InterruptedException;
    }

    private FilmPackArchive()
    {}

    static Result write(Path destination, FilmPackScan.Report report, FilmPackWorld.Snapshot world, boolean withModels,
        ParticlePackFiles.Export particlePack, String minecraftVersion, String bbsVersion, SourceCheck check)
        throws IOException, InterruptedException
    {
        Path films = destination.toAbsolutePath().normalize();
        boolean withParticles = particlePack != null;
        checkTarget(films, withModels, withParticles, world == null ? null : world.world());
        Path models = withModels ? companion(films, "-models.zip") : null;
        Path particles = withParticles ? companion(films, "-particles.zip") : null;
        checkAssets(report);
        check.run();
        checkInterrupted();

        FilmPackManifest manifest = new FilmPackManifest(minecraftVersion, bbsVersion, report, world);
        Map<String, FilmPackScan.WorldStructure> structures = new LinkedHashMap<>();
        long bytes = report.bytes();
        for (var item : report.worldStructures().entrySet())
        {
            var file = item.getValue();
            if (world == null)
            {
                structures.put(manifest.structurePath(item.getKey()), file);
            }
            else
            {
                if (!file.path().equals(world.world().root().resolve(item.getKey()))
                    || !Objects.equals(file.stamp(), world.files().get(item.getKey())))
                {
                    throw new FilmPackScan.Problem("source_changed", file.id());
                }
                bytes -= file.stamp().size();
            }
        }
        if (world != null) bytes += world.bytes();
        int entries = report.films().size() + report.assetFiles().size() + structures.size()
            + (world == null ? 0 : world.files().size()) + 1;
        if (entries > MAX_ENTRIES || bytes > MAX_TOTAL_BYTES)
        {
            throw new FilmPackScan.Problem("archive_limit", films.toString());
        }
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

        for (var structure : structures.entrySet())
        {
            add(expected, layout, structure.getKey(), structure.getValue().stamp().size());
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
            writeFilms(staging.films, filmFiles, report.assetFiles(), structures, world, manifestBytes);
            verify(staging.films, expected, filmFiles, manifestBytes);
            Map<Path, Path> outputs = new LinkedHashMap<>();
            if (models != null)
            {
                var modelPack = ModelPackArchive.scanFiles(report.localModels(), modelSources(report), bbsVersion,
                    BbsModelPackAccess::isModelResource);
                ModelPackArchive.write(staging.models, modelPack, BbsModelPackAccess::isModelResource);
                outputs.put(staging.models, models);
            }
            if (particles != null)
            {
                checkInterrupted();
                particlePack.write(staging.particles);
                outputs.put(staging.particles, particles);
            }
            outputs.put(staging.films, films);
            checkAssets(report);
            if (world != null)
            {
                world.verify();
            }
            check.run();
            checkInterrupted();
            publish(outputs);
        }
        return new Result(films, models, particles);
    }

    static void checkTarget(Path target, boolean withModels, boolean withParticles, FilmPackWorld world) throws IOException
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
            requireAvailable(companion(path, "-models.zip"));
        }
        if (withParticles)
        {
            requireAvailable(companion(path, "-particles.zip"));
        }
    }

    private static Path companion(Path film, String suffix)
    {
        String name = film.getFileName().toString();
        return film.resolveSibling(name.substring(0, name.length() - 4) + suffix);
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
        Map<String, FilmPackScan.AssetFile> assets, Map<String, FilmPackScan.WorldStructure> structures,
        FilmPackWorld.Snapshot world, byte[] manifest) throws IOException, InterruptedException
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
            for (var entry : structures.entrySet())
            {
                var structure = entry.getValue();
                writeFile(zip, entry.getKey(), structure.path(), structure.stamp());
            }
            if (world != null)
            {
                for (var file : world.files().entrySet())
                {
                    writeFile(zip, world.prefix() + file.getKey(), world.world().root().resolve(file.getKey()), file.getValue());
                }
            }
        }
    }

    private static void writeFile(ZipArchiveOutputStream zip, String name, Path path, FilmPackScan.Stamp stamp)
        throws IOException, InterruptedException
    {
        checkInterrupted();
        checkStamp(stamp, path, name);
        openEntry(zip, name);
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))
        {
            copy(input, zip, stamp.size(), name);
        }
        zip.closeArchiveEntry();
        checkStamp(stamp, path, name);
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
        for (var structure : report.worldStructures().values())
        {
            checkStamp(structure.stamp(), structure.path(), structure.id());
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

    private static void publish(Map<Path, Path> outputs) throws IOException
    {
        Map<Path, FilmPackScan.Stamp> published = new LinkedHashMap<>();
        try
        {
            for (var output : outputs.entrySet())
            {
                Path target = output.getValue();
                FilmPackScan.Stamp stamp = FilmPackScan.Stamp.read(output.getKey());
                publish(output.getKey(), target);
                published.put(target, stamp);
            }
        }
        catch (IOException | RuntimeException exception)
        {
            for (var file : published.entrySet())
            {
                try
                {
                    if (file.getValue() != null && file.getValue().equals(FilmPackScan.Stamp.read(file.getKey())))
                    {
                        Files.delete(file.getKey());
                    }
                }
                catch (IOException | RuntimeException cleanup)
                {
                    exception.addSuppressed(cleanup);
                }
            }
            throw exception;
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
        private final Path particles;

        Staging(Path parent) throws IOException
        {
            this.directory = Files.createTempDirectory(parent, ".bbs-film-pack-");
            this.films = this.directory.resolve("films.zip");
            this.models = this.directory.resolve("models.zip");
            this.particles = this.directory.resolve("particles.zip");
        }

        @Override
        public void close() throws IOException
        {
            IOException failure = null;
            for (Path path : List.of(this.films, this.models, this.particles, this.directory))
            {
                try
                {
                    Files.deleteIfExists(path);
                }
                catch (IOException exception)
                {
                    if (failure == null)
                    {
                        failure = exception;
                    }
                    else
                    {
                        failure.addSuppressed(exception);
                    }
                }
            }
            if (failure != null)
            {
                throw failure;
            }
        }
    }
}
