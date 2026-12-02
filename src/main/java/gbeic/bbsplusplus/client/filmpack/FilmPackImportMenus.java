package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import gbeic.bbsplusplus.client.modelpack.ModelPackMenus;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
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
        MinecraftClient client = MinecraftClient.getInstance();
        FilmPackMenus.WORKER.execute(() ->
        {
            try
            {
                var inspection = FilmPackImport.inspect(archive);
                client.execute(() ->
                {
                    if (!active.getAsBoolean()) return;
                    if (inspection == null)
                    {
                        ModelPackMenus.previewArchive(context, archive, active, show, setBusy);
                    }
                    else
                    {
                        show.accept(new Preview(context, archive, inspection, active, show, setBusy));
                    }
                });
            }
            catch (Exception exception)
            {
                IKey error = error(exception, archive);
                client.execute(() ->
                {
                    if (active.getAsBoolean()) status(show, error);
                });
            }
        });
    }

    private static void status(Consumer<UIElement> show, IKey message)
    {
        var label = UI.label(message).labelAnchor(0.5F, 0.5F);
        label.tooltip(message);
        show.accept(label);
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

    private static final class Preview extends UIElement
    {
        private final UIContext context;
        private final Path archive;
        private final FilmPackImport.Inspection inspection;
        private final BooleanSupplier active;
        private final Consumer<UIElement> show;
        private final Consumer<Boolean> setBusy;
        private final UIButton install;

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
                    String path = target.substring(FilmPackWorld.FILMS_PATH.length(), target.length() - ".dat".length());
                    rows.add(key(selected.contains(entry.getKey()) ? "import_selected" : "import_related").format(path).get());
                    films++;
                }
            }
            for (var notice : manifest.notices())
            {
                rows.add(key(notice.key()).format(notice.detail()).get());
            }
            this.addLabel(key("import_world").format(manifest.binding().name()), 3);
            this.addLabel(key("import_baseline").format(manifest.minecraftVersion(), manifest.bbsVersion()), 19);
            this.addLabel(key("import_counts").format(selected.size(), films - selected.size(), manifest.worldFiles()), 35);
            this.addLabel(key("import_install_hint"), 51);
            UIStringList details = new UIStringList(null);
            details.background();
            details.scroll.cancelScrollEdge = true;
            details.relative(this).xy(6, 69).w(1F, -12).h(1F, -101);
            details.setList(rows);
            this.install = new UIButton(key("import_install"), ignored -> this.confirm());
            this.install.relative(this).x(6).y(1F, -26).w(1F, -12).h(20);
            this.add(details, this.install);
        }

        private void addLabel(IKey message, int y)
        {
            var label = UI.label(message);
            label.relative(this).xy(6, y).w(1F, -12).h(15);
            label.tooltip(message);
            this.add(label);
        }

        private boolean isOpen()
        {
            return this.active.getAsBoolean() && this.hasParent();
        }

        private void confirm()
        {
            if (!this.isOpen()) return;
            var manifest = this.inspection.manifest();
            var confirmation = new UIConfirmOverlayPanel(key("import_install"),
                key("import_confirm").format(manifest.binding().name()), confirmed ->
                {
                    if (confirmed && this.isOpen()) this.stage();
                });
            BbsDialogs.openOverlay(this.context, confirmation, 0.62F, 0.32F);
        }

        private void stage()
        {
            this.busy(true);
            MinecraftClient client = MinecraftClient.getInstance();
            var storage = client.getLevelStorage();
            FilmPackMenus.WORKER.execute(() ->
            {
                try
                {
                    var staged = FilmPackImport.stage(this.archive, this.inspection, storage);
                    client.execute(() -> this.publish(staged));
                }
                catch (Exception exception)
                {
                    IKey error = error(exception, this.archive);
                    boolean changed = exception instanceof FilmPackScan.Problem problem && problem.reason.equals("import_changed");
                    client.execute(() -> this.failed(error, changed));
                }
            });
        }

        private void publish(FilmPackImport.Staged staged)
        {
            try
            {
                if (this.isOpen())
                {
                    Path result = staged.publish();
                    this.setBusy.accept(false);
                    IKey message = key("import_success").format(result.getFileName());
                    status(this.show, message);
                    this.context.notifySuccess(message);
                }
            }
            catch (IOException | RuntimeException exception)
            {
                this.failed(error(exception, this.archive), false);
            }
            finally
            {
                FilmPackMenus.WORKER.execute(() ->
                {
                    try
                    {
                        staged.close();
                    }
                    catch (IOException exception)
                    {
                        BBSPlusPlusMod.LOGGER.warn("Could not clean film pack staging", exception);
                    }
                });
            }
        }

        private void failed(IKey error, boolean changed)
        {
            if (this.isOpen())
            {
                this.busy(false);
                this.context.notifyError(error);
                if (changed) previewArchive(this.context, this.archive, this.active, this.show, this.setBusy);
            }
        }

        private void busy(boolean value)
        {
            this.install.setEnabled(!value);
            this.install.label = key(value ? "import_installing" : "import_install");
            this.setBusy.accept(value);
        }
    }
}
