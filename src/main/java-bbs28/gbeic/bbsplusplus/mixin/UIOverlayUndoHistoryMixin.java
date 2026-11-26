package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.ui.film.utils.undo.UIUndoHistoryOverlay;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(UIOverlay.class)
public class UIOverlayUndoHistoryMixin
{
    @Inject(method = "addOverlay", at = @At("HEAD"))
    private static void bbspp$widenUndoHistory(UIContext context, UIOverlayPanel panel, CallbackInfoReturnable<UIOverlay> cir)
    {
        if (panel instanceof UIUndoHistoryOverlay && panel.getFlex().w.value == 0F && panel.getFlex().w.offset == 200)
        {
            panel.w(520);
        }
    }
}
