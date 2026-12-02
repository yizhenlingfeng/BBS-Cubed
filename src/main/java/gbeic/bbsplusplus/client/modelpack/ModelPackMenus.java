package gbeic.bbsplusplus.client.modelpack;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import gbeic.bbsplusplus.mixin.ModelPackFileDialogsInvoker;
import gbeic.bbsplusplus.settings.CubedAddonState;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.UIFileDialogs;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.MenuIcon;
import mchorse.bbs_mod.ui.utils.context.MenuVerb;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

    private static void pickArchive(UIFormList list, UIContext context)
    {
        if (active(list, context))
        {
            UIFileDialogs.pickFile(key("import"), null, new String[]{"*.zip"}, key("filter"), file ->
            {
                if (active(list, context))
                {
                    importPreview(list, context, file.toPath().toAbsolutePath().normalize(), null);
                }
            });
        }
    }

    private static void importPreview(UIFormList list, UIContext context, Path path, ModelPackInstall.Preview previous)
    {
        long token = ++request;
        var visible = List.copyOf(BBSModClient.getModels().getAvailableKeys());
        Path target = ModelPackInstall.destination();
        context.notifyInfo(key("scanning"));
        submit(() ->
        {
            var inspection = ModelPackArchive.inspect(path, BbsModelPackAccess::isModelResource);
            var keys = inspection.manifest().entries().stream().map(ModelPackManifest.Model::modelKey).toList();
            return new Inspected(inspection, ModelPackSelection.conflicts(target, keys, visible));
        }, data ->
        {
            if (token != request || !active(list, context))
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
                    ui -> install(list, context, preview, ui));
                open(context, panel);
            }
            catch (Exception error)
            {
                report(context, error);
            }
        }, error ->
        {
            if (token == request && active(list, context)) report(context, error);
        });
    }

    private static void install(UIFormList list, UIContext context, ModelPackInstall.Preview preview, UIModelPackPreview panel)
    {
        if (!active(list, context) || !panel.hasParent())
        {
            return;
        }
        var chosen = preview.selection().freeze();
        if (chosen.isEmpty())
        {
            return;
        }
        panel.busy(true);
        submit(() -> ModelPackInstall.stage(preview.archive(), preview.inspection(), chosen), staged ->
        {
            try
            {
                if (active(list, context) && panel.hasParent())
                {
                    ModelPackInstall.commit(preview, staged, title -> key("import_suffix").format(title).get());
                    panel.close();
                    context.notifySuccess(key("installed").format(chosen.models().size(), chosen.categories().size(), chosen.members()));
                }
            }
            catch (Exception error)
            {
                handleInstallFailure(list, context, preview, panel, error);
            }
            finally
            {
                submit(() ->
                {
                    staged.close();
                    return null;
                }, ignored -> {}, error -> report(context, error));
            }
        }, error -> handleInstallFailure(list, context, preview, panel, error));
    }

    private static void handleInstallFailure(UIFormList list, UIContext context, ModelPackInstall.Preview preview,
        UIModelPackPreview panel, Exception error)
    {
        if (!active(list, context) || !panel.hasParent())
        {
            return;
        }
        report(context, error);
        if (error instanceof ModelPackException pack && (pack.code() == ModelPackException.Code.ARCHIVE_CHANGED
            || pack.code() == ModelPackException.Code.TARGET_CONFLICT))
        {
            panel.close();
            importPreview(list, context, preview.archive(), preview);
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
        submit(() -> ModelPackArchive.scan(snapshot.models(), snapshot.categories(), version, BbsModelPackAccess::isModelResource), plan ->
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
        if (!active(list, context) || !panel.hasParent())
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
        String title = key("save").get();
        String description = key("filter").get();
        String suggested = BBSMod.getAssetsPath("models").getParentFile().toPath().getParent().resolve(zipName(name)).toString();
        ModelPackFileDialogsInvoker.bbspp$open(() ->
        {
            TinyFileDialogs.tinyfd_setGlobalInt(TinyFileDialogs.tinyfd_winUtf8, 1);
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                var filter = stack.mallocPointer(1);
                filter.put(stack.UTF8("*.zip")).flip();
                return TinyFileDialogs.tinyfd_saveFileDialog(title, suggested, filter, description);
            }
        }, file ->
        {
            if (!active(list, context) || !panel.hasParent())
            {
                return;
            }
            Path path = file.toPath().toAbsolutePath().normalize();
            Path target = path.resolveSibling(zipName(path.getFileName().toString()));
            panel.busy(true);
            submit(() ->
            {
                ModelPackArchive.write(target, plan, BbsModelPackAccess::isModelResource);
                return target;
            }, saved ->
            {
                if (panel.hasParent()) panel.close();
                if (active(list, context)) context.notifySuccess(key("exported").format(saved.toString()));
            }, error ->
            {
                if (panel.hasParent()) panel.busy(false);
                if (active(list, context)) report(context, error);
            });
        });
    }

    private static String zipName(String name)
    {
        return name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name : name + ".zip";
    }

    private static void open(UIContext context, UIModelPackPreview panel)
    {
        BbsDialogs.openOverlay(context, panel, 0.82F, 0.86F);
    }

    private static void report(UIContext context, Exception error)
    {
        BBSPlusPlusMod.LOGGER.warn("Model pack operation failed", error);
        IKey message = error instanceof ModelPackException pack
            ? key("error_" + pack.code().name().toLowerCase(Locale.ROOT)).format(pack.getMessage())
            : key("error_install_failed").format(error.getMessage());
        context.notifyError(message);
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
