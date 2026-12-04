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
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UILabelList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.level.storage.LevelStorage;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static gbeic.bbsplusplus.client.filmpack.UIFilmPackPreview.key;

public final class FilmPackImportMenus
{
    private FilmPackImportMenus()
    {}

    public record ArchiveType(IKey label, int rowColor)
    {
        private ArchiveType(String labelKey, int rowColor)
        {
            this(L10n.lang("bbspp.ui.title_import." + labelKey), rowColor);
        }
    }

    public static void identifyArchive(Path archive, Consumer<ArchiveType> show)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        FilmPackMenus.WORKER.execute(() ->
        {
            try
            {
                FilmPackImport.Format format = FilmPackImport.inspectFormat(archive);
                client.execute(() -> show.accept(switch (format)
                {
                    case FILM -> new ArchiveType("type_film", Colors.BLUE);
                    case MODEL -> new ArchiveType("type_model", Colors.GREEN);
                    case PARTICLE -> new ArchiveType("type_particle", Colors.ORANGE);
                }));
            }
            catch (InterruptedException exception)
            {
                Thread.currentThread().interrupt();
            }
            catch (IOException exception)
            {
                client.execute(() -> show.accept(new ArchiveType("type_unknown", 0)));
            }
        });
    }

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
        FilmPackImportTarget target, Set<String> films, Consumer<IKey> success, Consumer<IKey> failure)
    {
        submit(archive, () ->
        {
            var staged = target == null ? FilmPackImport.stage(archive, inspection, storage, films)
                : FilmPackImport.stageFilms(archive, inspection, storage, films);
            try
            {
                if (target == null)
                {
                    return key("import_success").format(staged.publish().getFileName());
                }
                var result = target.install(storage, staged);
                return result.skipped() == 0 ? key("import_films_success").format(target.name())
                    : key("import_films_skipped").format(target.name(), result.imported(), result.skipped());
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
                Set<String> films = inspection.filmEntries();
                var matching = binding == null ? worlds : worlds.stream().filter(world -> binding.id().equals(world.worldId())).toList();
                if (binding != null && matching.size() < 2)
                {
                    install(archive, inspection, this.storage, matching.isEmpty() ? null : matching.get(0), films, success, failure);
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
                            if (this.active.getAsBoolean()) install(archive, inspection, this.storage, target, films, success, failure);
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
        private final UIIcon toggleAll;
        private final UILabel summary;
        private final Set<String> films;
        private final Set<String> selected;
        private final boolean hasCompatibleSnapshot;
        private boolean busy;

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
            this.films = inspection.filmEntries();
            this.selected = new HashSet<>(this.films);
            var primary = new HashSet<>(manifest.selected());
            List<Label<String>> rows = new ArrayList<>();
            for (var entry : manifest.files().entrySet())
            {
                String target = entry.getValue().target();
                if (target == null) continue;
                if (this.films.contains(entry.getKey()))
                {
                    String name = target.substring(FilmPackWorld.FILMS_PATH.length(), target.length() - ".dat".length());
                    IKey label = key(primary.contains(entry.getKey()) ? "import_selected" : "import_related").format(name);
                    rows.add(new Label<>(label, entry.getKey()));
                }
                else if (target.startsWith(FilmPackStructures.GENERATED))
                {
                    rows.add(new Label<>(key("import_structure").format(target), null));
                }
                else if (target.startsWith(FilmPackWorld.ASSETS_PATH))
                {
                    String asset = target.substring(FilmPackWorld.ASSETS_PATH.length());
                    if (!asset.startsWith("models/")) rows.add(new Label<>(key("import_asset").format(asset), null));
                }
            }
            for (var notice : manifest.notices())
            {
                rows.add(new Label<>(key(notice.key()).format(notice.detail()), null));
            }
            this.addLabel(manifest.binding() == null ? key("import_films_only") : key("import_world").format(manifest.binding().name()), 1);
            this.addLabel(key("import_baseline").format(manifest.minecraftVersion(), manifest.bbsVersion()), 15);
            this.summary = this.addLabel(IKey.EMPTY, 29);
            this.summary.w(1F, -24);
            this.toggleAll = new UIIcon(Icons.SQUARE, ignored -> this.toggleAllFilms());
            this.toggleAll.relative(this).x(1F, -20).y(25).wh(20, 20);
            Rows details = new Rows();
            details.background();
            details.scroll.cancelScrollEdge = true;
            details.relative(this).xy(0, 45).w(1F).h(1F, -71);
            details.setList(rows);
            this.hasCompatibleSnapshot = hasCompatibleSnapshot(manifest);
            this.install = new UIButton(key("import_install"), ignored -> this.confirm(Set.copyOf(this.selected)));
            this.install.relative(this).x(0).y(1F, -20).w(0.5F, -3).h(20);
            this.install.tooltip(manifest.binding() == null ? key("import_no_world") : this.hasCompatibleSnapshot
                ? key("import_install_hint") : key("import_world_version").format(manifest.dataVersion()));
            this.chooseWorld = new UIButton(key("import_choose_world"), ignored -> this.chooseWorld());
            this.chooseWorld.relative(this).x(0.5F, 3).y(1F, -20).w(0.5F, -3).h(20);
            this.chooseWorld.tooltip(key("import_choose_world_hint"));
            this.add(details, this.toggleAll, this.install, this.chooseWorld);
            this.updateSelection();
        }

        private UILabel addLabel(IKey message, int y)
        {
            var label = UI.label(message);
            label.relative(this).xy(0, y).w(1F).h(14);
            label.tooltip(() -> label.label.get());
            this.add(label);
            return label;
        }

        private void toggleAllFilms()
        {
            if (this.selected.size() == this.films.size())
            {
                this.selected.clear();
            }
            else
            {
                this.selected.addAll(this.films);
            }
            this.updateSelection();
        }

        private void updateSelection()
        {
            this.summary.label = key("import_counts").format(this.selected.size(), this.films.size(),
                this.inspection.manifest().worldFiles());
            boolean allSelected = this.selected.size() == this.films.size();
            this.toggleAll.both(allSelected ? Icons.CHECKMARK : Icons.SQUARE);
            this.toggleAll.tooltip(key(allSelected ? "import_clear" : "import_all"));
            this.toggleAll.setEnabled(!this.busy);
            boolean canInstall = !this.busy && !this.selected.isEmpty();
            this.install.setEnabled(canInstall && this.hasCompatibleSnapshot);
            this.chooseWorld.setEnabled(canInstall);
        }

        private boolean isOpen()
        {
            return this.active.getAsBoolean() && this.hasParent();
        }

        private void confirm(Set<String> films)
        {
            if (!this.isOpen() || this.busy || films.isEmpty() || !this.hasCompatibleSnapshot) return;
            var confirmation = new UIConfirmOverlayPanel(key("import_install"),
                key("import_confirm").format(this.inspection.manifest().binding().name(), films.size()), confirmed ->
                {
                    if (confirmed) this.start(null, films);
                });
            BbsDialogs.openOverlay(this.context, confirmation, Math.min(300, this.context.menu.width - 28), 0.32F);
        }

        private void chooseWorld()
        {
            if (!this.isOpen() || this.busy || this.selected.isEmpty()) return;
            Set<String> films = Set.copyOf(this.selected);
            this.busy(true);
            var storage = MinecraftClient.getInstance().getLevelStorage();
            submit(this.archive, () -> FilmPackImportTarget.list(storage), worlds ->
            {
                if (!this.isOpen()) return;
                this.busy(false);
                pickWorld(this.context, key("import_choose_title"), worlds, this.hasCompatibleSnapshot, target ->
                {
                    if (target == null) this.confirm(films);
                    else this.start(target, films);
                }, () -> {});
            }, this::failed);
        }

        private void start(FilmPackImportTarget target, Set<String> films)
        {
            if (!this.isOpen() || this.busy) return;
            this.busy(true);
            var storage = MinecraftClient.getInstance().getLevelStorage();
            install(this.archive, this.inspection, storage, target, films, message ->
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
            this.busy = value;
            this.updateSelection();
            this.setBusy.accept(value);
        }

        private final class Rows extends UILabelList<String>
        {
            Rows()
            {
                super(null);
                this.callback = labels ->
                {
                    if (!busy && !labels.isEmpty() && labels.get(0).value != null)
                    {
                        String film = labels.get(0).value;
                        if (!selected.remove(film)) selected.add(film);
                        updateSelection();
                    }
                    this.deselect();
                };
            }

            @Override
            protected void renderElementPart(UIContext context, Label<String> element, int index, int x, int y,
                boolean hover, boolean current)
            {
                if (element.value == null)
                {
                    super.renderElementPart(context, element, index, x, y, hover, current);
                    return;
                }
                boolean checked = selected.contains(element.value);
                boolean lit = hover || current;
                int left = x + this.rowContentX(element);
                int textY = y + (this.rowHeight() - context.batcher.getFont().getHeight()) / 2;
                context.batcher.icon(checked ? Icons.CHECKMARK : Icons.SQUARE,
                    checked ? Colors.A100 | Colors.POSITIVE : RowStyle.iconColor(lit), left, y + this.rowHeight() / 2F, 0F, 0.5F);
                context.batcher.textShadow(this.elementToString(context, index, element), left + 18, textY, RowStyle.textColor(lit));
            }
        }
    }
}
