package gbeic.bbsplusplus.util;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.mixin.DataManagerAccessor;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.presets.DataManager;

import java.io.File;

public final class PresetDataOperations
{
    private PresetDataOperations()
    {}

    public static void removeData(DataManager manager, String group, String key)
    {
        if (group.isEmpty() || key == null || key.isEmpty())
        {
            return;
        }

        AutoSavePresetState.beforeManualWrite(manager, group, key);
        MapType poses = manager.getData(group);

        if (poses == null || !poses.has(key))
        {
            return;
        }

        poses.remove(key);
        writeGroup(manager, group, poses);
    }

    public static void renameData(DataManager manager, String group, String oldKey, String newKey)
    {
        if (group.isEmpty() || oldKey == null || oldKey.isEmpty() || newKey == null)
        {
            return;
        }

        newKey = newKey.trim();

        if (newKey.isEmpty() || oldKey.equals(newKey))
        {
            return;
        }

        AutoSavePresetState.beforeManualWrite(manager, group, oldKey, newKey);
        MapType poses = manager.getData(group);

        if (poses == null || !poses.has(oldKey))
        {
            return;
        }

        MapType pose = poses.getMap(oldKey);

        poses.remove(oldKey);
        poses.put(newKey, pose);
        writeGroup(manager, group, poses);
    }

    public static File getPresetFile(DataManager manager, String group)
    {
        return BBSMod.getProvider().getFile(((DataManagerAccessor) manager).bbspp$getFile(group));
    }

    private static void writeGroup(DataManager manager, String group, MapType poses)
    {
        File file = getPresetFile(manager, group);

        if (file != null)
        {
            file.getParentFile().mkdirs();
            DataToString.writeSilently(file, poses, true);
        }
    }
}
