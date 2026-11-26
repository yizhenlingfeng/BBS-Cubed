package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.keyframes.UIEquipmentKeyframeTransform;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITrackValue;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIHotbarKeyframeFactory;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.film.replays.Hotbar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIHotbarKeyframeFactory.class, remap = false)
public abstract class UIHotbarKeyframeFactoryMixin
{
    @Unique private UIEquipmentKeyframeTransform bbspp$equipmentTransform;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbspp$addEquipmentTransform(UITrackValue<Hotbar> track, UIKeyframes editor, CallbackInfo ci)
    {
        UIHotbarKeyframeFactory factory = (UIHotbarKeyframeFactory) (Object) this;
        this.bbspp$equipmentTransform = new UIEquipmentKeyframeTransform(track, true);
        factory.scroll.add(
            UI.label(L10n.lang("bbspp.ui.keyframes.item_transform")).marginTop(UIConstants.SECTION_GAP),
            this.bbspp$equipmentTransform.marginTop(4)
        );
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void bbspp$refreshEquipmentTransform(CallbackInfo ci)
    {
        if (this.bbspp$equipmentTransform != null) this.bbspp$equipmentTransform.refresh();
    }
}
