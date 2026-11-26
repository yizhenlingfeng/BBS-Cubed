package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.WorldFilmShaderCurveState;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.WorldFilmController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = BBSRendering.class, remap = false)
public abstract class BBSRenderingWorldFilmShaderMixin
{
    @Redirect(method = "getCurveValue", at = @At(value = "INVOKE", target = "Lmchorse/bbs_mod/film/WorldFilmController;getContext()Lmchorse/bbs_mod/camera/clips/CameraClipContext;"))
    private static CameraClipContext bbspp$readWorldFilmCurves(WorldFilmController controller)
    {
        return WorldFilmShaderCurveState.contextFor(controller);
    }
}
