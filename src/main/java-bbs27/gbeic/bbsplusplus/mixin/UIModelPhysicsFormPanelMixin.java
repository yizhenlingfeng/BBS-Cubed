package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Kind;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIBoneListFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelPhysicsFormPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIModelPhysicsFormPanel.class, remap = false)
public abstract class UIModelPhysicsFormPanelMixin extends UIBoneListFormPanel
{
    protected UIModelPhysicsFormPanelMixin(UIForm editor)
    {
        super(editor);
    }

    @Inject(method = {"editWind", "applyPresetData"}, at = @At("TAIL"))
    private void bbspp$saveChanges(CallbackInfo ci)
    {
        AutoSavePresetState.scheduleModel(this.editor == null ? this : this.editor, Kind.PHYSICS, this.presetGroup, this.form);
    }
}
