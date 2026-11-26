package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.ScopedPresetMenu;
import gbeic.bbsplusplus.client.ui.presets.RigPresetChanges;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIBoneListFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIRigFormPanel;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(value = UIRigFormPanel.class, remap = false)
public abstract class UIBoneListPresetAutoSaveMixin extends UIBoneListFormPanel
{
    protected UIBoneListPresetAutoSaveMixin(UIForm editor)
    {
        super(editor);
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/ui/utils/bones/UIBoneTreeList;context(Ljava/util/function/Supplier;)Lmchorse/bbs_mod/ui/framework/elements/UIElement;"))
    private Supplier<UIContextMenu> bbspp$scopeRigPresetMenu(Supplier<UIContextMenu> factory)
    {
        return () ->
        {
            UIContextMenu menu = factory.get();
            ((ScopedPresetMenu) menu).bbspp$setAutoSaveScope(
                AutoSavePresetState.scope(this.editor == null ? this : this.editor, this.form, null, this.presetGroup));
            return menu;
        };
    }

    @Inject(method = {"edit", "applyPresetData"}, at = @At("TAIL"))
    private void bbspp$saveWholeRig(CallbackInfo ci)
    {
        if (this.form != null)
        {
            RigPresetChanges.schedule(this.form);
        }
    }

    @Inject(method = "startEdit(Lmchorse/bbs_mod/forms/forms/ModelForm;)V", at = @At("TAIL"))
    private void bbspp$watchRig(ModelForm form, CallbackInfo ci)
    {
        if (form != null)
        {
            RigPresetChanges.watch(form, (UIRigFormPanel) (Object) this, this.presetGroup);
        }
    }
}
