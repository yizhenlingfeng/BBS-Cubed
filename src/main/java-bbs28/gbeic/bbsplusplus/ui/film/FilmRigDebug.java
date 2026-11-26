package gbeic.bbsplusplus.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;

final class FilmRigDebug
{
    static ValueBoolean setting()
    {
        return BBSSettings.debugOverlay;
    }

    private FilmRigDebug()
    {}
}
