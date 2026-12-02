package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.resources.packs.DynamicSourcePack;
import mchorse.bbs_mod.resources.ISourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = DynamicSourcePack.class, remap = false)
public interface FilmPackDynamicAssetsAccessor
{
    @Accessor("secondary")
    ISourcePack bbspp$getSecondary();
}
