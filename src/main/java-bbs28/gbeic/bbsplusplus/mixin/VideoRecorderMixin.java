package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.export.AudioSubtitleExporter;
import mchorse.bbs_mod.utils.VideoExportSettings;
import mchorse.bbs_mod.utils.VideoRecorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

@Mixin(value = VideoRecorder.class, remap = false)
public abstract class VideoRecorderMixin
{
    @Shadow private boolean recording;
    @Unique private File bbspp$subtitleFolder;
    @Unique private boolean bbspp$wasRecording;

    @Inject(method = "startRecording", at = @At("HEAD"))
    private void bbspp$captureOutput(VideoExportSettings settings, String movieName, File audioFile,
                                     int textureId, int width, int height, CallbackInfo ci)
    {
        this.bbspp$subtitleFolder = settings.getFolder();
        AudioSubtitleExporter.currentMovieName = movieName;
    }

    @Inject(method = "stopRecording(Z)V", at = @At("HEAD"))
    private void bbspp$captureRecordingState(boolean finishEffects, CallbackInfo ci)
    {
        this.bbspp$wasRecording = this.recording;
    }

    @Inject(method = "stopRecording(Z)V", at = @At("RETURN"))
    private void bbspp$exportSubtitles(boolean finishEffects, CallbackInfo ci)
    {
        if (this.bbspp$wasRecording)
        {
            AudioSubtitleExporter.export(this.bbspp$subtitleFolder);
        }
        this.bbspp$subtitleFolder = null;
    }
}
