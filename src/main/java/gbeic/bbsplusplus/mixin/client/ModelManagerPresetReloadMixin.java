package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.client.ui.presets.ModelPresetReload;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

@Mixin(value = ModelManager.class, remap = false)
public abstract class ModelManagerPresetReloadMixin
{
    @Inject(method = "accept(Ljava/nio/file/Path;Lmchorse/bbs_mod/utils/watchdog/WatchDogEvent;)V", at = @At("HEAD"))
    private void bbspp$invalidatePresets(Path path, WatchDogEvent event, CallbackInfo ci)
    {
        ModelPresetReload.onAssetChanged(path, event);
    }

    @Inject(method = "reload()V", at = @At("TAIL"))
    private void bbspp$clearPresets(CallbackInfo ci)
    {
        ModelPresetReload.clear();
    }
}
