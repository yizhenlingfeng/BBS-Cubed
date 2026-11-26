package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.keyframes.UIEquipmentKeyframeTransform;
import gbeic.bbsplusplus.keyframes.EquipmentKeyframeTransforms;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITrackValue;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIItemStackKeyframeFactory;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIItemStackKeyframeFactory.class, remap = false)
public abstract class UIItemStackKeyframeFactoryMixin
{
    @Unique private UIEquipmentKeyframeTransform bbspp$equipmentTransform;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbspp$addEquipmentTransform(UITrackValue<ItemStack> track, UIKeyframes editor, CallbackInfo ci)
    {
        if (!EquipmentKeyframeTransforms.isEquipmentChannel(track.sheet.channel.getId()))
        {
            return;
        }
        UIItemStackKeyframeFactory factory = (UIItemStackKeyframeFactory) (Object) this;
        this.bbspp$equipmentTransform = new UIEquipmentKeyframeTransform(track, false);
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
