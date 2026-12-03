package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.ModelPackManifest;
import gbeic.bbsplusplus.client.particlepack.ParticlePackArchive;
import net.minecraft.world.level.storage.LevelStorage;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.CheckedInputStream;
import java.util.zip.CRC32;

final class FilmPackImport
{
    enum Format { FILM, MODEL, PARTICLE }

    record Archive(Format format, Inspection film) {}
    record FileEntry(String target, long size, long crc, boolean world) {}
    record Inspection(FilmPackImportManifest manifest, Map<String, FileEntry> entries, FilmPackScan.Stamp stamp) {}
    record Staged(Path root, Path world, Path saves, FilmPackImportManifest manifest) implements AutoCloseable
    {
        Path publish() throws IOException
        {
            String stem = saveName(this.manifest.binding());
            for (int index = 1; ; index++)
            {
                Path target = this.saves.resolve(index == 1 ? stem : stem + "-" + index);
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
                {
                    continue;
                }
                try
                {
                    return Files.move(this.world, target);
                }
                catch (IOException exception)
                {
                    if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS))
                    {
                        throw exception;
                    }
                }
            }
        }

        @Override
        public void close() throws IOException
        {
            Files.walkFileTree(this.root, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
                {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path folder, IOException error) throws IOException
                {
                    if (error != null) throw error;
                    Files.delete(folder);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    private FilmPackImport()
    {}

    static Archive inspectArchive(Path archive) throws IOException, InterruptedException
    {
        try (ZipFile zip = open(archive))
        {
            return inspectArchive(archive, zip);
        }
    }

    private static Archive inspectArchive(Path archive, ZipFile zip) throws IOException, InterruptedException
    {
        FilmPackScan.Stamp stamp = FilmPackScan.Stamp.read(archive);
        var manifests = zip.getEntries(FilmPackManifest.PATH).iterator();
        FilmPackImportManifest.require(manifests.hasNext(), FilmPackManifest.PATH);
        ZipArchiveEntry header = manifests.next();
        FilmPackImportManifest.require(!manifests.hasNext(), FilmPackManifest.PATH);
        validateEntry(zip, header);
        if (header.getSize() > FilmPackArchive.MAX_MANIFEST_BYTES)
        {
            throw new FilmPackScan.Problem("archive_limit", FilmPackManifest.PATH);
        }
        var buffer = new ByteArrayOutputStream((int) header.getSize());
        copy(zip, header, buffer);
        var reader = new InputStreamReader(new ByteArrayInputStream(buffer.toByteArray()), StandardCharsets.UTF_8.newDecoder());
        var root = ModelPackManifest.readRoot(reader);
        String format = FilmPackImportManifest.string(root, "format");
        if (ModelPackManifest.FORMAT.equals(format))
        {
            return new Archive(Format.MODEL, null);
        }
        if (ParticlePackArchive.FORMAT.equals(format))
        {
            return new Archive(Format.PARTICLE, null);
        }
        if (!FilmPackManifest.FORMAT.equals(format))
        {
            throw new FilmPackScan.Problem("import_format", format);
        }
        FilmPackImportManifest manifest = FilmPackImportManifest.read(root);
        Map<String, Long> sizes = new HashMap<>();
        Map<String, String> layout = new HashMap<>();
        Map<String, FileEntry> entries = new LinkedHashMap<>();
        Map<String, FileEntry> targets = new HashMap<>();
        Map<String, Long> targetSizes = new HashMap<>();
        Map<String, String> targetLayout = new HashMap<>();
        FilmPackArchive.add(sizes, layout, FilmPackManifest.PATH, header.getSize());
        long total = header.getSize();
        long worldBytes = 0;
        int worldFiles = 0;
        var files = zip.getEntries();
        while (files.hasMoreElements())
        {
            FilmPackArchive.checkInterrupted();
            ZipArchiveEntry entry = files.nextElement();
            String path = entry.getName();
            if (path.equals(FilmPackManifest.PATH)) continue;
            long bytes = entry.getSize();
            validateEntry(zip, entry);
            FilmPackArchive.add(sizes, layout, path, bytes);
            total += bytes;
            if (sizes.size() > FilmPackArchive.MAX_ENTRIES || total > FilmPackArchive.MAX_TOTAL_BYTES)
            {
                throw new FilmPackScan.Problem("archive_limit", path);
            }

            boolean world = path.startsWith(manifest.worldPrefix());
            String target;
            if (world)
            {
                target = path.substring(manifest.worldPrefix().length());
                FilmPackImportManifest.require(!FilmPackWorld.excluded(target), path);
                worldFiles++;
                worldBytes += bytes;
            }
            else
            {
                FilmPackImportManifest.Content content = manifest.files().get(path);
                FilmPackImportManifest.require(content != null && content.bytes() == bytes, path);
                target = content.target();
            }
            FileEntry file = new FileEntry(target, bytes, entry.getCrc(), world);
            entries.put(path, file);
            if (target != null)
            {
                FileEntry previous = targets.putIfAbsent(target, file);
                if (previous == null)
                {
                    FilmPackArchive.add(targetSizes, targetLayout, target, bytes);
                }
                else if (previous.world == world || previous.size != bytes || previous.crc != entry.getCrc())
                {
                    throw new FilmPackScan.Problem("path_conflict", target);
                }
            }
        }
        FilmPackImportManifest.require(worldFiles == manifest.worldFiles() && worldBytes == manifest.worldBytes()
            && entries.size() == worldFiles + manifest.files().size() && entries.keySet().containsAll(manifest.files().keySet())
            && (manifest.binding() == null || (entries.containsKey(manifest.worldPrefix() + FilmPackWorld.LEVEL)
                && entries.containsKey(manifest.worldPrefix() + FilmPackWorld.ID_PATH))), FilmPackManifest.PATH);
        checkStamp(archive, stamp);
        return new Archive(Format.FILM, new Inspection(manifest, Collections.unmodifiableMap(entries), stamp));
    }

    static Staged stage(Path archive, Inspection expected, LevelStorage storage) throws IOException, InterruptedException
    {
        var manifest = expected.manifest();
        if (manifest.binding() == null)
        {
            throw new FilmPackScan.Problem("import_no_world", archive.toString());
        }
        if (manifest.dataVersion() > FilmPackWorldVersion.currentDataVersion())
        {
            throw new FilmPackScan.Problem("import_world_version", Integer.toString(manifest.dataVersion()));
        }
        return stage(archive, expected, storage, true);
    }

    static Staged stageFilms(Path archive, Inspection expected, LevelStorage storage) throws IOException, InterruptedException
    {
        return stage(archive, expected, storage, false);
    }

    private static Staged stage(Path archive, Inspection expected, LevelStorage storage, boolean includeWorld)
        throws IOException, InterruptedException
    {
        checkStamp(archive, expected.stamp());
        try (ZipFile zip = open(archive))
        {
            Inspection actual = inspectArchive(archive, zip).film();
            if (!expected.equals(actual))
            {
                throw new FilmPackScan.Problem("import_changed", archive.toString());
            }
            Path saves = Files.createDirectories(storage.getSavesDirectory()).toRealPath();
            Path staging = Files.createTempDirectory(saves, ".bbs-film-pack-import-");
            Staged result = new Staged(staging, staging.resolve("world"), saves, actual.manifest());
            try
            {
                Files.createDirectory(result.world());
                Set<String> films = actual.manifest().files().values().stream()
                    .map(FilmPackImportManifest.Content::target)
                    .filter(path -> path != null && path.startsWith(FilmPackWorld.FILMS_PATH))
                    .map(path -> path.substring(FilmPackWorld.FILMS_PATH.length(), path.length() - ".dat".length()))
                    .collect(Collectors.toSet());
                for (var item : actual.entries().entrySet())
                {
                    FilmPackArchive.checkInterrupted();
                    if (includeWorld || !item.getValue().world())
                    {
                        restore(zip, item.getKey(), item.getValue(), result, films);
                    }
                }
                if (includeWorld)
                {
                    FilmPackWorld.Level level = FilmPackWorld.readLevel(storage, result.world());
                    FilmPackImportManifest.require(level.dataVersion() == actual.manifest().dataVersion(), FilmPackWorld.LEVEL);
                    var worldId = FilmPackWorld.readId(result.world().resolve(FilmPackWorld.ID_PATH));
                    FilmPackImportManifest.require(worldId.equals(actual.manifest().binding().id()), FilmPackWorld.ID_PATH);
                }
                checkStamp(archive, expected.stamp());
                return result;
            }
            catch (IOException | InterruptedException | RuntimeException exception)
            {
                try
                {
                    result.close();
                }
                catch (IOException cleanup)
                {
                    exception.addSuppressed(cleanup);
                }
                throw exception;
            }
        }
    }

    private static void restore(ZipFile zip, String name, FileEntry file, Staged staging, Set<String> films) throws IOException, InterruptedException
    {
        ZipArchiveEntry entry = zip.getEntry(name);
        if (file.target == null)
        {
            copy(zip, entry, OutputStream.nullOutputStream());
            return;
        }
        Path target = staging.world.resolve(file.target);
        Files.createDirectories(target.getParent());
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
        {
            Path duplicate = Files.createTempFile(staging.root, "asset-", ".tmp");
            try
            {
                try (var out = Files.newOutputStream(duplicate))
                {
                    copy(zip, entry, out);
                }
                if (Files.mismatch(target, duplicate) != -1)
                {
                    throw new FilmPackScan.Problem("path_conflict", file.target);
                }
            }
            finally
            {
                Files.deleteIfExists(duplicate);
            }
            return;
        }
        try (var out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE))
        {
            copy(zip, entry, out);
        }
        if (file.target.startsWith(FilmPackWorld.FILMS_PATH))
        {
            var links = staging.manifest.filmLinks().getOrDefault(name, Map.of());
            FilmPackFilmData.restore(target, staging.manifest.sourceScope(), films, links);
        }
    }

    private static ZipFile open(Path archive) throws IOException
    {
        return new ZipFile(archive.toFile(), StandardCharsets.UTF_8.name(), false);
    }

    private static void validateEntry(ZipFile zip, ZipArchiveEntry entry) throws IOException
    {
        int type = entry.getUnixMode() & 0170000;
        String name = entry.getName();
        FilmPackImportManifest.require(!entry.isDirectory() && (type == 0 || type == 0100000)
            && entry.getSize() >= 0 && entry.getCrc() >= 0 && zip.canReadEntryData(entry)
            && Arrays.equals(entry.getRawName(), name.getBytes(StandardCharsets.UTF_8)), name);
    }

    private static void copy(ZipFile zip, ZipArchiveEntry entry, OutputStream out) throws IOException, InterruptedException
    {
        try (var input = new CheckedInputStream(zip.getInputStream(entry), new CRC32()))
        {
            FilmPackArchive.copy(input, out, entry.getSize(), entry.getName());
            FilmPackImportManifest.require(input.getChecksum().getValue() == entry.getCrc(), entry.getName());
        }
    }

    private static void checkStamp(Path archive, FilmPackScan.Stamp expected) throws IOException
    {
        if (expected == null || !Objects.equals(expected, FilmPackScan.Stamp.read(archive)))
        {
            throw new FilmPackScan.Problem("import_changed", archive.toString());
        }
    }

    private static String saveName(FilmPackWorld.Binding binding)
    {
        String name = binding.name().replaceAll("[^\\p{L}\\p{N} _.-]", "_").strip();
        int end = name.offsetByCodePoints(0, Math.min(name.codePointCount(0, name.length()), 48));
        name = name.substring(0, end).replaceAll("[. ]+$", "");
        return "BBS-" + (name.isEmpty() ? binding.id().toString().substring(0, 8) : name);
    }
}
