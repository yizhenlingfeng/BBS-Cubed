package gbeic.bbsplusplus.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.ui.ValueMotionPath;
import mchorse.bbs_mod.ui.film.controller.MotionPath;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.utils.ScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MotionPath.class, remap = false)
public abstract class MotionPathMixin
{
    @Unique private static float[] bbspp$sampleWindow;

    @WrapMethod(method = "render")
    private static void bbspp$withSampleWindow(ScreenOverlay overlay, Camera camera, ValueMotionPath config,
                                                UIFilmController controller, Film film, Replay replay,
                                                int tick, Operation<Void> original)
    {
        float[] previous = bbspp$sampleWindow;
        bbspp$sampleWindow = config.aroundCurrent.get()
            ? new float[] {tick - config.before.get(), tick + config.after.get()} : null;
        try
        {
            original.call(overlay, camera, config, controller, film, replay, tick);
        }
        finally
        {
            bbspp$sampleWindow = previous;
        }
    }

    @Inject(method = "signature", at = @At("RETURN"), cancellable = true)
    private static void bbspp$includeWindow(Replay replay, CallbackInfoReturnable<String> cir)
    {
        float[] window = bbspp$sampleWindow;
        if (window != null) cir.setReturnValue(cir.getReturnValue() + "|" + window[0] + ":" + window[1]);
    }

    @Inject(method = "range(Lmchorse/bbs_mod/film/replays/Replay;)[F", at = @At("RETURN"), cancellable = true)
    private static void bbspp$limitSampleRange(Replay replay, CallbackInfoReturnable<float[]> cir)
    {
        float[] window = bbspp$sampleWindow;
        float[] range = cir.getReturnValue();
        if (window != null && range != null)
        {
            float first = Math.min(range[1], Math.max(range[0], window[0]));
            float last = Math.max(range[0], Math.min(range[1], window[1]));
            cir.setReturnValue(new float[] {first, last});
        }
    }
}
