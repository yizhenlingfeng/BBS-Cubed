package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.pose.ModelRigManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(value = ModelRigManager.class, remap = false)
public interface ModelRigManagerAccessor
{
    @Accessor("lists")
    Map<String, MapType> bbspp$getLists();
}
