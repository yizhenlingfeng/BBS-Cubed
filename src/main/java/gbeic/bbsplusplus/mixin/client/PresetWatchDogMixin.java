package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.client.modelpack.ModelPackInstall;
import gbeic.bbsplusplus.client.ui.presets.ModelPresetReload;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.utils.watchdog.IWatchDogListener;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;
import mchorse.bbs_mod.utils.watchdog.WatchDogProxy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.nio.file.Path;

@Mixin(value = WatchDogProxy.class, remap = false)
public abstract class PresetWatchDogMixin
{
    @Redirect(method = "tick", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/utils/watchdog/IWatchDogListener;accept(Ljava/nio/file/Path;Lmchorse/bbs_mod/utils/watchdog/WatchDogEvent;)V"))
    private void bbspp$routePresetEvent(IWatchDogListener listener, Path path, WatchDogEvent event)
    {
        if (listener instanceof ModelManager && ModelPackInstall.alreadyRefreshed(path, event))
        {
            return;
        }
        if (!ModelPresetReload.isPresetEvent(path))
        {
            listener.accept(path, event);
        }
        else if (listener instanceof ModelManager)
        {
            /* A preset write can create and delete several files without changing the model or its textures. */
            ModelPresetReload.onPresetEvent(path, event);
        }
    }
}
