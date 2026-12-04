package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import gbeic.bbsplusplus.client.modelpack.BbsModelPackAccess;
import gbeic.bbsplusplus.client.modelpack.ModelPackException;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import gbeic.bbsplusplus.client.particlepack.ParticlePackFiles;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import gbeic.bbsplusplus.client.ui.PackSaveDialog;
import gbeic.bbsplusplus.client.ui.film.FilmLibrarySelection;
import gbeic.bbsplusplus.client.ui.film.FilmLibrarySupport;
import gbeic.bbsplusplus.settings.CubedAddonState;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.MenuIcon;
import mchorse.bbs_mod.ui.utils.context.MenuVerb;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.repos.IRepository;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.level.storage.SessionLock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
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
    static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task ->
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

    private static final class Session implements FilmPackScan.Source
    {
        private final MinecraftClient client = MinecraftClient.getInstance();
        private final UIContext context;
        private final FilmLibrarySupport support;
        private final Object world;
        private final String worldName;
        private final FilmPackWorld localWorld;
        private final IntegratedServer server;
        private final List<String> paths;
        private final IRepository<? extends ValueGroup> repository;
        private final Path folder;
        private final String openId;
        private final MapType openData;
        private final UIFilmPackPreview preview;
        private final Map<String, FilmPackScan.Stamp> readStamps = new LinkedHashMap<>();
        private Map<String, Long> remoteStamps;
        private Map<String, MapType> remoteSnapshots;
        private boolean closed;
        private boolean writing;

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
            this.server = this.client.getServer();
            var remote = this.client.getCurrentServerEntry();
            Path root = this.server == null ? null : this.server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize();
            this.worldName = root != null ? root.getFileName().toString() : remote != null ? remote.address : "";
            this.localWorld = root == null || this.server.isRemote() ? null
                : new FilmPackWorld(root, this.server.getSaveProperties().getLevelName());
            this.preview = new UIFilmPackPreview(paths.size(), this.localWorld, this::save);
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
                this.remoteStamps = this.folder == null ? this.modified() : Map.of();
                if (this.remoteStamps == null)
                {
                    this.remoteSnapshots = new LinkedHashMap<>();
                }

                Path generated = this.localWorld == null ? null : this.server.getSavePath(WorldSavePath.GENERATED).toAbsolutePath().normalize();
                FilmPackScan.Report report = new FilmPackScan(BBSMod.getProvider(), this.worldName, generated)
                    .scan(this.paths, this);
                this.checkSources();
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

        private void checkSources() throws IOException, InterruptedException
        {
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
                    if (current == null || !Objects.equals(this.remoteStamps.get(film), current.get(film)))
                    {
                        throw new FilmPackScan.Problem("source_changed", film);
                    }
                }
            }
            else
            {
                this.checkLocalSources();
            }
            if (!this.<Boolean>request(result -> result.accept(this.sameOpenFilm())))
            {
                throw new FilmPackScan.Problem("source_changed", this.openId);
            }
        }

        private void checkLocalSources() throws IOException
        {
            for (var source : this.readStamps.entrySet())
            {
                if (!Objects.equals(source.getValue(), FilmPackScan.Stamp.read(this.file(source.getKey()))))
                {
                    throw new FilmPackScan.Problem("source_changed", source.getKey());
                }
            }
        }

        private boolean sameOpenFilm()
        {
            ValueGroup current = this.support.getPanel().getData();
            return !this.readStamps.containsKey(this.openId) || current != null
                && Objects.equals(this.openId, current.getId()) && sameFilm(this.openData, snapshot(current));
        }

        private void save(FilmPackScan.Report report, UIFilmPackPreview.Options options)
        {
            if (!this.active() || this.writing)
            {
                return;
            }
            String filename;
            try
            {
                filename = ModelPackPaths.relative(options.filename());
                if (filename.indexOf('/') >= 0)
                {
                    throw new ModelPackException(ModelPackException.Code.INVALID_PATH, filename);
                }
            }
            catch (ModelPackException exception)
            {
                this.context.notifyError(UIFilmPackPreview.key("invalid_filename"));
                return;
            }
            Path suggested = BBSMod.getAssetsPath("models").getParentFile().toPath().getParent()
                .resolve(PackSaveDialog.zipName(filename));
            PackSaveDialog.open(UIFilmPackPreview.key("save"), UIFilmPackPreview.key("filter"), suggested, target ->
            {
                if (this.active() && !this.writing)
                {
                    if (options.bindWorld())
                    {
                        var confirmation = new UIConfirmOverlayPanel(UIFilmPackPreview.key("bind_world"),
                            UIFilmPackPreview.key("world_confirm").format(this.localWorld.name()), confirmed ->
                            {
                                if (confirmed)
                                {
                                    this.beginWrite(target, report, options);
                                }
                            });
                        BbsDialogs.openOverlay(this.context, confirmation, 0.62F, 0.32F);
                    }
                    else
                    {
                        this.beginWrite(target, report, options);
                    }
                }
            });
        }

        private void beginWrite(Path target, FilmPackScan.Report report, UIFilmPackPreview.Options options)
        {
            if (this.active() && !this.writing)
            {
                this.writing = true;
                this.preview.busy(true);
                WORKER.execute(() -> this.write(target, report, options));
            }
        }

        private void write(Path target, FilmPackScan.Report report, UIFilmPackPreview.Options options)
        {
            if (options.bindWorld())
            {
                this.writeWorld(target, report, options);
                return;
            }
            try
            {
                FilmPackArchive.checkTarget(target, options.modelPack(), options.particlePack(), null);
                var particles = options.particlePack() ? ParticlePackFiles.snapshot(report.particles()) : null;
                FilmPackArchive.Result result = FilmPackArchive.write(target, report, null,
                    options.modelPack(), particles, minecraftVersion(), BbsModelPackAccess.version(), this::checkSources);
                this.update(preview ->
                {
                    preview.close();
                    this.context.notifySuccess(UIFilmPackPreview.key("exported").format(result.films().toString()));
                    if (result.models() != null)
                    {
                        this.context.notifySuccess(UIFilmPackPreview.key("models_exported").format(result.models().toString()));
                    }
                    if (result.particles() != null)
                    {
                        this.context.notifySuccess(UIFilmPackPreview.key("particles_exported").format(result.particles().toString()));
                    }
                });
            }
            catch (InterruptedException exception)
            {
                Thread.currentThread().interrupt();
                this.writeFailed("source_changed", target.toString());
            }
            catch (FilmPackScan.Problem problem)
            {
                this.writeFailed(problem.reason, problem.getMessage());
            }
            catch (IOException | RuntimeException exception)
            {
                BBSPlusPlusMod.LOGGER.warn("Film pack export failed", exception);
                this.writeFailed("write_error", exception.getMessage() == null ? "" : exception.getMessage());
            }
        }

        private void writeWorld(Path target, FilmPackScan.Report report, UIFilmPackPreview.Options options)
        {
            CompletableFuture<Void> quit = new CompletableFuture<>();
            try
            {
                if (this.folder == null || this.localWorld == null)
                {
                    throw new FilmPackScan.Problem("world_unavailable", "");
                }
                FilmPackArchive.checkTarget(target, options.modelPack(), options.particlePack(), this.localWorld);
                FilmPackArchive.checkAssets(report);
                this.checkSources();
                var particles = options.particlePack() ? ParticlePackFiles.snapshot(report.particles()) : null;
                var before = this.localWorld.levelStamp();
                this.client.execute(() -> this.saveAndQuit(quit));
                quit.get();
                Thread serverThread = this.server.getThread();
                serverThread.join();
                if (!this.server.isStopped())
                {
                    throw new FilmPackScan.Problem("world_save_failed", this.localWorld.name());
                }

                var saved = this.localWorld.levelStamp();
                if (saved == null || saved.equals(before))
                {
                    throw new FilmPackScan.Problem("world_save_failed", this.localWorld.name());
                }
                var level = FilmPackWorld.readLevel(this.client.getLevelStorage(), this.localWorld.root());
                try (SessionLock lock = SessionLock.create(this.localWorld.root()))
                {
                    if (!lock.isValid())
                    {
                        throw new FilmPackScan.Problem("world_unreadable", this.localWorld.name());
                    }
                    var snapshot = this.localWorld.snapshot(level, saved);
                    FilmPackArchive.Result result = FilmPackArchive.write(target, report, snapshot, options.modelPack(),
                        particles, minecraftVersion(), BbsModelPackAccess.version(), this::checkLocalSources);
                    this.toast("world_exported", "exported", result.films().toString());
                    if (result.models() != null)
                    {
                        this.toast("world_exported", "models_exported", result.models().toString());
                    }
                    if (result.particles() != null)
                    {
                        this.toast("world_exported", "particles_exported", result.particles().toString());
                    }
                }
            }
            catch (InterruptedException exception)
            {
                Thread.currentThread().interrupt();
                this.worldWriteFailed(quit, "source_changed", target.toString());
            }
            catch (ExecutionException exception)
            {
                if (exception.getCause() instanceof FilmPackScan.Problem problem)
                {
                    this.worldWriteFailed(quit, problem.reason, problem.getMessage());
                }
                else
                {
                    BBSPlusPlusMod.LOGGER.warn("Could not save and quit for film pack export", exception.getCause());
                    this.worldWriteFailed(quit, "world_save_failed", this.localWorld.name());
                }
            }
            catch (FilmPackScan.Problem problem)
            {
                this.worldWriteFailed(quit, problem.reason, problem.getMessage());
            }
            catch (IOException | RuntimeException exception)
            {
                BBSPlusPlusMod.LOGGER.warn("World film pack export failed", exception);
                this.worldWriteFailed(quit, "write_error", exception.getMessage() == null ? "" : exception.getMessage());
            }
            finally
            {
                quit.cancel(false);
            }
        }

        private void saveAndQuit(CompletableFuture<Void> quit)
        {
            if (quit.isDone())
            {
                return;
            }
            try
            {
                if (!this.active() || this.client.world == null || this.client.getServer() != this.server
                    || this.server.isRemote() || this.server.isStopping())
                {
                    throw new FilmPackScan.Problem("world_changed", this.localWorld.name());
                }
                if (!this.sameOpenFilm())
                {
                    throw new FilmPackScan.Problem("source_changed", this.openId);
                }
                FilmPackWorldVersion.saveAndQuit(this.client);
                quit.complete(null);
                this.toast("bind_world", "world_packaging", this.localWorld.name());
            }
            catch (IOException | RuntimeException exception)
            {
                quit.completeExceptionally(exception);
            }
        }

        private void worldWriteFailed(CompletableFuture<Void> quit, String reason, String detail)
        {
            if (quit.isDone() && !quit.isCompletedExceptionally())
            {
                this.toast("world_export_failed", reason, detail);
            }
            else
            {
                this.writeFailed(reason, detail);
            }
        }

        private void toast(String title, String detail, String value)
        {
            this.client.execute(() -> SystemToast.add(this.client.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
                Text.literal(UIFilmPackPreview.key(title).get()), Text.literal(UIFilmPackPreview.key(detail).format(value).get())));
        }

        private void writeFailed(String reason, String detail)
        {
            this.client.execute(() ->
            {
                this.writing = false;
                if (this.active())
                {
                    this.preview.busy(false);
                    this.context.notifyError(UIFilmPackPreview.key(reason).format(detail));
                }
                else if (!this.closed && this.preview.hasParent() && UIScreen.getCurrentMenu() == this.context.menu)
                {
                    this.preview.close();
                }
            });
        }

        @Override
        public MapType load(String path) throws IOException, InterruptedException
        {
            FilmPackScan.Stamp before = this.folder == null ? null : FilmPackScan.Stamp.read(this.file(path));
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
            if (this.folder != null && !Objects.equals(before, FilmPackScan.Stamp.read(this.file(path))))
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
                if (!this.active() && (!this.writing || !this.sameRepository()))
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
                && CubedAddonState.isEnabled() && this.sameRepository();
        }

        private boolean sameRepository()
        {
            return this.world == FilmLibrarySupport.worldSession() && this.repository == this.support.getPanel().getType().getRepository();
        }
    }

    static String minecraftVersion()
    {
        return FabricLoader.getInstance().getModContainer("minecraft").orElseThrow()
            .getMetadata().getVersion().getFriendlyString();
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
