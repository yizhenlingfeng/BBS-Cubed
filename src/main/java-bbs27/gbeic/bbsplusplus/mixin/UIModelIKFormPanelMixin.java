package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Kind;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIBoneListFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelIKFormPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

@Mixin(value = UIModelIKFormPanel.class, remap = false)
public abstract class UIModelIKFormPanelMixin extends UIBoneListFormPanel
{
    protected UIModelIKFormPanelMixin(UIForm editor)
    {
        super(editor);
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/ui/utils/bones/UIBonePicker;<init>(Ljava/util/function/Consumer;)V"), index = 0)
    private Consumer<String> bbspp$savePickedTarget(Consumer<String> pick)
    {
        return bone ->
        {
            pick.accept(bone);
            AutoSavePresetState.scheduleModel(this.editor == null ? this : this.editor, Kind.IK, this.presetGroup, this.form);
        };
    }

    @Inject(method = "applyPresetData", at = @At("TAIL"))
    private void bbspp$saveChanges(CallbackInfo ci)
    {
        AutoSavePresetState.scheduleModel(this.editor == null ? this : this.editor, Kind.IK, this.presetGroup, this.form);
    }
}
