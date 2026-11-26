package gbeic.bbsplusplus.keyframes;

import mchorse.bbs_mod.film.replays.Hotbar;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Map;

public final class HotbarTransforms
{
    private static final Transform DEFAULT = new Transform();

    private HotbarTransforms()
    {}

    public interface Holder
    {
        Map<Integer, Transform> bbspp$getSlotTransforms();
    }

    public static Transform get(Keyframe<?> keyframe, int slot)
    {
        if (keyframe instanceof Holder holder)
        {
            return holder.bbspp$getSlotTransforms().getOrDefault(slot, DEFAULT);
        }
        return DEFAULT;
    }

    public static Transform edit(Keyframe<?> keyframe, int slot)
    {
        return ((Holder) keyframe).bbspp$getSlotTransforms().computeIfAbsent(slot, ignored -> new Transform());
    }

    public static Transform interpolate(KeyframeChannel<Hotbar> channel, int slot, float tick)
    {
        KeyframeSegment<Hotbar> segment = channel.find(tick);
        if (segment == null)
        {
            return DEFAULT;
        }

        Transform before = get(segment.a, slot);
        if (segment.isSame())
        {
            return before;
        }

        Transform result = new Transform();
        result.lerp(get(segment.preA, slot), before, get(segment.b, slot), get(segment.postB, slot),
            segment.a.getInterpolation().getInterp(), segment.x);
        return result;
    }
}
