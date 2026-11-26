package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.keyframes.HotbarTransforms;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Transform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.Map;

@Mixin(value = Keyframe.class, remap = false)
public abstract class HotbarTransformKeyframeMixin implements HotbarTransforms.Holder
{
    @Unique private static final String bbspp$hotbarTransformsKey = "bbspp_hotbar_transforms";
    @Unique private Map<Integer, Transform> bbspp$slotTransforms;

    @Override
    public Map<Integer, Transform> bbspp$getSlotTransforms()
    {
        if (this.bbspp$slotTransforms == null)
        {
            this.bbspp$slotTransforms = new HashMap<>();
        }
        return this.bbspp$slotTransforms;
    }

    @Inject(method = "toData", at = @At("RETURN"))
    private void bbspp$writeSlotTransforms(CallbackInfoReturnable<BaseType> cir)
    {
        if (this.bbspp$slotTransforms == null || this.bbspp$slotTransforms.isEmpty()
            || !(cir.getReturnValue() instanceof MapType key))
        {
            return;
        }
        MapType slots = new MapType();
        this.bbspp$slotTransforms.forEach((slot, transform) ->
        {
            if (!transform.isDefault()) slots.put(Integer.toString(slot), transform.toData());
        });
        if (!slots.isEmpty()) key.put(bbspp$hotbarTransformsKey, slots);
    }

    @Inject(method = "fromData", at = @At("RETURN"))
    private void bbspp$readSlotTransforms(BaseType data, CallbackInfo ci)
    {
        this.bbspp$slotTransforms = null;
        if (!(data instanceof MapType key) || !key.has(bbspp$hotbarTransformsKey))
        {
            return;
        }
        MapType slots = key.getMap(bbspp$hotbarTransformsKey);
        for (int slot = 0; slot < ReplayKeyframes.HOTBAR_SIZE; slot++)
        {
            String id = Integer.toString(slot);
            if (slots.has(id))
            {
                Transform transform = new Transform();
                transform.fromData(slots.getMap(id));
                this.bbspp$getSlotTransforms().put(slot, transform);
            }
        }
    }

    @Inject(method = {"copy", "copyOverExtra"}, at = @At("RETURN"))
    private void bbspp$copySlotTransforms(Keyframe<?> source, CallbackInfo ci)
    {
        if (source == (Object) this) return;
        this.bbspp$slotTransforms = null;
        ((HotbarTransforms.Holder) source).bbspp$getSlotTransforms().forEach((slot, transform) ->
            this.bbspp$getSlotTransforms().put(slot, transform.copy()));
    }

    @Inject(method = "equals", at = @At("RETURN"), cancellable = true)
    private void bbspp$compareSlotTransforms(Object other, CallbackInfoReturnable<Boolean> cir)
    {
        if (cir.getReturnValue() && other instanceof Keyframe<?> key && key.getValue() instanceof mchorse.bbs_mod.film.replays.Hotbar)
        {
            for (int slot = 0; slot < ReplayKeyframes.HOTBAR_SIZE; slot++)
            {
                if (!HotbarTransforms.get((Keyframe<?>) (Object) this, slot).equals(HotbarTransforms.get(key, slot)))
                {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
    }
}
