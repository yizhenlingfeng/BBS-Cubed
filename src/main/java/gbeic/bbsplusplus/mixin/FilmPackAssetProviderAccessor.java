package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.ISourcePack;

import java.util.List;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AssetProvider.class, remap = false)
public interface FilmPackAssetProviderAccessor
{
    @Accessor("sourcePacks")
    Map<String, List<ISourcePack>> bbspp$getSourcePacks();
}
