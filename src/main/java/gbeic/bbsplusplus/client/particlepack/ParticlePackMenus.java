package gbeic.bbsplusplus.client.particlepack;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import gbeic.bbsplusplus.client.ui.PackSaveDialog;
import gbeic.bbsplusplus.client.ui.film.FilmLibrarySelection;
import gbeic.bbsplusplus.settings.CubedAddonState;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.renderers.ParticleFormRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIFileDialogs;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.MenuIcon;
import mchorse.bbs_mod.ui.utils.context.MenuVerb;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static gbeic.bbsplusplus.client.particlepack.UIParticlePackPreview.key;

public final class ParticlePackMenus
{
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task ->
    {
        Thread thread = new Thread(task, "BBS particle packs");
        thread.setDaemon(true);
        return thread;
    });

    private record Import(ParticlePackArchive.Pack pack, Map<String, ParticlePackFiles.Status> files) {}

    private record InlineImport(Consumer<UIElement> show, Consumer<Boolean> setBusy)
    {
        void status(IKey message)
        {
            var label = UI.label(message).labelAnchor(0.5F, 0.5F);
            label.tooltip(message);
            this.show.accept(label);
        }
    }

    private final UIParticleSchemePanel panel;
    private final FilmLibrarySelection selection = new FilmLibrarySelection();
    private ParticleScheme editor;
    private MapType savedEditor;
    private long revision = CubedAddonState.revision();
    private long request;

    private ParticlePackMenus(UIParticleSchemePanel panel)
    {
        this.panel = panel;
    }

    public static ParticlePackMenus attach(UIParticleSchemePanel panel)
    {
        ParticlePackMenus packs = new ParticlePackMenus(panel);
        ((ParticlePackList) panel.overlay.namesList).bbspp$attachParticlePack(packs);
        IKey original = panel.overlay.title.label;
        panel.overlay.title.label = () ->
        {
            int count = packs.enabled() ? packs.selection.size() : 0;
            return count == 0 ? original.get() : key("selected_title").format(original.get(), count).get();
        };
        return packs;
    }

    public void editorFilled(ParticleScheme data, boolean applyingUndo)
    {
        /* Section binding adds defaults to old files. Snapshot the bound editor on a fresh load. */
        if (!applyingUndo && this.editor != data)
        {
            this.savedEditor = data == null ? null : data.toData().asMap();
        }
        this.editor = data;
    }

    public void editorSaved()
    {
        if (this.editor == null) return;
        MapType current = this.editor.toData().asMap();
        if (current.equals(this.savedEditor)) return;

        /* The native save API returns void, so verify the saved data. */
        var saved = BBSModClient.getParticles().load(this.editor.getId());
        if (saved != null && current.equals(saved.toData().asMap())) this.savedEditor = current;
    }

    private boolean enabled()
    {
        long current = CubedAddonState.revision();
        if (this.revision != current)
        {
            this.selection.clear();
            this.revision = current;
            this.request++;
        }
        return CubedAddonState.isEnabled();
    }

    public boolean contains(DataPath row)
    {
        return this.enabled() && this.selection.contains(row);
    }

    public void retain(Collection<DataPath> rows)
    {
        if (this.enabled()) this.selection.retain(rows);
    }

    public boolean click(DataPath row, List<DataPath> visible)
    {
        return this.enabled() && this.selection.click(row, visible, Window.isCtrlPressed(), Window.isShiftPressed());
    }

    public void addMenuIcons(ContextMenuManager menu, UIContext context, DataPath row)
    {
        if (!this.enabled()) return;
        if (row == null)
        {
            menu.icons.add(new MenuIcon(Icons.DOWNLOAD, key("import"), MenuVerb.Slot.COMMON, () -> this.pickArchive(context)));
        }
        else if (!row.folder)
        {
            List<String> keys = this.selection.hasGroup(row) ? this.selection.group(row) : List.of(row.toString());
            menu.icons.add(new MenuIcon(Icons.UPLOAD, key("export"), MenuVerb.Slot.COMMON, () -> this.export(context, keys)));
        }
    }

    private boolean active(UIContext context)
    {
        if (!this.enabled() || context == null || UIScreen.getCurrentMenu() != context.menu
            || this.panel.overlay.namesList.getContext() != context || !this.panel.overlay.hasParent())
        {
            return false;
        }
        for (UIElement element = this.panel.overlay.names; element != null; element = element.getParent())
        {
            if (!element.isVisible()) return false;
        }
        return true;
    }

    private boolean current(UIContext context, long token)
    {
        return this.active(context) && this.request == token;
    }

    private void export(UIContext context, List<String> keys)
    {
        if (!this.active(context)) return;
        long token = ++this.request;
        ParticleScheme editor = this.panel.getData();
        if (editor != null && keys.contains(editor.getId()) && !editor.toData().equals(this.savedEditor))
        {
            var confirm = new UIConfirmOverlayPanel(key("unsaved_title"), key("unsaved").format(editor.getId()), accepted ->
            {
                if (!accepted || !this.current(context, token) || this.panel.getData() != editor) return;
                if (!BBSModClient.getParticles().save(editor.getId(), editor.toData().asMap()))
                {
                    report(context, new IOException(key("save_failed").format(editor.getId()).get()));
                    return;
                }
                this.savedEditor = editor.toData().asMap();
                ParticleFormRenderer.lastUpdate = System.currentTimeMillis();
                this.gather(context, token, keys);
            });
            confirm.confirm.label = key("save_and_continue");
            confirm.confirm.w(120);
            BbsDialogs.openOverlay(context, confirm, 320, 111);
            return;
        }
        this.gather(context, token, keys);
    }

    private void gather(UIContext context, long token, List<String> keys)
    {
        context.notifyInfo(key("scanning"));
        submit(() -> new ParticlePackFiles().gather(keys), pack ->
        {
            if (!this.current(context, token)) return;
            try
            {
                String source = keys.size() == 1 ? keys.get(0) : key("selected_source").format(keys.size()).get();
                var preview = new UIParticlePackPreview(source, pack, null, false, ui -> this.save(context, token, ui, pack));
                BbsDialogs.openOverlay(context, preview.asOverlay(), 0.82F, 0.86F);
            }
            catch (IOException error)
            {
                report(context, error);
            }
        }, error ->
        {
            if (this.current(context, token)) report(context, error);
        });
    }

    private void save(UIContext context, long token, UIParticlePackPreview preview, ParticlePackArchive.Pack pack)
    {
        if (!this.current(context, token) || !preview.isOpen()) return;
        String key = pack.particles().get(0).key();
        String suggestedName = pack.particles().size() == 1 ? key.substring(key.lastIndexOf('/') + 1) + ".zip" : "bbs-particle-pack.zip";
        Path suggested = BBSMod.getAssetsFolder().toPath().toAbsolutePath().getParent().resolve(suggestedName);
        PackSaveDialog.open(key("save"), key("filter"), suggested, target ->
        {
            if (!this.current(context, token) || !preview.isOpen()) return;
            preview.busy(true);
            submit(() ->
            {
                ParticlePackArchive.write(target, pack);
                return target;
            }, saved ->
            {
                if (preview.isOpen()) preview.close();
                if (this.current(context, token)) context.notifySuccess(key("exported").format(saved.toString()));
            }, error ->
            {
                if (preview.isOpen()) preview.busy(false);
                if (this.current(context, token)) report(context, error);
            });
        });
    }

    private void pickArchive(UIContext context)
    {
        if (!this.active(context)) return;
        long token = ++this.request;
        UIFileDialogs.pickFile(key("import"), null, new String[]{"*.zip"}, key("filter"), file ->
        {
            if (this.current(context, token))
            {
                importPreview(context, file.toPath(), () -> this.current(context, token), null, this.panel::requestNames);
            }
        });
    }

    public static void previewArchive(UIContext context, Path source, BooleanSupplier active,
        Consumer<UIElement> show, Consumer<Boolean> setBusy)
    {
        importPreview(context, source, active, new InlineImport(show, setBusy), () -> {});
    }

    public static void installArchive(Path source, BooleanSupplier active, Consumer<IKey> success, Consumer<IKey> failure)
    {
        Consumer<Exception> failed = error ->
        {
            if (active.getAsBoolean()) failure.accept(errorMessage(error));
        };
        submit(() -> inspect(source), data ->
        {
            if (!active.getAsBoolean()) return;
            try
            {
                Set<String> selected = ParticlePackFiles.installable(data.pack(), data.files());
                if (selected.isEmpty())
                {
                    failure.accept(key("no_installable"));
                    return;
                }
                installSelection(data.pack(), selected, message ->
                {
                    if (!active.getAsBoolean()) return;
                    int skipped = data.pack().particles().size() - selected.size();
                    success.accept(skipped == 0 ? message : key("installed_partial").format(selected.size(), skipped));
                }, failed);
            }
            catch (IOException error)
            {
                failed.accept(error);
            }
        }, failed);
    }

    private static Import inspect(Path source) throws IOException
    {
        var pack = ParticlePackArchive.read(source);
        return new Import(pack, new ParticlePackFiles().inspect(pack));
    }

    private static void importPreview(UIContext context, Path source, BooleanSupplier active, InlineImport inline, Runnable refresh)
    {
        Consumer<Exception> failed = error ->
        {
            if (!active.getAsBoolean()) return;
            if (inline == null) report(context, error);
            else inline.status(errorMessage(error));
        };
        if (inline == null) context.notifyInfo(key("scanning"));
        else inline.status(key("scanning"));
        submit(() -> inspect(source), data ->
        {
            if (!active.getAsBoolean()) return;
            try
            {
                var preview = new UIParticlePackPreview(source.getFileName().toString(), data.pack(), data.files(), inline != null,
                    ui -> install(context, source, ui, data.pack(), active, inline, refresh));
                if (inline == null) BbsDialogs.openOverlay(context, preview.asOverlay(), 0.82F, 0.86F);
                else inline.show().accept(preview);
            }
            catch (IOException error)
            {
                failed.accept(error);
            }
        }, failed);
    }

    private static void install(UIContext context, Path source, UIParticlePackPreview preview, ParticlePackArchive.Pack pack,
        BooleanSupplier active, InlineImport inline, Runnable refresh)
    {
        if (!active.getAsBoolean() || !preview.isOpen()) return;
        Set<String> selected = preview.selected();
        if (selected.isEmpty()) return;
        preview.busy(true);
        if (inline != null) inline.setBusy().accept(true);
        installSelection(pack, selected, message ->
        {
            refresh.run();
            if (inline == null && preview.isOpen()) preview.close();
            if (active.getAsBoolean())
            {
                if (inline != null)
                {
                    inline.setBusy().accept(false);
                    importPreview(context, source, active, inline, refresh);
                }
                context.notifySuccess(message);
            }
        }, error ->
        {
            if (preview.isOpen()) preview.busy(false);
            if (!active.getAsBoolean()) return;
            if (inline != null) inline.setBusy().accept(false);
            report(context, error);
            if (error instanceof FileAlreadyExistsException && preview.isOpen())
            {
                if (inline == null) preview.close();
                importPreview(context, source, active, inline, refresh);
            }
        });
    }

    private static void installSelection(ParticlePackArchive.Pack pack, Set<String> selected,
        Consumer<IKey> success, Consumer<Exception> failure)
    {
        submit(() ->
        {
            Set<String> files = ParticlePackFiles.filesFor(pack, selected);
            new ParticlePackFiles().install(pack, selected);
            return files;
        }, installed ->
        {
            for (String path : installed)
            {
                if (path.startsWith("textures/")) BBSModClient.getTextures().delete(Link.assets(path));
            }
            ParticleFormRenderer.lastUpdate = System.currentTimeMillis();
            success.accept(key("installed").format(selected.size()));
        }, failure);
    }

    private static IKey errorMessage(Exception error)
    {
        BBSPlusPlusMod.LOGGER.warn("Particle pack operation failed", error);
        return key("error").format(error.getMessage());
    }

    private static void report(UIContext context, Exception error)
    {
        context.notifyError(errorMessage(error));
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
