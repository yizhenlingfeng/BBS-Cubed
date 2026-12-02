package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.modelpack.ModelPackInstall;
import mchorse.bbs_mod.forms.sections.ModelFormSection;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

@Mixin(value = ModelFormSection.class, remap = false)
public abstract class ModelPackModelSectionMixin
{
    @Inject(method = "accept", at = @At("HEAD"), cancellable = true, require = 1)
    private void bbspp$skipPublishedModelEvent(Path path, WatchDogEvent event, CallbackInfo ci)
    {
        if (ModelPackInstall.alreadyRefreshed(path, event))
        {
            ci.cancel();
        }
    }
}
