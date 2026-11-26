package gbeic.bbsplusplus.premiere;

import gbeic.bbsplusplus.settings.ModSettings;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

/** Watches the recorder on BBS 2.7, which has no export completion callback. */
final class PremiereExportTracking
{
    private static final Logger LOGGER = LoggerFactory.getLogger(PremiereExportTracking.class);

    private volatile boolean wasRecording = false;
    private volatile boolean premiereExportPending = false;
    private volatile Film pendingFilm;
    private volatile File pendingPackageDir;
    private volatile String previousExportPath = "";
    private volatile boolean prevOpenFolder = false;
    private volatile boolean prevPlaySound = true;

    PremiereExportTracking()
    {
        ClientTickEvents.END_CLIENT_TICK.register(client -> this.onClientTick());
    }

    void start(Film film, File packageDir, String previousExportPath, boolean openFolderAfter, boolean playSoundAfter)
    {
        if (ModSettings.premiereExportEnabled == null || !ModSettings.premiereExportEnabled.get())
        {
            return;
        }

        this.premiereExportPending = true;
        this.pendingFilm = film;
        this.pendingPackageDir = packageDir;
        this.previousExportPath = previousExportPath == null ? "" : previousExportPath;
        this.prevOpenFolder = openFolderAfter;
        this.prevPlaySound = playSoundAfter;
        this.wasRecording = false;
    }

    void cancel()
    {
        this.premiereExportPending = false;
        this.pendingFilm = null;
        this.pendingPackageDir = null;
        this.wasRecording = false;
        this.previousExportPath = "";
        this.prevOpenFolder = false;
        this.prevPlaySound = true;
    }

    private void onClientTick()
    {
        if (!this.premiereExportPending)
        {
            return;
        }

        try
        {
            boolean isRecording = BBSModClient.getVideoRecorder().isRecording();

            if (this.wasRecording && !isRecording)
            {
                final Film film = this.pendingFilm;
                final File packageDir = this.pendingPackageDir;
                final String restorePath = this.previousExportPath;
                final boolean openFolder = this.prevOpenFolder;
                final boolean playSound = this.prevPlaySound;

                this.cancel();

                MinecraftClient.getInstance().execute(() ->
                {
                    try
                    {
                        PremiereExportActions.restoreExportPath(restorePath);
                        PremiereExportActions.restoreFeedbackSettings(openFolder, playSound);
                        PremiereExportHandler.getInstance().onExportComplete(film, packageDir, openFolder, playSound);
                    }
                    catch (Exception e)
                    {
                        LOGGER.error("[premiere] error in onExportComplete", e);
                        PremiereExportActions.restoreExportPath(restorePath);
                        PremiereExportActions.restoreFeedbackSettings(openFolder, playSound);
                        PremiereExportHandler.getInstance().notifyExportResult(false);
                    }
                });
            }

            this.wasRecording = isRecording;
        }
        catch (Exception e)
        {
            LOGGER.error("[premiere] error in onClientTick", e);
        }
    }
}
