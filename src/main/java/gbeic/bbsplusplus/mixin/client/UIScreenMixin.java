package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.client.modelpack.ModelPackMenus;
import gbeic.bbsplusplus.util.AudioDropImporter;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.FFMpegUtils;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

@Mixin(value = UIScreen.class, remap = false)
public abstract class UIScreenMixin
{
    @Shadow(remap = false)
    private UIBaseMenu menu;

    @Inject(method = "acceptFilePaths", at = @At("HEAD"), cancellable = true, remap = false)
    private void bbspp_cml$handleFileDrop(String[] paths, CallbackInfo ci)
    {
        if (this.menu == null)
        {
            return;
        }

        if (ModelPackMenus.importDroppedArchive(this.menu, paths))
        {
            ci.cancel();
            return;
        }

        if (!AudioDropImporter.isAllAudio(paths))
        {
            return;
        }

        /* 没有 ffmpeg 时放行原方法弹它的错误提示 */
        if (!FFMpegUtils.checkFFMPEG())
        {
            return;
        }

        List<File> files = new ArrayList<>();

        for (String path : paths)
        {
            File file = new File(path);

            if (file.exists())
            {
                files.add(file);
            }
        }

        if (files.isEmpty())
        {
            return;
        }

        /* Windows may not deliver mouse motion during a file drag. */
        MinecraftClient client = MinecraftClient.getInstance();
        double[] cursorX = new double[1];
        double[] cursorY = new double[1];

        GLFW.glfwGetCursorPos(client.getWindow().getHandle(), cursorX, cursorY);

        double scale = client.getWindow().getScaleFactor();
        int mouseX = (int) (cursorX[0] / scale);
        int mouseY = (int) (cursorY[0] / scale);

        /* 命中检测:释放点落在哪个剪辑时间线上;只认工厂里注册了音频剪辑
         * 的时间线(相机轨道),动作时间线不收音频,视为未命中走普通导入 */
        UIClips timeline = null;

        for (UIClips clips : this.menu.getRoot().getChildren(UIClips.class))
        {
            if (clips.area.isInside(mouseX, mouseY)
                && clips.getFactory().create(mchorse.bbs_mod.resources.Link.bbs("audio")) != null)
            {
                timeline = clips;

                break;
            }
        }

        /* 目标目录:时间线/无 provider 时用音频目录;仅导入(非时间线)时保持原版
         * 的 provider 目录 + 打开文件夹行为 */
        File directory = BBSMod.getAudioFolder();
        boolean openFolder = timeline == null;

        if (timeline == null)
        {
            for (mchorse.bbs_mod.importers.IImportPathProvider provider : this.menu.getRoot().getChildren(mchorse.bbs_mod.importers.IImportPathProvider.class))
            {
                File provided = provider.getImporterPath();

                if (provided != null)
                {
                    directory = provided;
                    openFolder = false;

                    break;
                }
            }
        }

        AudioDropImporter.importAudio(this.menu.context, files, directory, openFolder, timeline, mouseX, mouseY);
        ci.cancel();
    }
}