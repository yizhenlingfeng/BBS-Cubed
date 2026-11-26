package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.ui.film.UIReplayKeyframeEmbedHelper;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 关键帧 inspector 重建后重新 embed 到 editArea 小窗(新 Bug2)。
 */
@Mixin(value = UIKeyframeEditor.class, remap = false)
public abstract class UIKeyframeInspectorEmbedMixin
{
    @Inject(method = "refreshSelection()V", at = @At("TAIL"), remap = false)
    private void bbspp_cml$reembedAfterPickKeyframe(CallbackInfo ci)
    {
        UIReplayKeyframeEmbedHelper.reembedKeyframeInspector((UIKeyframeEditor) (Object) this);
    }
}
