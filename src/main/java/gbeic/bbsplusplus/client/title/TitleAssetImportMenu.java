package gbeic.bbsplusplus.client.title;

import gbeic.bbsplusplus.client.filmpack.FilmPackImportMenus;
import gbeic.bbsplusplus.mixin.ModelPackFileDialogsInvoker;
import gbeic.bbsplusplus.settings.CubedAddonState;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.UI;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

final class TitleAssetImportMenu extends UIBaseMenu
{
    private final TitleScreen parent;
    private final UIStringList archives;
    private final UIElement preview = new UIElement();
    private final UIButton addZip;
    private String previewPath;

    private TitleAssetImportMenu(TitleScreen parent)
    {
        this.parent = parent;
        this.archives = new UIStringList(list -> this.previewSelected());
        this.archives.scroll.cancelScrollEdge = true;
        var title = UI.label(key("title"));
        title.relative(this.main).xy(12, 12).w(1F, -24).h(20);
        var hint = UI.label(key("hint"));
        hint.relative(this.main).xy(12, 32).w(1F, -24).h(20);
        this.preview.relative(this.main).xy(12, 54).w(0.66F, -16).h(1F, -92);
        this.archives.background();
        this.archives.relative(this.main).x(0.66F, 4).y(54).w(0.34F, -16).h(1F, -92);
        this.addZip = new UIButton(key("add_zip"), button -> this.pickArchives());
        this.addZip.relative(this.main).x(12).y(1F, -32).w(0.66F, -16).h(20);
        UIButton back = new UIButton(key("back"), button -> this.closeMenu());
        back.relative(this.main).x(0.66F, 4).y(1F, -32).w(0.34F, -16).h(20);
        this.main.add(title, hint, this.preview, this.archives, this.addZip, back);
        this.showPreview(UI.label(key("empty")).labelAnchor(0.5F, 0.5F));
    }

    static void open(TitleScreen parent)
    {
        if (CubedAddonState.isEnabled())
        {
            UIScreen.open(new TitleAssetImportMenu(parent));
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
        }, files ->
        {
            if (!this.active()) return;
            String selected = this.archives.getCurrentFirst();
            for (String path : files.getPath().split("\\|"))
            {
                this.addArchive(Path.of(path));
            }
            if (selected != null) this.archives.setCurrent(selected);
            else if (!this.archives.getList().isEmpty()) this.archives.setIndex(0);
            this.previewSelected();
        });
    }

    private void addArchive(Path file)
    {
        Path path = file.toAbsolutePath().normalize();
        String entry = path.toString();
        if (zip(path) && Files.isRegularFile(path) && !this.archives.getList().contains(entry))
        {
            this.archives.add(entry);
        }
    }

    private static boolean zip(Path path)
    {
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
        if (!this.active() || Objects.equals(selected, this.previewPath)) return;

        this.previewPath = selected;
        if (selected == null)
        {
            this.showPreview(UI.label(key("empty")).labelAnchor(0.5F, 0.5F));
            return;
        }
        FilmPackImportMenus.previewArchive(this.context, Path.of(selected),
            () -> this.active() && selected.equals(this.previewPath), this::showPreview, this::setImportBusy);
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
        this.archives.setEnabled(!busy);
        this.addZip.setEnabled(!busy);
    }

    @Override
    public boolean canHideHUD()
    {
        return false;
    }

    @Override
    protected void preRenderMenu(UIRenderingContext context)
    {
        context.batcher.box(0, 0, this.width, this.height, 0xFF17191D);
    }

    @Override
    protected void closeMenu()
    {
        MinecraftClient.getInstance().setScreen(this.parent);
    }

    private static IKey key(String name)
    {
        return L10n.lang("bbspp.ui.title_import." + name);
    }
}
