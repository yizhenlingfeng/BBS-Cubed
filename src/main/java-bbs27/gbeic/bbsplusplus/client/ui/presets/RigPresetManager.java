package gbeic.bbsplusplus.client.ui.presets;

import mchorse.bbs_mod.utils.presets.DataManager;

final class RigPresetManager
{
    static DataManager manager()
    {
        return null;
    }

    static boolean canBind(DataManager manager, String group, String name)
    {
        return true;
    }

    static void invalidateList(DataManager manager, String group)
    {}

    private RigPresetManager()
    {}
}
