package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.particlepack.ParticlePackList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.items.UIItemGrid;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIListGrid;
import mchorse.bbs_mod.ui.utils.GridLayout;
import mchorse.bbs_mod.ui.utils.cells.CellState;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.colors.Colors;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIListGrid.class, remap = false)
public abstract class UIListGridParticlePackMixin<T> extends UIItemGrid<T>
{
    @Shadow @Final private UIList<T> source;

    protected UIListGridParticlePackMixin(GridLayout layout)
    {
        super(null, layout);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbspp$attachTileMenu(UIList<T> list, CallbackInfo ci)
    {
        if (list instanceof ParticlePackList packs)
        {
            list.context(menu ->
            {
                UIContext context = this.getContext();
                if (context == null || !this.isVisible() || !this.area.isInside(context)) return;

                int index = this.indexAt(this.contentX(context), this.contentY(context));
                DataPath row = index < 0 ? null : (DataPath) this.visible().get(index);
                packs.bbspp$addParticlePackIcons(menu, context, row);
            });
        }
    }

    @Override
    protected boolean pressItem(int index, UIContext context)
    {
        if (this.source instanceof ParticlePackList packs && this.visible().get(index) instanceof DataPath row
            && packs.bbspp$clickParticlePack(row))
        {
            return true;
        }
        return super.pressItem(index, context);
    }

    @Inject(method = "renderCell", at = @At("RETURN"))
    private void bbspp$renderParticlePackSelection(UIContext context, T item, int x, int y, int w, int h,
        CellState state, CallbackInfo ci)
    {
        if (this.source instanceof ParticlePackList packs && item instanceof DataPath row && packs.bbspp$isParticlePackSelected(row))
        {
            context.batcher.box(x, y, x + 2, y + h, Colors.A100 | Colors.POSITIVE);
        }
    }
}
