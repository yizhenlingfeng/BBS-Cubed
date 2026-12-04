package gbeic.bbsplusplus.client.title;

import gbeic.bbsplusplus.client.filmpack.FilmPackImportMenus;
import gbeic.bbsplusplus.client.filmpack.FilmPackImportMenus.ArchiveType;
import gbeic.bbsplusplus.mixin.ModelPackFileDialogsInvoker;
import gbeic.bbsplusplus.settings.CubedAddonState;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class TitleAssetImportMenu extends UIBaseMenu
{
    private final ImportPanel panel = new ImportPanel();
    private final UIStringList archives;
    private final Map<String, ArchiveType> archiveTypes = new HashMap<>();
    private final UIElement preview = new UIElement();
    private final UIButton addZip;
    private final UIButton importAll;
    private String previewPath;
    private long previewRevision;
    private boolean busy;

    private TitleAssetImportMenu(TitleScreen parent)
    {
        var layer = new UIOverlay()
        {
            @Override
            public void closeItself()
            {
                if (!TitleAssetImportMenu.this.busy) super.closeItself();
            }
        };
        this.panel.relative(layer).xy(0.5F, 0.5F).anchor(0.5F).bounds(layer, 0);
        this.panel.close.tooltip(key("back"));
        this.panel.onClose(event -> MinecraftClient.getInstance().setScreen(parent));

        var content = this.panel.content;
        this.preview.relative(content).xy(9, 10).w(0.65F, -13).h(1F, -45);
        this.archives = new UIStringList(list -> this.previewSelected())
        {
            @Override
            protected String elementToString(UIContext context, int index, String path)
            {
                return Path.of(path).getFileName().toString();
            }

            @Override
            protected int rowColor(String path)
            {
                ArchiveType type = TitleAssetImportMenu.this.archiveTypes.get(path);
                return type == null ? super.rowColor(path) : type.rowColor();
            }

            @Override
            protected void renderElementPart(UIContext context, String path, int index, int x, int y, boolean hover, boolean selected)
            {
                var font = context.batcher.getFont();
                int inset = this.rowContentX(path);
                int textX = x + inset;
                int textY = y + (this.scroll.scrollItemSize - font.getHeight()) / 2;
                int width = Math.max(0, this.area.w - inset - 8);
                ArchiveType archiveType = TitleAssetImportMenu.this.archiveTypes.get(path);
                String type = archiveType == null ? "" : archiveType.label().get();
                int gap = 6;
                int typeWidth = type.isEmpty() ? 0 : font.getWidth(type) + gap;
                int nameWidth = Math.max(0, width - typeWidth);
                String name = this.elementToString(context, index, path);
                if (font.getWidth(name) > nameWidth) name = font.limitToWidth(name, nameWidth);

                context.batcher.textShadow(name, textX, textY, RowStyle.textColor(hover || selected));
                if (!type.isEmpty())
                {
                    int typeX = name.isEmpty() ? textX : textX + font.getWidth(name) + gap;
                    context.batcher.textShadow(type, typeX, textY, Colors.LIGHTER_GRAY);
                }
            }
        };
        this.archives.scroll.cancelScrollEdge = true;
        this.archives.background();
        this.archives.relative(content).x(0.65F, 4).y(10).w(0.35F, -13).h(1F, -45);
        this.addZip = new UIButton(key("add_zip"), button -> this.pickArchives());
        this.addZip.relative(content).x(9).y(1F, -28).w(0.65F, -13).h(20);
        this.importAll = new UIButton(key("import_all"), button -> this.importAll());
        this.importAll.relative(content).x(0.65F, 4).y(1F, -28).w(0.35F, -13).h(20);
        this.importAll.tooltip(key("import_all_hint"));
        this.importAll.setEnabled(false);
        content.add(this.preview, this.archives, this.addZip, this.importAll);
        UIOverlay.setupPanel(this.context, layer, this.panel);
        this.showPreview(UI.label(key("empty")).labelAnchor(0.5F, 0.5F));
    }

    static void open(TitleScreen parent)
    {
        if (CubedAddonState.isEnabled())
        {
            MinecraftClient.getInstance().setScreen(new TitleAssetImportScreen(parent, new TitleAssetImportMenu(parent)));
        }
    }

    void acceptPaths(String[] paths)
    {
        if (!this.active() || this.busy) return;
        String selected = this.archives.getCurrentFirst();
        List<Path> added = new ArrayList<>();
        for (String file : paths)
        {
            Path path = Path.of(file).toAbsolutePath().normalize();
            String entry = path.toString();
            if (zip(path) && Files.isRegularFile(path) && !this.archives.getList().contains(entry))
            {
                this.archives.add(entry);
                added.add(path);
            }
        }
        if (selected != null) this.archives.setCurrent(selected);
        else if (!this.archives.getList().isEmpty()) this.archives.setIndex(0);
        if (!added.isEmpty()) this.importAll.setEnabled(true);
        this.previewSelected();

        for (Path path : added)
        {
            FilmPackImportMenus.identifyArchive(path, type ->
            {
                if (this.active()) this.archiveTypes.put(path.toString(), type);
            });
        }
    }

    private void pickArchives()
    {
        String title = key("add_zip").get();
        String filter = key("zip_filter").get();
        Path start = MinecraftClient.getInstance().runDirectory.toPath().toAbsolutePath();
        ModelPackFileDialogsInvoker.bbspp$open(() ->
        {
            TinyFileDialogs.tinyfd_setGlobalInt(TinyFileDialogs.tinyfd_winUtf8, 1);
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                var patterns = stack.mallocPointer(1);
                patterns.put(stack.UTF8("*.zip")).flip();
                return TinyFileDialogs.tinyfd_openFileDialog(title, start + File.separator, patterns, filter, true);
            }
        }, files -> this.acceptPaths(files.getPath().split("\\|")));
    }

    private static boolean zip(Path path)
    {
        if (path.getFileName() == null) return false;
        String name = path.getFileName().toString();
        return name.length() >= 4 && name.regionMatches(true, name.length() - 4, ".zip", 0, 4);
    }

    private boolean active()
    {
        return CubedAddonState.isEnabled() && UIScreen.getCurrentMenu() == this;
    }

    private void previewSelected()
    {
        String selected = this.archives.getCurrentFirst();
        if (!this.active() || this.busy || Objects.equals(selected, this.previewPath)) return;

        this.previewPath = selected;
        long revision = ++this.previewRevision;
        if (selected == null)
        {
            this.showPreview(UI.label(key("empty")).labelAnchor(0.5F, 0.5F));
            return;
        }
        this.archives.tooltip(IKey.constant(selected));
        FilmPackImportMenus.previewArchive(this.context, Path.of(selected),
            () -> this.active() && revision == this.previewRevision, this::showPreview, this::setImportBusy);
    }

    private void importAll()
    {
        if (!this.active() || this.busy || this.archives.getList().isEmpty()) return;
        this.previewPath = null;
        this.previewRevision++;
        FilmPackImportMenus.importAll(this.context, this.archives.getList().stream().map(Path::of).toList(),
            this::active, this::showPreview, this::setImportBusy);
    }

    private void showPreview(UIElement content)
    {
        this.preview.removeAll();
        content.full(this.preview);
        this.preview.add(content);
        this.preview.resize();
    }

    private void setImportBusy(boolean busy)
    {
        this.busy = busy;
        this.archives.setEnabled(!busy);
        this.addZip.setEnabled(!busy);
        this.importAll.setEnabled(!busy && !this.archives.getList().isEmpty());
        this.panel.close.setEnabled(!busy);
    }

    @Override
    public boolean canHideHUD()
    {
        return false;
    }

    @Override
    protected void closeMenu()
    {
        this.panel.close();
    }

    private static IKey key(String name)
    {
        return L10n.lang("bbspp.ui.title_import." + name);
    }

    private static final class ImportPanel extends UIOverlayPanel
    {
        private ImportPanel()
        {
            super(key("title"));
            this.wh(0.86F, 0.79F);
        }

        @Override
        public void resize()
        {
            var viewport = this.getParent().area;
            var flex = this.getFlex();
            int width = Math.max(1, viewport.w);
            int height = Math.max(1, viewport.h);

            // A proportional size is the default. The native grip switches to pixels.
            flex.w.max = flex.w.value == 0F ? width : Math.min(500, Math.max(1, width - 16));
            flex.h.max = flex.h.value == 0F ? height : Math.min(248, Math.max(1, height - 16));
            flex.w.min = Math.min(320, flex.w.max);
            flex.h.min = Math.min(160, flex.h.max);
            super.resize();
        }
    }
}
