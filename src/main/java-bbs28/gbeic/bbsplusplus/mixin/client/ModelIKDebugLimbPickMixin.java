package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.client.ui.picking.LimbPickMode;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ik.ModelIKDebug;
import mchorse.bbs_mod.forms.forms.ModelForm;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModelIKDebug.class, remap = false)
public abstract class ModelIKDebugLimbPickMixin
{
    @Inject(method = "capture", at = @At("HEAD"), cancellable = true)
    private static void bbspp$hideRigMarkup(MatrixStack stack, IModel model, ModelForm form, CallbackInfo ci)
    {
        if (LimbPickMode.held()) ci.cancel();
    }
}
