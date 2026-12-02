package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.resources.packs.InternalAssetsSourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = InternalAssetsSourcePack.class, remap = false)
public interface FilmPackInternalAssetsAccessor
{
    @Accessor("internalPrefix")
    String bbspp$getInternalPrefix();

    @Accessor("clazz")
    Class<?> bbspp$getResourceClass();
}
