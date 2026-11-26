package gbeic.bbsplusplus.mixin.client;

import mchorse.bbs_mod.utils.VideoExportSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;

@Mixin(value = VideoExportSettings.class, remap = false)
public abstract class BBSRenderingGetVideoFolderMixin
{
    @Inject(method = "resolveFolder", at = @At("HEAD"), cancellable = true)
    private static void bbspp$createExportFolder(String path, CallbackInfoReturnable<File> cir)
    {
        if (path != null && !path.isBlank())
        {
            File directory = new File(path.trim());
            directory.mkdirs();
            if (directory.isDirectory())
            {
                cir.setReturnValue(directory);
            }
        }
    }
}
