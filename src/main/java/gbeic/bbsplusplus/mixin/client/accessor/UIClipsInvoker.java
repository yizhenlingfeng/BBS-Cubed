package gbeic.bbsplusplus.mixin.client.accessor;

import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.utils.clips.Clip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 音频拖入通过原版插入方法更新选中状态和影片数据。 */
@Mixin(value = UIClips.class, remap = false)
public interface UIClipsInvoker
{
    @Invoker(value = "addClip", remap = false)
    void bbspp_cml$invokeAddClip(Clip clip, int tick, int layer, int duration);
}
