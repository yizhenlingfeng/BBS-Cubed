package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.level.storage.LevelStorage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

record FilmPackImportTarget(String directory, String name, FilmPackScan.Stamp levelStamp, UUID worldId)
{
    record Result(int imported, int skipped) {}

    static List<FilmPackImportTarget> list(LevelStorage storage) throws Exception
    {
        if (Files.notExists(storage.getSavesDirectory())) return List.of();
        Path saves = storage.getSavesDirectory().toRealPath();
        var summaries = storage.loadSummaries(storage.getLevelList()).get(60, TimeUnit.SECONDS);
        List<FilmPackImportTarget> worlds = new ArrayList<>();
        for (var summary : summaries)
        {
            var version = summary.getVersionInfo();
            if (summary.isLocked() || summary.requiresConversion() || !summary.isVersionAvailable() || version == null
                || FilmPackWorldVersion.dataVersion(version.getVersion()) > FilmPackWorldVersion.currentDataVersion())
            {
                continue;
            }
            String directory = summary.getName();
            try
            {
                Path root = worldDirectory(saves, directory);
                var stamp = FilmPackScan.Stamp.read(root.resolve(FilmPackWorld.LEVEL));
                if (stamp != null)
                {
                    worlds.add(new FilmPackImportTarget(directory, summary.getDisplayName(), stamp, readWorldId(root)));
                }
            }
            catch (IOException ignored)
            {
                // The save may have been removed or replaced while Minecraft was reading its summary.
            }
        }
        return List.copyOf(worlds);
    }

    private static UUID readWorldId(Path root)
    {
        Path marker = root.resolve(FilmPackWorld.ID_PATH);
        try
        {
            if (Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS) && marker.toRealPath().equals(marker))
            {
                return FilmPackWorld.readId(marker);
            }
        }
        catch (IOException | RuntimeException ignored)
        {
            // An invalid optional marker still permits manual selection of the save.
        }
        return null;
    }

    private static Path worldDirectory(Path saves, String directory) throws IOException
    {
        Path root = saves.resolve(directory).normalize();
        if (!saves.equals(root.getParent()) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)
            || !root.toRealPath().equals(root))
        {
            throw new FilmPackScan.Problem("import_target_changed", directory);
        }
        return root;
    }

    Result install(LevelStorage storage, FilmPackImport.Staged staged) throws Exception
    {
        this.verify(worldDirectory(staged.saves(), this.directory));
        try (var session = storage.createSession(this.directory))
        {
            Path root = worldDirectory(staged.saves(), this.directory);
            if (!root.equals(session.getDirectory(WorldSavePath.ROOT).toRealPath()))
            {
                throw new FilmPackScan.Problem("import_target_changed", this.name);
            }
            this.verify(root);
            Set<Path> skipped = new HashSet<>();
            int imported = 0;
            for (String path : staged.filmTargets())
            {
                FilmPackArchive.checkInterrupted();
                Path relative = Path.of(path);
                requireSafeParents(root, relative.getParent());
                Path existing = root.resolve(relative);
                if (Files.notExists(existing, LinkOption.NOFOLLOW_LINKS))
                {
                    imported++;
                }
                else if (Files.isRegularFile(existing, LinkOption.NOFOLLOW_LINKS) && existing.toRealPath().equals(existing))
                {
                    skipped.add(relative);
                }
                else
                {
                    throw new FilmPackScan.Problem("path_conflict", path);
                }
            }
            Result result = new Result(imported, skipped.size());
            if (imported == 0) return result;

            if (Files.isDirectory(staged.world().resolve(FilmPackWorld.ASSETS_PATH)))
            {
                Path marker = Path.of(FilmPackWorld.ID_PATH);
                requireSafeParents(root, marker.getParent());
                Path existing = root.resolve(marker);
                if (Files.notExists(existing, LinkOption.NOFOLLOW_LINKS))
                {
                    // BBS 2.7 enables the local assets directory only in a Cubed world.
                    new FilmPackWorld(staged.world(), this.name).bind();
                }
                else if (readWorldId(root) == null)
                {
                    throw new FilmPackScan.Problem("path_conflict", FilmPackWorld.ID_PATH);
                }
            }
            publish(staged.world(), root, skipped);
            return result;
        }
    }

    private void verify(Path root) throws IOException
    {
        if (!this.levelStamp.equals(FilmPackScan.Stamp.read(root.resolve(FilmPackWorld.LEVEL))))
        {
            throw new FilmPackScan.Problem("import_target_changed", this.name);
        }
    }

    private static void publish(Path staged, Path root, Set<Path> skipped) throws IOException, InterruptedException
    {
        var additions = new LinkedHashMap<Path, Path>();
        try (var files = Files.walk(staged))
        {
            for (Path source : (Iterable<Path>) files::iterator)
            {
                FilmPackArchive.checkInterrupted();
                if (!Files.isRegularFile(source)) continue;
                Path relative = staged.relativize(source);
                if (skipped.contains(relative)) continue;
                Path target = root.resolve(relative);
                requireSafeParents(root, relative.getParent());
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
                {
                    if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || !target.toRealPath().equals(target)
                        || Files.mismatch(source, target) != -1)
                    {
                        throw new FilmPackScan.Problem("path_conflict", relative.toString());
                    }
                }
                else
                {
                    additions.put(source, target);
                }
            }
        }

        List<Path> published = new ArrayList<>();
        try
        {
            for (var addition : additions.entrySet())
            {
                FilmPackArchive.checkInterrupted();
                Path target = addition.getValue();
                createParents(root, root.relativize(target.getParent()), published);
                Files.move(addition.getKey(), target);
                published.add(target);
            }
        }
        catch (IOException | InterruptedException | RuntimeException exception)
        {
            for (int i = published.size() - 1; i >= 0; i--)
            {
                try
                {
                    Files.deleteIfExists(published.get(i));
                }
                catch (IOException cleanup)
                {
                    exception.addSuppressed(cleanup);
                    BBSPlusPlusMod.LOGGER.warn("Could not roll back film pack addition {}", published.get(i), cleanup);
                }
            }
            throw exception;
        }
    }

    private static void requireSafeParents(Path root, Path parents) throws IOException
    {
        Path path = root;
        for (Path component : parents)
        {
            path = path.resolve(component);
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) break;
            requireDirectory(path);
        }
    }

    private static void createParents(Path root, Path parents, List<Path> published) throws IOException
    {
        Path path = root;
        for (Path component : parents)
        {
            path = path.resolve(component);
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS))
            {
                Files.createDirectory(path);
                published.add(path);
            }
            requireDirectory(path);
        }
    }

    private static void requireDirectory(Path path) throws IOException
    {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path))
        {
            throw new FilmPackScan.Problem("path_conflict", path.toString());
        }
    }
}
