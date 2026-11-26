package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.export.AudioSubtitleExporter;
import mchorse.bbs_mod.ui.film.PanelVideoExportSession;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PanelVideoExportSession.class, remap = false)
public abstract class UIFilmRecorderMixin
{
    @Shadow private UIFilmPanel editor;
    @Shadow private int start;
    @Shadow private int end;

    @Inject(method = "prepare", at = @At("RETURN"))
    private void bbspp$captureExportRange(CallbackInfoReturnable<Boolean> cir)
    {
        if (cir.getReturnValue())
        {
            AudioSubtitleExporter.currentCameraClips = this.editor.getData().camera;
            AudioSubtitleExporter.currentMinTick = this.start;
            AudioSubtitleExporter.currentMaxTick = this.end;
        }
    }

    @Inject(method = "teardown", at = @At("TAIL"))
    private void bbspp$resetSubtitles(boolean cancelled, CallbackInfo ci)
    {
        AudioSubtitleExporter.reset();
    }
}
