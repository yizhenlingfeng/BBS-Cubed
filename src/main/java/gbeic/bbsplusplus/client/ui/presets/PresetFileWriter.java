package gbeic.bbsplusplus.client.ui.presets;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.IOUtils;
import net.minecraft.client.MinecraftClient;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class PresetFileWriter
{
    static final String STAGED_SUFFIX = ".bbspp-autosave";

    static final class Write
    {
        private volatile boolean cancelled;
        private MapType committed;

        synchronized MapType cancel()
        {
            this.cancelled = true;
            return this.committed;
        }

        boolean isCancelled()
        {
            return this.cancelled;
        }
    }

    private record FileStamp(FileTime modified, long size, Object key)
    {
        static FileStamp read(Path path) throws IOException
        {
            try
            {
                BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);

                return new FileStamp(attributes.lastModifiedTime(), attributes.size(), attributes.fileKey());
            }
            catch (NoSuchFileException e)
            {
                return null;
            }
        }
    }

    private static final Map<Path, FileStamp> writtenFiles = new ConcurrentHashMap<>();
    private static final ExecutorService writer = Executors.newSingleThreadExecutor(runnable ->
    {
        Thread thread = new Thread(runnable, "bbspp-preset-autosave");
        thread.setDaemon(true);
        return thread;
    });

    private PresetFileWriter()
    {}

    static void submit(MinecraftClient client, Write job, Path path, Link link, String name,
        Supplier<MapType> snapshot, Consumer<MapType> complete)
    {
        writer.execute(() ->
        {
            MapType result = null;

            try
            {
                result = write(job, path, link, name, snapshot);
            }
            catch (Exception e)
            {
                if (!job.isCancelled())
                {
                    BBSPlusPlusMod.LOGGER.warn("Could not auto-save preset {}", path, e);
                }
            }

            MapType group = result;
            client.execute(() -> complete.accept(group));
        });
    }

    private static MapType write(Write job, Path path, Link link, String name, Supplier<MapType> snapshot) throws IOException
    {
        if (job.cancelled)
        {
            return null;
        }

        FileStamp expected = FileStamp.read(path);
        MapType group = readGroup(path, link, expected);
        if (!group.has(name))
        {
            return group;
        }

        MapType data = snapshot.get();
        if (BaseType.equals(group.get(name), data))
        {
            return group;
        }

        group.put(name, data);
        Path staged = path.resolveSibling(path.getFileName() + STAGED_SUFFIX);
        try
        {
            DataToString.write(staged.toFile(), group, true);
            FileStamp stamp = FileStamp.read(staged);
            /* A deliberate manual save can supersede this job without waiting for encoding or fsync. */
            synchronized (job)
            {
                if (job.cancelled)
                {
                    return null;
                }
                if (!Objects.equals(expected, FileStamp.read(path)))
                {
                    throw new IOException("The preset file changed before the automatic save completed");
                }

                try
                {
                    Files.move(staged, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                }
                catch (AtomicMoveNotSupportedException e)
                {
                    Files.move(staged, path, StandardCopyOption.REPLACE_EXISTING);
                }

                job.committed = group;
                if (stamp != null)
                {
                    writtenFiles.put(path, stamp);
                }
            }

            return group;
        }
        finally
        {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(staged.resolveSibling(staged.getFileName() + ".tmp"));
        }
    }

    private static MapType readGroup(Path path, Link link, FileStamp expected) throws IOException
    {
        BaseType data;
        if (expected != null)
        {
            data = DataToString.read(path.toFile());
        }
        else
        {
            try (var input = BBSMod.getProvider().getAsset(link))
            {
                data = DataToString.mapFromString(IOUtils.readText(input));
            }
            catch (FileNotFoundException e)
            {
                return new MapType();
            }
        }
        if (!(data instanceof MapType map))
        {
            throw new IOException("Invalid preset group " + link);
        }

        return map;
    }

    static void onFileChanged(Path path, Runnable invalidate)
    {
        Path absolute = path.toAbsolutePath().normalize();
        if (!writtenFiles.containsKey(absolute))
        {
            invalidate.run();
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        writer.execute(() ->
        {
            FileStamp written = writtenFiles.get(absolute);
            try
            {
                if (written != null && written.equals(FileStamp.read(absolute)))
                {
                    return;
                }
            }
            catch (IOException ignored)
            {}

            if (written != null)
            {
                writtenFiles.remove(absolute, written);
            }
            client.execute(invalidate);
        });
    }
}
