package gbeic.bbsplusplus.client.title;

import mchorse.bbs_mod.ui.framework.UIScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;

final class TitleAssetImportScreen extends UIScreen
{
    private final TitleScreen parent;
    private final TitleAssetImportMenu menu;

    TitleAssetImportScreen(TitleScreen parent, TitleAssetImportMenu menu)
    {
        super(Text.translatable("bbspp.ui.title_import.title"), menu);
        this.parent = parent;
        this.menu = menu;
    }

    @Override
    public void acceptFilePaths(String[] paths)
    {
        this.menu.acceptPaths(paths);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta)
    {
        if (this.parent.width != this.width || this.parent.height != this.height)
        {
            this.parent.resize(this.client, this.width, this.height);
        }
        this.parent.render(context, -1, -1, delta);
        context.draw();
        super.render(context, mouseX, mouseY, delta);
    }
}
