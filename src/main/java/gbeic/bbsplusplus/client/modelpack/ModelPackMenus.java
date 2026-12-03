package gbeic.bbsplusplus.client.modelpack;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import gbeic.bbsplusplus.client.ui.PackSaveDialog;
import gbeic.bbsplusplus.settings.CubedAddonState;
import gbeic.bbsplusplus.ui.morphing.UIBBSPPFormList;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIFileDialogs;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.MenuIcon;
import mchorse.bbs_mod.ui.utils.context.MenuVerb;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static gbeic.bbsplusplus.client.modelpack.UIModelPackPreview.key;

public final class ModelPackMenus
{
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task ->
    {
        Thread thread = new Thread(task, "BBS model packs");
        thread.setDaemon(true);
        return thread;
    });
    private static long request;

    private record Inspected(ModelPackArchive.Inspection archive, Map<String, ModelPackSelection.Conflict> conflicts) {}

    private record InlineImport(Consumer<UIElement> show, Consumer<Boolean> setBusy)
    {
        void showStatus(IKey message)
        {
            var label = UI.label(message).labelAnchor(0.5F, 0.5F);
            label.tooltip(message);
            this.show.accept(label);
        }
    }

    private ModelPackMenus()
    {}

    public static void addImport(ContextMenuManager menu, UIFormList list)
    {
        if (CubedAddonState.isEnabled())
        {
            UIContext context = list.getContext();
            menu.icons.add(new MenuIcon(Icons.DOWNLOAD, key("import"), MenuVerb.Slot.COMMON, () -> pickArchive(list, context)));
        }
    }

    static List<ModelForm> group(UIFormList list, Form clicked)
    {
        if (!list.selection.isGroup() || !list.selection.contains(clicked))
        {
            return List.of();
        }
        List<ModelForm> group = new ArrayList<>();
        for (Form form : list.selection.getItems())
        {
            if (!(form instanceof ModelForm model))
            {
                return List.of();
            }
            group.add(model);
        }
        return List.copyOf(group);
    }

    public static void addExport(ContextMenuManager menu, UIFormList list, Form clicked)
    {
        if (!CubedAddonState.isEnabled() || !(clicked instanceof ModelForm) || group(list, clicked).isEmpty())
        {
            return;
        }
        UIContext context = list.getContext();
        menu.icons.add(new MenuIcon(Icons.UPLOAD, key("export"), MenuVerb.Slot.COMMON, () -> exportPreview(list, context, clicked)));
    }

    private static boolean active(UIFormList list, UIContext context)
    {
        if (context == null || UIScreen.getCurrentMenu() != context.menu || list.getContext() != context || !CubedAddonState.isEnabled())
        {
            return false;
        }
        for (UIElement element = list; element != null; element = element.getParent())
        {
            if (!element.isVisible())
            {
                return false;
            }
        }
        return true;
    }

    public static boolean importDroppedArchive(UIBaseMenu menu, String[] paths)
    {
        UIContext context = menu.context;
        if (paths.length != 1 || !paths[0].toLowerCase(Locale.ROOT).endsWith(".zip")
            || !CubedAddonState.isEnabled() || context.hasContextMenu())
        {
            return false;
        }

        var window = MinecraftClient.getInstance().getWindow();
        double[] cursorX = new double[1];
        double[] cursorY = new double[1];
        /* GLFW reports the release position even when the game missed mouse motion during the drag. */
        GLFW.glfwGetCursorPos(window.getHandle(), cursorX, cursorY);
        int mouseX = (int) Math.floor(cursorX[0] * window.getScaledWidth() / window.getWidth());
        int mouseY = (int) Math.floor(cursorY[0] * window.getScaledHeight() / window.getHeight());

        UIElement layer = menu.getRoot();
        for (UIOverlayPanel overlay : layer.getChildren(UIOverlayPanel.class))
        {
            if (overlay.isVisible())
            {
                layer = overlay;
            }
        }

        List<UIFormList> lists = layer.getChildren(UIFormList.class);
        for (int i = lists.size() - 1; i >= 0; i--)
        {
            UIFormList list = lists.get(i);
            UIElement contents = list instanceof UIBBSPPFormList cubed ? cubed.contentArea : list.forms;
            if (!contents.isVisible() || !contents.isEnabled() || !contents.area.isInside(mouseX, mouseY)
                || !list.area.isInside(mouseX, mouseY) || !active(list, context))
            {
                continue;
            }

            Path path = Path.of(paths[0]).toAbsolutePath().normalize();
            if (!ModelPackArchive.hasModelPackManifest(path))
            {
                return false;
            }

            importPreview(context, path, null, () -> active(list, context), null);
            return true;
        }

        return false;
    }

    private static void pickArchive(UIFormList list, UIContext context)
    {
        if (active(list, context))
        {
            UIFileDialogs.pickFile(key("import"), null, new String[]{"*.zip"}, key("filter"), file ->
            {
                if (active(list, context))
                {
                    importPreview(context, file.toPath().toAbsolutePath().normalize(), null, () -> active(list, context), null);
                }
            });
        }
    }

    public static void previewArchive(UIContext context, Path path, BooleanSupplier active,
        Consumer<UIElement> show, Consumer<Boolean> setBusy)
    {
        importPreview(context, path, null, active, new InlineImport(show, setBusy));
    }

    public static void installArchive(Path path, BooleanSupplier active, Consumer<IKey> success, Consumer<IKey> failure)
    {
        var visible = List.copyOf(BBSModClient.getModels().getAvailableKeys());
        Path target = ModelPackInstall.destination();
        submit(() -> inspect(path, target, visible), data ->
        {
            if (!active.getAsBoolean()) return;
            try
            {
                var preview = ModelPackInstall.preview(path, data.archive(), data.conflicts());
                var chosen = preview.selection().freeze();
                if (chosen.isEmpty())
                {
                    failure.accept(key("error_target_conflict").format(path.getFileName()));
                    return;
                }
                installSelection(preview, chosen, active, success, error -> failure.accept(errorMessage(error)));
            }
            catch (Exception error)
            {
                failure.accept(errorMessage(error));
            }
        }, error -> failure.accept(errorMessage(error)));
    }

    private static Inspected inspect(Path path, Path target, List<String> visible) throws java.io.IOException
    {
        var inspection = ModelPackArchive.inspect(path, BbsModelPackAccess::isModelResource);
        var keys = inspection.manifest().entries().stream().filter(model -> !model.isBuiltIn())
            .map(ModelPackManifest.Model::modelKey).toList();
        return new Inspected(inspection, ModelPackSelection.conflicts(target, keys, visible));
    }

    private static void importPreview(UIContext context, Path path, ModelPackInstall.Preview previous,
        BooleanSupplier active, InlineImport inline)
    {
        long token = ++request;
        var visible = List.copyOf(BBSModClient.getModels().getAvailableKeys());
        Path target = ModelPackInstall.destination();
        if (inline == null) context.notifyInfo(key("scanning"));
        else inline.showStatus(key("scanning"));
        submit(() -> inspect(path, target, visible), data ->
        {
            if (token != request || !active.getAsBoolean())
            {
                return;
            }
            try
            {
                var preview = ModelPackInstall.preview(path, data.archive(), data.conflicts());
                if (previous != null && previous.inspection().fingerprint().equals(preview.inspection().fingerprint()))
                {
                    for (var model : preview.inspection().manifest().entries())
                    {
                        if (!previous.selection().selected(model.modelKey()))
                        {
                            preview.selection().select(model.modelKey(), false);
                        }
                    }
                    for (var category : preview.inspection().manifest().categories())
                    {
                        preview.selection().selectCategory(category.sourceId(), previous.selection().categorySelected(category.sourceId()));
                    }
                }
                var panel = new UIModelPackPreview(path.getFileName().toString(), target.toString(), preview.inspection().manifest(),
                    preview.inspection().files(), java.util.Set.of(), preview.selection(),
                    inline != null, ui -> install(context, preview, ui, active, inline));
                if (inline == null) open(context, panel);
                else inline.show().accept(panel);
            }
            catch (Exception error)
            {
                reportPreviewFailure(context, inline, error);
            }
        }, error ->
        {
            if (token == request && active.getAsBoolean()) reportPreviewFailure(context, inline, error);
        });
    }

    private static void reportPreviewFailure(UIContext context, InlineImport inline, Exception error)
    {
        if (inline == null) report(context, error);
        else inline.showStatus(errorMessage(error));
    }

    private static void install(UIContext context, ModelPackInstall.Preview preview, UIModelPackPreview panel,
        BooleanSupplier active, InlineImport inline)
    {
        if (!active.getAsBoolean() || !panel.isOpen())
        {
            return;
        }
        var chosen = preview.selection().freeze();
        if (chosen.isEmpty())
        {
            return;
        }
        panel.busy(true);
        if (inline != null) inline.setBusy().accept(true);
        installSelection(preview, chosen, () -> active.getAsBoolean() && panel.isOpen(), message ->
        {
            if (inline == null) panel.close();
            else
            {
                inline.setBusy().accept(false);
                importPreview(context, preview.archive(), null, active, inline);
            }
            context.notifySuccess(message);
        }, error -> handleInstallFailure(context, preview, panel, error, active, inline));
    }

    private static void installSelection(ModelPackInstall.Preview preview, ModelPackSelection.Commit chosen,
        BooleanSupplier active, Consumer<IKey> success, Consumer<Exception> failure)
    {
        submit(() -> ModelPackInstall.stage(preview.archive(), preview.inspection(), chosen), staged ->
        {
            try
            {
                if (!active.getAsBoolean()) return;
                ModelPackInstall.commit(preview, staged);
                success.accept(key("installed").format(chosen.models().size(), chosen.categories().size(), chosen.members()));
            }
            catch (Exception error)
            {
                failure.accept(error);
            }
            finally
            {
                submit(() ->
                {
                    staged.close();
                    return null;
                }, ignored -> {}, error -> BBSPlusPlusMod.LOGGER.warn("Could not clean model pack staging", error));
            }
        }, failure);
    }

    private static void handleInstallFailure(UIContext context, ModelPackInstall.Preview preview, UIModelPackPreview panel,
        Exception error, BooleanSupplier active, InlineImport inline)
    {
        if (!active.getAsBoolean() || !panel.isOpen())
        {
            return;
        }
        if (inline != null) inline.setBusy().accept(false);
        report(context, error);
        if (error instanceof ModelPackException pack && (pack.code() == ModelPackException.Code.ARCHIVE_CHANGED
            || pack.code() == ModelPackException.Code.TARGET_CONFLICT))
        {
            if (inline == null) panel.close();
            importPreview(context, preview.archive(), preview, active, inline);
        }
        else
        {
            panel.busy(false);
        }
    }

    private static void exportPreview(UIFormList list, UIContext context, Form clicked)
    {
        if (!active(list, context))
        {
            return;
        }
        List<ModelForm> group = group(list, clicked);
        if (group.isEmpty())
        {
            return;
        }
        ModelPackForms.Snapshot snapshot;
        try
        {
            snapshot = ModelPackForms.snapshot(list, group);
        }
        catch (Exception error)
        {
            report(context, error);
            return;
        }
        long token = ++request;
        String version = BbsModelPackAccess.version();
        context.notifyInfo(key("scanning"));
        submit(() -> ModelPackArchive.scan(snapshot.models(), snapshot.builtIns(), snapshot.categories(), version,
            BbsModelPackAccess::isModelResource), plan ->
        {
            if (token == request && active(list, context))
            {
                var panel = new UIModelPackPreview(key("export_contents").get(), "", plan.manifest(), plan.files(),
                    snapshot.models().keySet(), null, ui -> saveArchive(list, context, ui, plan));
                open(context, panel);
            }
        }, error ->
        {
            if (token == request && active(list, context)) report(context, error);
        });
    }

    private static void saveArchive(UIFormList list, UIContext context, UIModelPackPreview panel, ModelPackArchive.Export plan)
    {
        if (!active(list, context) || !panel.isOpen())
        {
            return;
        }
        String name;
        try
        {
            name = ModelPackPaths.relative(panel.filename());
            if (name.indexOf('/') >= 0)
            {
                throw new ModelPackException(ModelPackException.Code.INVALID_PATH, name);
            }
        }
        catch (Exception error)
        {
            report(context, error);
            return;
        }
        Path suggested = BBSMod.getAssetsPath("models").getParentFile().toPath().getParent()
            .resolve(PackSaveDialog.zipName(name));
        PackSaveDialog.open(key("save"), key("filter"), suggested, target ->
        {
            if (!active(list, context) || !panel.isOpen())
            {
                return;
            }
            panel.busy(true);
            submit(() ->
            {
                ModelPackArchive.write(target, plan, BbsModelPackAccess::isModelResource);
                return target;
            }, saved ->
            {
                if (panel.isOpen()) panel.close();
                if (active(list, context)) context.notifySuccess(key("exported").format(saved.toString()));
            }, error ->
            {
                if (panel.isOpen()) panel.busy(false);
                if (active(list, context)) report(context, error);
            });
        });
    }

    private static void open(UIContext context, UIModelPackPreview panel)
    {
        BbsDialogs.openOverlay(context, panel.asOverlay(), 0.82F, 0.86F);
    }

    private static void report(UIContext context, Exception error)
    {
        context.notifyError(errorMessage(error));
    }

    private static IKey errorMessage(Exception error)
    {
        BBSPlusPlusMod.LOGGER.warn("Model pack operation failed", error);
        return error instanceof ModelPackException pack
            ? key("error_" + pack.code().name().toLowerCase(Locale.ROOT)).format(pack.getMessage())
            : key("error_install_failed").format(error.getMessage());
    }

    private static <T> void submit(Callable<T> task, Consumer<T> success, Consumer<Exception> failure)
    {
        WORKER.execute(() ->
        {
            try
            {
                T result = task.call();
                MinecraftClient.getInstance().execute(() -> success.accept(result));
            }
            catch (Exception error)
            {
                MinecraftClient.getInstance().execute(() -> failure.accept(error));
            }
        });
    }
}
