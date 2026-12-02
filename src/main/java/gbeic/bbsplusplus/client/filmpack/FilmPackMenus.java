package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import gbeic.bbsplusplus.client.ui.film.FilmLibrarySelection;
import gbeic.bbsplusplus.client.ui.film.FilmLibrarySupport;
import gbeic.bbsplusplus.settings.CubedAddonState;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.MenuIcon;
import mchorse.bbs_mod.ui.utils.context.MenuVerb;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.repos.IRepository;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.WorldSavePath;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

public final class FilmPackMenus
{
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task ->
    {
        Thread thread = new Thread(task, "BBS film packs");
        thread.setDaemon(true);
        return thread;
    });

    private FilmPackMenus()
    {}

    public static void addExport(ContextMenuManager menu, UIElement origin, FilmLibrarySupport support,
        FilmLibrarySelection selection, DataPath clicked)
    {
        Object world = FilmLibrarySupport.worldSession();
        if (!CubedAddonState.isEnabled() || selection == null || selection.bind(world) || !selection.hasGroup(clicked))
        {
            return;
        }
        UIContext context = origin.getContext();
        menu.icons.add(new MenuIcon(Icons.UPLOAD, UIFilmPackPreview.key("export"), MenuVerb.Slot.COMMON, () ->
        {
            if (origin.getContext() == context && UIScreen.getCurrentMenu() == context.menu
                && CubedAddonState.isEnabled() && world == FilmLibrarySupport.worldSession())
            {
                List<String> paths = selection.group(clicked);
                if (!paths.isEmpty())
                {
                    new Session(context, support, world, paths).start();
                }
            }
        }));
    }

    private record Stamp(long size, FileTime modified, Object key)
    {
        static Stamp read(Path file) throws IOException
        {
            BasicFileAttributes attributes = FilmPackScan.attributes(file);
            return attributes == null ? null : new Stamp(attributes.size(), attributes.lastModifiedTime(), attributes.fileKey());
        }
    }

    private static final class Session implements FilmPackScan.Source
    {
        private final MinecraftClient client = MinecraftClient.getInstance();
        private final UIContext context;
        private final FilmLibrarySupport support;
        private final Object world;
        private final String worldName;
        private final List<String> paths;
        private final IRepository<? extends ValueGroup> repository;
        private final Path folder;
        private final String openId;
        private final MapType openData;
        private final UIFilmPackPreview preview;
        private final Map<String, Stamp> readStamps = new LinkedHashMap<>();
        private Map<String, MapType> remoteSnapshots;
        private volatile boolean closed;

        Session(UIContext context, FilmLibrarySupport support, Object world, List<String> paths)
        {
            this.context = context;
            this.support = support;
            this.world = world;
            this.paths = paths;
            this.repository = support.getPanel().getType().getRepository();
            File directory = this.repository.getFolder();
            this.folder = directory == null ? null : directory.toPath().toAbsolutePath().normalize();
            ValueGroup open = support.getPanel().getData();
            this.openId = open == null ? null : open.getId();
            this.openData = open == null ? null : snapshot(open);
            this.preview = new UIFilmPackPreview(paths.size());
            var server = this.client.getServer();
            var remote = this.client.getCurrentServerEntry();
            this.worldName = server != null ? server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().getFileName().toString()
                : remote != null ? remote.address : "";
        }

        void start()
        {
            BbsDialogs.openOverlay(this.context, this.preview, 0.82F, 0.86F);
            Future<?> task = WORKER.submit(this::run);
            this.preview.onClose(event ->
            {
                this.closed = true;
                task.cancel(true);
            });
        }

        private void run()
        {
            try
            {
                Map<String, Long> remoteStamps = this.folder == null ? this.modified() : Map.of();
                if (remoteStamps == null)
                {
                    this.remoteSnapshots = new LinkedHashMap<>();
                }

                FilmPackScan.Report report = new FilmPackScan(BBSMod.getProvider(), this.worldName).scan(this.paths, this);
                if (this.remoteSnapshots != null)
                {
                    for (var source : this.remoteSnapshots.entrySet())
                    {
                        if (!Objects.equals(source.getValue(), this.loadFromRepository(source.getKey())))
                        {
                            throw new FilmPackScan.Problem("source_changed", source.getKey());
                        }
                    }
                }
                else if (this.folder == null)
                {
                    Map<String, Long> current = this.modified();
                    for (String film : this.readStamps.keySet())
                    {
                        if (!Objects.equals(remoteStamps.get(film), current.get(film)))
                        {
                            throw new FilmPackScan.Problem("source_changed", film);
                        }
                    }
                }
                else
                {
                    for (var source : this.readStamps.entrySet())
                    {
                        if (!Objects.equals(source.getValue(), Stamp.read(this.file(source.getKey()))))
                        {
                            throw new FilmPackScan.Problem("source_changed", source.getKey());
                        }
                    }
                }
                if (this.readStamps.containsKey(this.openId))
                {
                    boolean same = this.<Boolean>request(result ->
                    {
                        ValueGroup current = this.support.getPanel().getData();
                        result.accept(current != null && Objects.equals(this.openId, current.getId())
                            && sameFilm(this.openData, snapshot(current)));
                    });
                    if (!same)
                    {
                        throw new FilmPackScan.Problem("source_changed", this.openId);
                    }
                }
                this.update(preview -> preview.show(report));
            }
            catch (InterruptedException exception)
            {
                Thread.currentThread().interrupt();
            }
            catch (FilmPackScan.Problem problem)
            {
                this.update(preview -> preview.fail(problem.reason, problem.getMessage()));
            }
            catch (IOException | RuntimeException exception)
            {
                this.update(preview -> preview.fail("scan_error", exception.getMessage() == null ? "" : exception.getMessage()));
            }
        }

        @Override
        public MapType load(String path) throws IOException, InterruptedException
        {
            Stamp before = this.folder == null ? null : Stamp.read(this.file(path));
            this.readStamps.put(path, before);
            MapType remote = null;
            if (this.remoteSnapshots != null)
            {
                remote = this.loadFromRepository(path);
                this.remoteSnapshots.put(path, remote);
            }

            MapType data;
            if (path.equals(this.openId))
            {
                data = this.openData;
            }
            else if (this.folder != null && before == null)
            {
                return null;
            }
            else
            {
                data = this.remoteSnapshots != null ? remote : this.loadFromRepository(path);
            }
            if (this.folder != null && !Objects.equals(before, Stamp.read(this.file(path))))
            {
                throw new FilmPackScan.Problem("source_changed", path);
            }
            return data;
        }

        private Path file(String path) throws IOException
        {
            return this.folder.resolve(ModelPackPaths.relative(path + ".dat"));
        }

        private MapType loadFromRepository(String path) throws IOException, InterruptedException
        {
            return this.request(result -> this.repository.load(path, value -> result.accept(value == null ? null : snapshot(value))));
        }

        private Map<String, Long> modified() throws IOException, InterruptedException
        {
            return this.request(result -> BbsFilmPackRepository.requestModified(this.repository, result));
        }

        private <T> T request(Consumer<Consumer<T>> action) throws IOException, InterruptedException
        {
            CompletableFuture<T> answer = new CompletableFuture<>();
            this.client.execute(() ->
            {
                if (answer.isDone())
                {
                    return;
                }
                if (!this.active())
                {
                    answer.completeExceptionally(new InterruptedException());
                    return;
                }
                try
                {
                    action.accept(answer::complete);
                }
                catch (RuntimeException exception)
                {
                    answer.completeExceptionally(exception);
                }
            });
            try
            {
                return answer.get(10, TimeUnit.SECONDS);
            }
            catch (ExecutionException exception)
            {
                if (exception.getCause() instanceof InterruptedException interrupted)
                {
                    throw interrupted;
                }
                throw new IOException(exception.getCause());
            }
            catch (TimeoutException exception)
            {
                throw new FilmPackScan.Problem("timeout", "");
            }
            finally
            {
                answer.cancel(false);
            }
        }

        @Override
        public void progress(int finished, int known)
        {
            this.update(preview -> preview.progress(finished, known));
        }

        private void update(Consumer<UIFilmPackPreview> callback)
        {
            this.client.execute(() ->
            {
                if (this.active())
                {
                    callback.accept(this.preview);
                }
                else if (!this.closed && this.preview.hasParent() && UIScreen.getCurrentMenu() == this.context.menu)
                {
                    this.preview.close();
                }
            });
        }

        private boolean active()
        {
            return !this.closed && this.preview.hasParent() && UIScreen.getCurrentMenu() == this.context.menu
                && CubedAddonState.isEnabled() && this.world == FilmLibrarySupport.worldSession()
                && this.repository == this.support.getPanel().getType().getRepository();
        }
    }

    private static MapType snapshot(ValueGroup value)
    {
        return value.toData().copy().asMap();
    }

    private static boolean sameFilm(MapType first, MapType second)
    {
        MapType compare = first.copy().asMap();
        compare.remove("time_spent_active");
        second.remove("time_spent_active");
        return compare.equals(second);
    }
}
