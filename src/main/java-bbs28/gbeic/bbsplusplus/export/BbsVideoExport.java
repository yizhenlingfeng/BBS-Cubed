package gbeic.bbsplusplus.export;

import mchorse.bbs_mod.utils.VideoExportSettings;

import java.io.File;

public final class BbsVideoExport
{
    public static File folder()
    {
        return VideoExportSettings.global().getFolder();
    }

    private BbsVideoExport()
    {}
}
