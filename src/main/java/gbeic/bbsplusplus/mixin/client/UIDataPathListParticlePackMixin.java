package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.client.particlepack.ParticlePackList;
import gbeic.bbsplusplus.client.particlepack.ParticlePackMenus;
import gbeic.bbsplusplus.client.ui.film.IFilmLibraryPathList;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.colors.Colors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

@Mixin(value = UIDataPathList.class, remap = false)
public abstract class UIDataPathListParticlePackMixin extends UIList<DataPath> implements ParticlePackList
{
    @Shadow private Set<DataPath> hierarchy;

    @Unique private ParticlePackMenus bbspp$particlePacks;

    protected UIDataPathListParticlePackMixin(Consumer<List<DataPath>> callback)
    {
        super(callback);
    }

    @Override
    public void bbspp$attachParticlePack(ParticlePackMenus packs)
    {
        this.bbspp$particlePacks = packs;
        this.context(menu ->
        {
            UIContext context = this.getContext();
            if (context != null && this.isVisible() && this.area.isInside(context))
            {
                int index = this.getIndexAtCursor(context);
                DataPath row = this.exists(index) ? this.list.get(index) : null;
                this.bbspp$addParticlePackIcons(menu, context, row);
            }
        });
    }

    @Override
    public boolean bbspp$clickParticlePack(DataPath row)
    {
        return this.bbspp$particlePacks != null && this.hierarchy.contains(row)
            && this.bbspp$particlePacks.click(row, this.visible());
    }

    @Override
    public boolean bbspp$isParticlePackSelected(DataPath row)
    {
        return this.bbspp$particlePacks != null && this.bbspp$particlePacks.contains(row);
    }

    @Override
    public void bbspp$addParticlePackIcons(ContextMenuManager menu, UIContext context, DataPath row)
    {
        if (this.bbspp$particlePacks != null) this.bbspp$particlePacks.addMenuIcons(menu, context, row);
    }

    @Inject(method = {"fill", "removeFile"}, at = @At("RETURN"), require = 1)
    private void bbspp$pruneParticlePackSelection(CallbackInfo ci)
    {
        if (this.bbspp$particlePacks != null) this.bbspp$particlePacks.retain(this.hierarchy);
    }

    @Override
    public void renderListElement(UIContext context, DataPath row, int index, int x, int y,
        boolean hover, boolean selected)
    {
        super.renderListElement(context, row, index, x, y, hover, selected);
        if (this.bbspp$isParticlePackSelected(row) || ((IFilmLibraryPathList) (Object) this).bbspp$isFilmPackSelected(row))
        {
            context.batcher.box(x, y, x + 2, y + this.rowHeight(), Colors.A100 | Colors.POSITIVE);
        }
    }
}
