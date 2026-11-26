package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.settings.ModSettings;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(IUIKeyframeGraph.class)
public interface IUIKeyframeGraphMixin
{
    @Shadow
    Keyframe<?> getSelected();

    @Shadow
    List<UIKeyframeSheet> getSheets();

    @Inject(
        method = "addKeyframe(Lmchorse/bbs_mod/ui/framework/elements/input/keyframes/UIKeyframeSheet;FLjava/lang/Object;)Lmchorse/bbs_mod/utils/keyframes/Keyframe;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void bbspp$preventNegativeAddKeyframe(UIKeyframeSheet sheet, float tick, Object value,
                                                 CallbackInfoReturnable<Keyframe<?>> cir)
    {
        if (tick < 0 && ModSettings.preventNegativeKeyframes != null && ModSettings.preventNegativeKeyframes.get())
        {
            cir.setReturnValue(null);
        }
    }

    @ModifyVariable(method = "setTick(FZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float bbspp$capNegativeTickDrag(float tick)
    {
        if (ModSettings.preventNegativeKeyframes == null || !ModSettings.preventNegativeKeyframes.get())
        {
            return tick;
        }

        Keyframe<?> selected = this.getSelected();
        if (selected == null)
        {
            return tick;
        }

        float minTick = Float.MAX_VALUE;
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            for (Keyframe<?> keyframe : sheet.selection.getSelected())
            {
                if (keyframe.getTick() < minTick)
                {
                    minTick = keyframe.getTick();
                }
            }
        }

        float movement = tick - selected.getTick();
        if (minTick != Float.MAX_VALUE && minTick + movement < 0)
        {
            return selected.getTick() - minTick;
        }

        return tick;
    }
}
