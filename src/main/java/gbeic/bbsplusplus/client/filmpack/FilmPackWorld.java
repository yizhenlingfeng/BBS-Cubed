package gbeic.bbsplusplus.client.filmpack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import net.minecraft.world.level.storage.LevelStorage;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

record FilmPackWorld(Path root, String name)
{
    static final String ID_PATH = "bbs/cubed/world-id.json";
    static final String FILMS_PATH = "bbs/films/";
    static final String ASSETS_PATH = "bbs/assets/";
    static final String WORLD_PATH = "content/worlds/";
    static final String LEVEL = "level.dat";

    record Binding(UUID id, String name) {}
    record Level(String name, int dataVersion) {}
    record Snapshot(FilmPackWorld world, Binding binding, int dataVersion, Map<String, FilmPackScan.Stamp> files)
    {
        String prefix()
        {
            return WORLD_PATH + this.binding.id() + "/";
        }

        long bytes()
        {
            return this.files.values().stream().mapToLong(FilmPackScan.Stamp::size).sum();
        }

        void verify() throws IOException, InterruptedException
        {
            if (!this.files.equals(this.world.files()))
            {
                throw new FilmPackScan.Problem("source_changed", this.world.name());
            }
        }
    }

    Snapshot snapshot(Level level, FilmPackScan.Stamp saved) throws IOException, InterruptedException
    {
        Binding binding = new Binding(this.bind(), level.name());
        Map<String, FilmPackScan.Stamp> files = this.files();
        if (!saved.equals(files.get(LEVEL)) || !files.containsKey(ID_PATH))
        {
            throw new FilmPackScan.Problem("source_changed", this.name);
        }
        return new Snapshot(this, binding, level.dataVersion(), files);
    }

    FilmPackScan.Stamp levelStamp() throws IOException
    {
        return FilmPackScan.Stamp.read(this.root.resolve(LEVEL));
    }

    static Level readLevel(LevelStorage storage, Path root) throws IOException, InterruptedException
    {
        Path data = root.resolve(LEVEL);
        if (!Files.isRegularFile(data, LinkOption.NOFOLLOW_LINKS) || Files.size(data) > FilmPackArchive.MAX_MANIFEST_BYTES)
        {
            throw new FilmPackScan.Problem("world_save_failed", data.toString());
        }
        var levels = new LevelStorage.LevelList(List.of(new LevelStorage.LevelSave(root)));
        try
        {
            var summaries = storage.loadSummaries(levels).get(60, TimeUnit.SECONDS);
            if (summaries.size() == 1)
            {
                var summary = summaries.get(0);
                var info = summary.getVersionInfo();
                if (info != null && summary.isVersionAvailable() && !summary.requiresConversion())
                {
                    int version = FilmPackWorldVersion.dataVersion(info.getVersion());
                    if (version > 0)
                    {
                        return new Level(summary.getDisplayName(), version);
                    }
                }
            }
        }
        catch (ExecutionException | TimeoutException exception)
        {
            throw new IOException(data.toString(), exception);
        }
        throw new FilmPackScan.Problem("world_save_failed", data.toString());
    }

    private Map<String, FilmPackScan.Stamp> files() throws IOException, InterruptedException
    {
        Map<String, FilmPackScan.Stamp> files = new TreeMap<>();
        long[] total = {0};
        try
        {
            Files.walkFileTree(this.root, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attrs) throws IOException
                {
                    if (FilmPackWorld.this.root.equals(directory))
                    {
                        return FileVisitResult.CONTINUE;
                    }
                    return excludedFromSnapshot(relative(directory)) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException
                {
                    String name = relative(file);
                    if (excludedFromSnapshot(name))
                    {
                        return FileVisitResult.CONTINUE;
                    }
                    if (!attrs.isRegularFile() || attrs.isSymbolicLink())
                    {
                        throw new FilmPackScan.Problem("world_unreadable", file.toString());
                    }
                    total[0] += attrs.size();
                    if (files.size() >= FilmPackArchive.MAX_ENTRIES || attrs.size() > FilmPackArchive.MAX_FILE_BYTES
                        || total[0] > FilmPackArchive.MAX_TOTAL_BYTES)
                    {
                        throw new FilmPackScan.Problem("archive_limit", file.toString());
                    }
                    files.put(name, new FilmPackScan.Stamp(attrs.size(), attrs.lastModifiedTime(), attrs.fileKey()));
                    return FileVisitResult.CONTINUE;
                }

                private String relative(Path path) throws IOException
                {
                    if (Thread.currentThread().isInterrupted())
                    {
                        throw new java.io.InterruptedIOException();
                    }
                    return ModelPackPaths.relative(FilmPackWorld.this.root.relativize(path).toString().replace(File.separatorChar, '/'));
                }
            });
        }
        catch (java.io.InterruptedIOException exception)
        {
            throw new InterruptedException();
        }
        return Collections.unmodifiableMap(files);
    }

    private static boolean excludedFromSnapshot(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.equals("voxy") || lower.startsWith("voxy/") || excluded(path);
    }

    static boolean excluded(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.equals("bbs/films") || lower.startsWith(FILMS_PATH) || lower.matches("level[0-9]+[.]dat"))
        {
            return true;
        }
        for (String segment : lower.split("/"))
        {
            if (segment.equals("session.lock") || segment.endsWith(".tmp") || segment.endsWith(".temp")
                || segment.endsWith(".part") || segment.startsWith(".bbs-film-pack-"))
            {
                return true;
            }
        }
        return false;
    }

    private UUID bind() throws IOException
    {
        Path path = this.root.resolve(ID_PATH);
        Path folder = path.getParent();
        try
        {
            if (!Files.isDirectory(this.root, LinkOption.NOFOLLOW_LINKS))
            {
                throw new IOException(this.root.toString());
            }
            ensureDirectory(folder.getParent());
            ensureDirectory(folder);
            if (Files.exists(path, LinkOption.NOFOLLOW_LINKS))
            {
                return readId(path);
            }

            UUID id = UUID.randomUUID();
            JsonObject data = new JsonObject();
            data.addProperty("id", id.toString());
            Path temporary = Files.createTempFile(folder, ".world-id-", ".tmp");
            try
            {
                Files.writeString(temporary, data.toString(), StandardCharsets.UTF_8);
                Files.move(temporary, path);
            }
            catch (FileAlreadyExistsException exception)
            {
                id = readId(path);
            }
            finally
            {
                Files.deleteIfExists(temporary);
            }
            return id;
        }
        catch (IOException | RuntimeException exception)
        {
            throw new FilmPackScan.Problem("world_unreadable", path.toString());
        }
    }

    private static void ensureDirectory(Path path) throws IOException
    {
        try
        {
            Files.createDirectory(path);
        }
        catch (FileAlreadyExistsException exception)
        {
            if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
            {
                throw exception;
            }
        }
    }

    static UUID readId(Path path) throws IOException
    {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
        {
            throw new IOException(path.toString());
        }
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))
        {
            byte[] data = input.readNBytes(4097);
            if (data.length > 4096)
            {
                throw new IOException(path.toString());
            }
            String value = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject().get("id").getAsString();
            UUID id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value))
            {
                throw new IOException(path.toString());
            }
            return id;
        }
    }
}
