package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.keyframes.UIUVScaleKeyframeFactory;
import gbeic.bbsplusplus.client.ui.keyframes.UIUVTransformKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIKeyframeFactory.class, remap = false)
public abstract class UIKeyframeFactoryMixin
{
    @Inject(method = "setup", at = @At("TAIL"))
    private static void bbspp$registerUvEditors(CallbackInfo ci)
    {
        UIKeyframeFactory.registerProperty("bbspp_uv_transform", UIUVTransformKeyframeFactory::new);
        UIKeyframeFactory.registerProperty("bbspp_uv_scale", UIUVScaleKeyframeFactory::new);
    }
}
