package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.ScopedPoseEditor;
import gbeic.bbsplusplus.client.ui.presets.ScopedPresetMenu;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.utils.pose.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(value = UIPoseEditor.class, remap = false)
public abstract class UIPoseEditorAutoSaveMixin extends UIElement implements ScopedPoseEditor
{
    @Shadow private String group;
    @Shadow private Pose pose;
    @Unique private UIForm<?> bbspp$formEditor;

    @Override
    public void bbspp$setPresetFormEditor(UIForm<?> editor)
    {
        this.bbspp$formEditor = editor;
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/ui/utils/pose/UIPoseBoneStringList;context(Ljava/util/function/Supplier;)Lmchorse/bbs_mod/ui/framework/elements/UIElement;"))
    private Supplier<UIContextMenu> bbspp$scopePresetMenu(Supplier<UIContextMenu> factory)
    {
        return () ->
        {
            UIContextMenu menu = factory.get();
            UIForm<?> editor = this.bbspp$formEditor();
            ((ScopedPresetMenu) menu).bbspp$setAutoSaveScope(
                AutoSavePresetState.scope(editor == null ? this : editor, editor == null ? null : editor.form,
                    this.pose, this.group));
            return menu;
        };
    }

    @Unique
    private UIForm<?> bbspp$formEditor()
    {
        return this.bbspp$formEditor == null ? this.getAncestor(UIForm.class) : this.bbspp$formEditor;
    }

    @Inject(method = {"applyToBone", "setFix", "setColor", "setLighting", "flipPose", "pastePose"}, at = @At("TAIL"))
    private void bbspp$saveEditedPose(CallbackInfo ci)
    {
        UIForm<?> editor = this.bbspp$formEditor();
        AutoSavePresetState.schedulePose(editor == null ? this : editor, this.group,
            editor == null ? null : editor.form, this.pose);
    }
}
