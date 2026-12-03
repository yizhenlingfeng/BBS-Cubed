package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import gbeic.bbsplusplus.client.modelpack.ModelPackMenus;
import gbeic.bbsplusplus.client.particlepack.ParticlePackMenus;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.level.storage.LevelStorage;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static gbeic.bbsplusplus.client.filmpack.UIFilmPackPreview.key;

public final class FilmPackImportMenus
{
    private FilmPackImportMenus()
    {}

    public static void previewArchive(UIContext context, Path archive, BooleanSupplier active,
        Consumer<UIElement> show, Consumer<Boolean> setBusy)
    {
        status(show, key("import_scanning"));
        submit(archive, () -> FilmPackImport.inspectArchive(archive), pack ->
        {
            if (!active.getAsBoolean()) return;
            switch (pack.format())
            {
                case MODEL -> ModelPackMenus.previewArchive(context, archive, active, show, setBusy);
                case PARTICLE -> ParticlePackMenus.previewArchive(context, archive, active, show, setBusy);
                case FILM -> show.accept(new Preview(context, archive, pack.film(), active, show, setBusy));
            }
        }, message ->
        {
            if (active.getAsBoolean()) status(show, message);
        });
    }

    public static void importAll(UIContext context, List<Path> archives, BooleanSupplier active,
        Consumer<UIElement> show, Consumer<Boolean> setBusy)
    {
        if (archives.isEmpty() || !active.getAsBoolean()) return;
        setBusy.accept(true);
        new Batch(context, archives, active, show, setBusy).next();
    }

    private static void status(Consumer<UIElement> show, IKey message)
    {
        var label = UI.label(message).labelAnchor(0.5F, 0.5F);
        label.tooltip(message);
        show.accept(label);
    }

    private static <T> void submit(Path archive, Callable<T> work, Consumer<T> success, Consumer<IKey> failure)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        FilmPackMenus.WORKER.execute(() ->
        {
            try
            {
                T result = work.call();
                client.execute(() -> success.accept(result));
            }
            catch (Exception exception)
            {
                IKey error = error(exception, archive);
                client.execute(() -> failure.accept(error));
            }
        });
    }

    private static IKey error(Exception exception, Path archive)
    {
        if (exception instanceof InterruptedException)
        {
            Thread.currentThread().interrupt();
            return key("import_changed").format(archive.getFileName());
        }
        if (exception instanceof FilmPackScan.Problem problem)
        {
            return key(problem.reason).format(problem.getMessage());
        }
        BBSPlusPlusMod.LOGGER.warn("Film pack import failed for {}", archive, exception);
        String detail = exception.getMessage();
        return key("import_error").format(detail == null ? archive.getFileName() : detail);
    }

    private static void install(Path archive, FilmPackImport.Inspection inspection, LevelStorage storage,
        FilmPackImportTarget target, Consumer<IKey> success, Consumer<IKey> failure)
    {
        submit(archive, () ->
        {
            var staged = target == null ? FilmPackImport.stage(archive, inspection, storage)
                : FilmPackImport.stageFilms(archive, inspection, storage);
            try
            {
                if (target == null)
                {
                    return key("import_success").format(staged.publish().getFileName());
                }
                target.install(storage, staged);
                return key("import_films_success").format(target.name());
            }
            finally
            {
                try
                {
                    staged.close();
                }
                catch (IOException exception)
                {
                    BBSPlusPlusMod.LOGGER.warn("Could not clean film pack staging", exception);
                }
            }
        }, success, failure);
    }

    record WorldChoice(FilmPackImportTarget target)
    {
        String label()
        {
            return this.target == null ? key("import_use_pack_world").get()
                : this.target.name() + " (" + this.target.directory() + ")";
        }
    }

    private static boolean hasCompatibleSnapshot(FilmPackImportManifest manifest)
    {
        return manifest.binding() != null && manifest.dataVersion() <= FilmPackWorldVersion.currentDataVersion();
    }

    private static void pickWorld(UIContext context, IKey title, List<FilmPackImportTarget> worlds,
        boolean includeSnapshot, Consumer<FilmPackImportTarget> choose, Runnable cancel)
    {
        List<WorldChoice> choices = new ArrayList<>(worlds.size() + 1);
        worlds.forEach(world -> choices.add(new WorldChoice(world)));
        if (includeSnapshot) choices.add(new WorldChoice(null));
        boolean[] chosen = {false};
        UIOverlayPanel panel = new UIOverlayPanel(title)
        {
            @Override
            public boolean isResizable()
            {
                return false;
            }
        };
        if (choices.isEmpty())
        {
            panel.content.add(UI.label(key("import_no_targets")).labelAnchor(0.5F, 0.5F).full(panel.content));
        }
        else
        {
            UIList<WorldChoice> list = new UIList<>(selection ->
            {
                if (!selection.isEmpty() && !chosen[0])
                {
                    FilmPackImportTarget target = selection.get(0).target();
                    chosen[0] = true;
                    panel.close();
                    choose.accept(target);
                }
            })
            {
                @Override
                protected String elementToString(UIContext context, int index, WorldChoice choice)
                {
                    return choice.label();
                }
            };
            list.background();
            list.scroll.cancelScrollEdge = true;
            list.setList(choices);
            list.relative(panel.content).xy(6, 6).w(1F, -12).h(1F, -12);
            panel.content.add(list);
        }
        panel.onClose(event ->
        {
            if (!chosen[0]) cancel.run();
        });
        BbsDialogs.openOverlay(context, panel, Math.min(340, context.menu.width - 28),
            Math.min(Math.min(174, 45 + choices.size() * 16), context.menu.height - 28));
    }

    private static final class Batch
    {
        private final UIContext context;
        private final ArrayDeque<Path> pending;
        private final ArrayDeque<Path> filmsOnly = new ArrayDeque<>();
        private final int total;
        private final List<String> results = new ArrayList<>();
        private final BooleanSupplier active;
        private final Consumer<UIElement> show;
        private final Consumer<Boolean> setBusy;
        private final LevelStorage storage = MinecraftClient.getInstance().getLevelStorage();
        private int imported;

        Batch(UIContext context, List<Path> archives, BooleanSupplier active, Consumer<UIElement> show, Consumer<Boolean> setBusy)
        {
            this.context = context;
            this.pending = new ArrayDeque<>(archives);
            this.total = archives.size();
            this.active = active;
            this.show = show;
            this.setBusy = setBusy;
        }

        void next()
        {
            if (!this.active.getAsBoolean()) return;
            boolean deferred = this.pending.isEmpty();
            Path archive = deferred ? this.filmsOnly.pollFirst() : this.pending.removeFirst();
            if (archive == null)
            {
                this.showResults(batchKey("result").format(this.imported, this.total - this.imported));
                this.setBusy.accept(false);
                return;
            }
            this.showResults(batchKey("progress").format(this.results.size(), this.total, archive.getFileName()));
            Consumer<IKey> success = message -> this.finish(archive, message, true);
            Consumer<IKey> failure = message -> this.finish(archive, message, false);
            submit(archive, () -> FilmPackImport.inspectArchive(archive), pack ->
            {
                if (!this.active.getAsBoolean()) return;
                switch (pack.format())
                {
                    case MODEL -> ModelPackMenus.installArchive(archive, this.active, success, failure);
                    case PARTICLE -> ParticlePackMenus.installArchive(archive, this.active, success, failure);
                    case FILM ->
                    {
                        var inspection = pack.film();
                        if (inspection.manifest().binding() == null && !deferred)
                        {
                            // Give snapshots in the same batch a chance to create the destination first.
                            this.filmsOnly.addLast(archive);
                            this.next();
                        }
                        else
                        {
                            this.installFilm(archive, inspection, success, failure);
                        }
                    }
                }
            }, failure);
        }

        private void installFilm(Path archive, FilmPackImport.Inspection inspection, Consumer<IKey> success, Consumer<IKey> failure)
        {
            submit(archive, () -> FilmPackImportTarget.list(this.storage), worlds ->
            {
                if (!this.active.getAsBoolean()) return;
                var binding = inspection.manifest().binding();
                var matching = binding == null ? worlds : worlds.stream().filter(world -> binding.id().equals(world.worldId())).toList();
                if (binding != null && matching.size() < 2)
                {
                    install(archive, inspection, this.storage, matching.isEmpty() ? null : matching.get(0), success, failure);
                }
                else if (matching.isEmpty())
                {
                    failure.accept(key("import_no_targets"));
                }
                else
                {
                    pickWorld(this.context, key("import_batch_target").format(archive.getFileName()), matching,
                        hasCompatibleSnapshot(inspection.manifest()), target ->
                        {
                            if (this.active.getAsBoolean()) install(archive, inspection, this.storage, target, success, failure);
                        }, () -> failure.accept(key("import_target_cancelled")));
                }
            }, failure);
        }

        private void finish(Path archive, IKey message, boolean success)
        {
            if (!this.active.getAsBoolean()) return;
            if (success) this.imported++;
            this.results.add(batchKey(success ? "row_success" : "row_failure").format(archive.getFileName(), message.get()).get());
            this.next();
        }

        private void showResults(IKey heading)
        {
            UIElement panel = new UIElement();
            var label = UI.label(heading);
            label.tooltip(heading);
            label.relative(panel).xy(6, 4).w(1F, -12).h(18);
            UIStringList rows = new UIStringList(null);
            rows.background();
            rows.scroll.cancelScrollEdge = true;
            rows.setList(this.results);
            rows.relative(panel).xy(6, 24).w(1F, -12).h(1F, -30);
            panel.add(label, rows);
            this.show.accept(panel);
        }

        private static IKey batchKey(String name)
        {
            return L10n.lang("bbspp.ui.title_import.batch_" + name);
        }
    }

    private static final class Preview extends UIElement
    {
        private final UIContext context;
        private final Path archive;
        private final FilmPackImport.Inspection inspection;
        private final BooleanSupplier active;
        private final Consumer<UIElement> show;
        private final Consumer<Boolean> setBusy;
        private final UIButton install;
        private final UIButton chooseWorld;
        private final boolean hasCompatibleSnapshot;

        Preview(UIContext context, Path archive, FilmPackImport.Inspection inspection, BooleanSupplier active,
            Consumer<UIElement> show, Consumer<Boolean> setBusy)
        {
            this.context = context;
            this.archive = archive;
            this.inspection = inspection;
            this.active = active;
            this.show = show;
            this.setBusy = setBusy;

            var manifest = inspection.manifest();
            var selected = new HashSet<>(manifest.selected());
            var rows = new ArrayList<String>();
            int films = 0;
            for (var entry : manifest.files().entrySet())
            {
                String target = entry.getValue().target();
                if (target != null && target.startsWith(FilmPackWorld.FILMS_PATH))
                {
                    String name = target.substring(FilmPackWorld.FILMS_PATH.length(), target.length() - ".dat".length());
                    rows.add(key(selected.contains(entry.getKey()) ? "import_selected" : "import_related").format(name).get());
                    films++;
                }
            }
            for (var notice : manifest.notices())
            {
                rows.add(key(notice.key()).format(notice.detail()).get());
            }
            this.addLabel(manifest.binding() == null ? key("import_films_only") : key("import_world").format(manifest.binding().name()), 1);
            this.addLabel(key("import_baseline").format(manifest.minecraftVersion(), manifest.bbsVersion()), 15);
            this.addLabel(key("import_counts").format(selected.size(), films - selected.size(), manifest.worldFiles()), 29);
            UIStringList details = new UIStringList(null);
            details.background();
            details.scroll.cancelScrollEdge = true;
            details.relative(this).xy(0, 45).w(1F).h(1F, -71);
            details.setList(rows);
            this.hasCompatibleSnapshot = hasCompatibleSnapshot(manifest);
            this.install = new UIButton(key("import_install"), ignored -> this.confirm());
            this.install.relative(this).x(0).y(1F, -20).w(0.5F, -3).h(20);
            this.install.setEnabled(this.hasCompatibleSnapshot);
            this.install.tooltip(manifest.binding() == null ? key("import_no_world") : this.hasCompatibleSnapshot
                ? key("import_install_hint") : key("import_world_version").format(manifest.dataVersion()));
            this.chooseWorld = new UIButton(key("import_choose_world"), ignored -> this.chooseWorld());
            this.chooseWorld.relative(this).x(0.5F, 3).y(1F, -20).w(0.5F, -3).h(20);
            this.chooseWorld.tooltip(key("import_choose_world_hint"));
            this.add(details, this.install, this.chooseWorld);
        }

        private void addLabel(IKey message, int y)
        {
            var label = UI.label(message);
            label.relative(this).xy(0, y).w(1F).h(14);
            label.tooltip(message);
            this.add(label);
        }

        private boolean isOpen()
        {
            return this.active.getAsBoolean() && this.hasParent();
        }

        private void confirm()
        {
            if (!this.isOpen() || !this.hasCompatibleSnapshot) return;
            var confirmation = new UIConfirmOverlayPanel(key("import_install"),
                key("import_confirm").format(this.inspection.manifest().binding().name()), confirmed ->
                {
                    if (confirmed && this.isOpen()) this.start(null);
                });
            BbsDialogs.openOverlay(this.context, confirmation, Math.min(300, this.context.menu.width - 28), 0.32F);
        }

        private void chooseWorld()
        {
            if (!this.isOpen()) return;
            this.busy(true);
            var storage = MinecraftClient.getInstance().getLevelStorage();
            submit(this.archive, () -> FilmPackImportTarget.list(storage), worlds ->
            {
                if (!this.isOpen()) return;
                this.busy(false);
                pickWorld(this.context, key("import_choose_title"), worlds, this.hasCompatibleSnapshot, target ->
                {
                    if (!this.isOpen()) return;
                    if (target == null) this.confirm();
                    else this.start(target);
                }, () -> {});
            }, this::failed);
        }

        private void start(FilmPackImportTarget target)
        {
            this.busy(true);
            var storage = MinecraftClient.getInstance().getLevelStorage();
            install(this.archive, this.inspection, storage, target, message ->
            {
                if (!this.isOpen()) return;
                this.busy(false);
                status(this.show, message);
                this.context.notifySuccess(message);
            }, this::failed);
        }

        private void failed(IKey message)
        {
            if (!this.isOpen()) return;
            this.busy(false);
            this.context.notifyError(message);
            previewArchive(this.context, this.archive, this.active, this.show, this.setBusy);
        }

        private void busy(boolean value)
        {
            this.install.setEnabled(!value && this.hasCompatibleSnapshot);
            this.chooseWorld.setEnabled(!value);
            this.setBusy.accept(value);
        }
    }
}
