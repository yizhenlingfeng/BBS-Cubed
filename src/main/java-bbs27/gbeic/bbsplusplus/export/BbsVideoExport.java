package gbeic.bbsplusplus.export;

import mchorse.bbs_mod.client.BBSRendering;

import java.io.File;

public final class BbsVideoExport
{
    public static File folder()
    {
        return BBSRendering.getVideoFolder();
    }

    private BbsVideoExport()
    {}
}
