package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.WorldFilmController;
import mchorse.bbs_mod.utils.clips.Clip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = WorldFilmController.class, remap = false)
public abstract class WorldFilmControllerCurveMixin
{
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lmchorse/bbs_mod/camera/clips/CameraClipContext;apply(Lmchorse/bbs_mod/utils/clips/Clip;Lmchorse/bbs_mod/camera/data/Position;)Z"))
    private boolean bbspp$skipAlreadySampledCurves(CameraClipContext context, Clip clip, Position position)
    {
        return !(clip instanceof CurveClip) && context.apply(clip, position);
    }
}
