package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.presets.DataManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = DataManager.class, remap = false)
public interface DataManagerAccessor
{
    @Accessor("data")
    MapType bbspp$getData();

    @Invoker("getFile")
    Link bbspp$getFile(String group);
}
