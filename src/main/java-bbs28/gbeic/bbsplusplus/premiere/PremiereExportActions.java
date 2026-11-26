package gbeic.bbsplusplus.premiere;

import gbeic.bbsplusplus.client.ui.BbsDialogs;
import gbeic.bbsplusplus.export.BbsVideoExport;
import gbeic.bbsplusplus.settings.ModSettings;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIWorldPreview;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.VideoExportSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

/**
 * Premiere 导出按钮的点击 / 右键逻辑。
 */
public final class PremiereExportActions
{
    private static final Logger LOGGER = LoggerFactory.getLogger(PremiereExportActions.class);

    private PremiereExportActions()
    {}

    public static void openSettings(UIFilmPanel filmPanel)
    {
        UIOverlay.addOverlay(filmPanel.getContext(), new UIPremiereExportSettingsOverlayPanel(filmPanel));
    }

    public static void onClick(UIFilmPanel filmPanel)
    {
        if (filmPanel.checkShowNoCamera())
        {
            return;
        }

        boolean audioOnly = ModSettings.premiereExportAudioOnly != null
            && ModSettings.premiereExportAudioOnly.get();

        if (!audioOnly && !FFMpegUtils.checkFFMPEG())
        {
            UIOverlay.addOverlay(filmPanel.getContext(),
                new UIMessageOverlayPanel(PremiereUIKeys.EXPORT, PremiereUIKeys.FFMPEG_MISSING));
            return;
        }

        if (ModSettings.premiereExportEnabled == null || !ModSettings.premiereExportEnabled.get())
        {
            UIOverlay.addOverlay(filmPanel.getContext(),
                new UIMessageOverlayPanel(PremiereUIKeys.EXPORT, PremiereUIKeys.DISABLED));
            return;
        }

        UIPremiereExportOverlayPanel dialog = new UIPremiereExportOverlayPanel();
        BbsDialogs.openOverlay(filmPanel.getContext(), dialog, 240, 130);

        dialog.onClose((event) ->
        {
            if (!dialog.isConfirmed())
            {
                LOGGER.info("[premiere] user cancelled export dialog");
                return;
            }

            String folderName = dialog.getFolderName();
            String exportPath = dialog.getExportPath();
            LOGGER.info("[premiere] dialog ok folderName={}, exportPath={}, audioOnly={}",
                folderName, exportPath, audioOnly);

            File baseFolder = resolveBaseFolder(exportPath);
            if (baseFolder == null)
            {
                LOGGER.error("[premiere] could not resolve export base folder");
                return;
            }

            String packageName = resolvePackageName(folderName);
            File packageDir = new File(baseFolder, packageName);
            packageDir.mkdirs();
            LOGGER.info("[premiere] package directory: {}", packageDir.getAbsolutePath());

            if (audioOnly)
            {
                PremiereExportHandler.getInstance().exportAudioOnly(
                    filmPanel.getData(), packageDir);
                return;
            }

            var film = filmPanel.getData();
            int duration = film.camera.calculateDuration();
            if (duration <= 0 || filmPanel.isRunning() || filmPanel.recorder.isExporting()
                || BBSRendering.isHoldingExportFrame())
            {
                return;
            }

            VideoExportSettings defaults = VideoExportSettings.global();
            VideoExportSettings settings = new VideoExportSettings(defaults.width(), defaults.height(),
                defaults.frameRate(), defaults.motionBlur(), defaults.heldFrames(), defaults.shutter(),
                defaults.arguments(), defaults.argumentsAudio(), defaults.argumentsMux(), defaults.exportAudio(),
                defaults.minecraftSounds(), packageDir.getAbsolutePath(), defaults.filenameFormat());

            UIWorldPreview.applyExportSize(settings);
            BBSRendering.scheduleAfterNextExportFrame(() ->
            {
                if (filmPanel.getData() != film || filmPanel.isRunning() || filmPanel.recorder.isExporting())
                {
                    return;
                }

                boolean openFolder = BBSSettings.videoOpenFolderAfterExport.get();
                boolean playSound = BBSSettings.videoPlaySoundAfterExport.get();
                try
                {
                    BBSSettings.videoOpenFolderAfterExport.set(false);
                    BBSSettings.videoPlaySoundAfterExport.set(false);
                    filmPanel.recorder.setFinishedListener(cancelled ->
                    {
                        restoreFeedbackSettings(openFolder, playSound);
                        if (!cancelled)
                        {
                            PremiereExportHandler.getInstance().onExportComplete(film, packageDir, openFolder, playSound);
                        }
                    });
                    filmPanel.recorder.startRecording(settings, duration, BBSRendering.getTexture().id,
                        BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
                }
                catch (Exception e)
                {
                    LOGGER.error("[premiere] failed to start video export", e);
                }
                finally
                {
                    if (!filmPanel.recorder.isExporting())
                    {
                        filmPanel.recorder.setFinishedListener(null);
                        restoreFeedbackSettings(openFolder, playSound);
                    }
                }
            });
        });
    }

    private static File resolveBaseFolder(String exportPath)
    {
        if (exportPath != null && !exportPath.trim().isEmpty())
        {
            File dir = new File(exportPath.trim());
            dir.mkdirs();
            if (dir.isDirectory())
            {
                return dir;
            }
            LOGGER.warn("[premiere] custom export path invalid, falling back: {}", exportPath);
        }

        try
        {
            return BbsVideoExport.folder();
        }
        catch (Exception e)
        {
            LOGGER.error("[premiere] getVideoFolder failed", e);
            return null;
        }
    }

    private static String resolvePackageName(String customFolderName)
    {
        if (customFolderName != null && !customFolderName.trim().isEmpty())
        {
            return customFolderName.trim();
        }
        return StringUtils.createTimestampFilename() + "_premiere";
    }

    private static void restoreFeedbackSettings(boolean openFolder, boolean playSound)
    {
        try
        {
            BBSSettings.videoOpenFolderAfterExport.set(openFolder);
            BBSSettings.videoPlaySoundAfterExport.set(playSound);
            LOGGER.info("[premiere] restored feedback settings openFolder={}, playSound={}",
                openFolder, playSound);
        }
        catch (Exception e)
        {
            LOGGER.warn("[premiere] failed to restore feedback settings", e);
        }
    }
}
