package gbeic.bbsplusplus.client.ui.presets;

import gbeic.bbsplusplus.mixin.ModelRigManagerAccessor;
import mchorse.bbs_mod.utils.pose.ModelConstraintsManager;
import mchorse.bbs_mod.utils.pose.ModelIKManager;
import mchorse.bbs_mod.utils.pose.ModelPhysicsManager;
import mchorse.bbs_mod.utils.pose.ModelRigManager;
import mchorse.bbs_mod.utils.presets.DataManager;

final class RigPresetManager
{
    static DataManager manager()
    {
        return ModelRigManager.INSTANCE;
    }

    static boolean canBind(DataManager manager, String group, String name)
    {
        return manager != ModelRigManager.INSTANCE || !manager.getData(group).getMap(name).has("legacy");
    }

    static void invalidateList(DataManager manager, String group)
    {
        if (manager == ModelRigManager.INSTANCE || manager == ModelIKManager.INSTANCE
            || manager == ModelPhysicsManager.INSTANCE || manager == ModelConstraintsManager.INSTANCE)
        {
            ((ModelRigManagerAccessor) ModelRigManager.INSTANCE).bbspp$getLists().remove(group);
        }
    }

    private RigPresetManager()
    {}
}
