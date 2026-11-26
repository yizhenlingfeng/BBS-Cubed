package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Kind;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIBoneListFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelConstraintsFormPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIModelConstraintsFormPanel.class, remap = false)
public abstract class UIModelConstraintsFormPanelMixin extends UIBoneListFormPanel
{
    protected UIModelConstraintsFormPanelMixin(UIForm editor)
    {
        super(editor);
    }

    @Inject(method = {"editConstraint", "applySelectedToChildren", "applyPresetData"}, at = @At("TAIL"))
    private void bbspp$saveChanges(CallbackInfo ci)
    {
        AutoSavePresetState.scheduleModel(this.editor == null ? this : this.editor, Kind.CONSTRAINTS, this.presetGroup, this.form);
    }
}
