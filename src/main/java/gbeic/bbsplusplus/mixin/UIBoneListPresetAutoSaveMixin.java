package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Kind;
import gbeic.bbsplusplus.client.ui.presets.ScopedPresetMenu;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIBoneListFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelIKFormPanel;
import mchorse.bbs_mod.ui.forms.editors.panels.UIModelPhysicsFormPanel;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(value = UIBoneListFormPanel.class, remap = false)
public abstract class UIBoneListPresetAutoSaveMixin extends UIFormPanel<ModelForm>
{
    @Shadow protected String selectedBone;
    @Shadow protected String presetGroup;

    protected UIBoneListPresetAutoSaveMixin(UIForm editor)
    {
        super(editor);
    }

    @ModifyArg(method = "bonePresets", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/ui/utils/bones/UIBoneTreeList;context(Ljava/util/function/Supplier;)Lmchorse/bbs_mod/ui/framework/elements/UIElement;"))
    private Supplier<UIContextMenu> bbspp$scopePresetMenu(Supplier<UIContextMenu> factory)
    {
        return () ->
        {
            UIContextMenu menu = factory.get();
            ((ScopedPresetMenu) menu).bbspp$setAutoSaveScope(AutoSavePresetState.scope(this.editor == null ? this : this.editor, this.form, null, this.presetGroup));
            return menu;
        };
    }

    @Inject(method = "editBone", at = @At("TAIL"))
    private void bbspp$saveEditedBone(CallbackInfo ci)
    {
        if (!this.selectedBone.isEmpty())
        {
            this.bbspp$schedule();
        }
    }

    @ModifyArg(method = "resetBone", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/ui/utils/values/UIValues;resettable(Lmchorse/bbs_mod/ui/framework/elements/UIElement;Ljava/util/function/Supplier;Ljava/lang/Runnable;)Lmchorse/bbs_mod/ui/framework/elements/UIElement;"), index = 2)
    private Runnable bbspp$saveResetBone(Runnable refresh)
    {
        return () ->
        {
            refresh.run();
            this.bbspp$schedule();
        };
    }

    @Unique
    private void bbspp$schedule()
    {
        UIBoneListFormPanel panel = (UIBoneListFormPanel) (Object) this;
        if (panel instanceof UIModelIKFormPanel)
        {
            AutoSavePresetState.scheduleModel(this.editor == null ? this : this.editor, Kind.IK, this.presetGroup, this.form);
        }
        else if (panel instanceof UIModelPhysicsFormPanel)
        {
            AutoSavePresetState.scheduleModel(this.editor == null ? this : this.editor, Kind.PHYSICS, this.presetGroup, this.form);
        }
    }
}
