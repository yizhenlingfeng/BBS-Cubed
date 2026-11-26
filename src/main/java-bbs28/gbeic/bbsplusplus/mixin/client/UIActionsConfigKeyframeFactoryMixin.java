package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.api.ActionsTimelineEditorContext;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import gbeic.bbsplusplus.client.ui.keyframes.TrackMetadataSelection;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITrackValue;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIActionsConfigKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import org.spongepowered.asm.mixin.Unique;
import mchorse.bbs_mod.ui.utils.pose.UIActionsConfigEditor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIActionsConfigKeyframeFactory.class, remap = false)
public abstract class UIActionsConfigKeyframeFactoryMixin extends UIKeyframeFactory<ActionsConfig>
{
    @Shadow
    public UIActionsConfigEditor actionsEditor;

    @Unique private Keyframe<ActionsConfig> bbspp$selected;

    protected UIActionsConfigKeyframeFactoryMixin(UITrackValue<ActionsConfig> track, UIKeyframes editor)
    {
        super(track, editor);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbspp_cml$attachTimelineContext(UITrackValue<ActionsConfig> track, UIKeyframes editor, CallbackInfo ci)
    {
        this.bbspp_cml$updateTimelineContext(track);
    }

    @Inject(method = "update", at = @At("RETURN"))
    private void bbspp_cml$refreshSelectedKey(CallbackInfo ci)
    {
        this.bbspp_cml$updateTimelineContext(this.track);
    }

    @Unique
    private void bbspp_cml$updateTimelineContext(UITrackValue<ActionsConfig> track)
    {
        Keyframe<ActionsConfig> keyframe = TrackMetadataSelection.getKey(track);
        ActionsTimelineEditorContext context = (ActionsTimelineEditorContext) this.actionsEditor;

        if (keyframe != this.bbspp$selected)
        {
            this.bbspp$selected = keyframe;
            ModelForm form = (ModelForm) FormUtils.getForm(track.sheet.property);
            boolean overlay = track.sheet.property != null && track.sheet.property.getId().startsWith("actions_overlay");
            context.bbspp_cml$setTimelineContext(keyframe, track.editor, form, overlay);
        }
        else
        {
            context.bbspp_cml$refreshTimelineLoopControls();
        }
    }

    @Inject(method = "rebuild", at = @At("TAIL"))
    private void bbspp_cml$restoreTimelineLoopControls(CallbackInfo ci)
    {
        ActionsTimelineEditorContext context = (ActionsTimelineEditorContext) this.actionsEditor;

        this.actionsEditor.add(
            context.bbspp_cml$getLoopBeyondControl(),
            context.bbspp_cml$getLoopIntervalRow()
        );
        context.bbspp_cml$refreshTimelineLoopControls();
    }
}
