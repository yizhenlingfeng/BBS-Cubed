package gbeic.bbsplusplus.ui.forms;

import gbeic.bbsplusplus.api.AnimationStateLayoutHost;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.tracks.TrackId;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.states.keyframes.UIAnimationStateEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.function.Supplier;

public class AnimationStateEditorSupport
{
    private final UIAnimationStateEditor stateEditor;
    private final UIFormEditor editor;
    private final Supplier<UIKeyframeEditor> keyframeEditorSupplier;
    private final Supplier<AnimationState> stateSupplier;

    public AnimationStateEditorSupport(
        UIAnimationStateEditor stateEditor,
        UIFormEditor editor,
        Supplier<UIKeyframeEditor> keyframeEditorSupplier,
        Supplier<AnimationState> stateSupplier
    )
    {
        this.stateEditor = stateEditor;
        this.editor = editor;
        this.keyframeEditorSupplier = keyframeEditorSupplier;
        this.stateSupplier = stateSupplier;
    }

    /** 切换状态前给自定义布局留出准备时机。 */
    public void beforeSetState()
    {
        if (this.editor instanceof AnimationStateLayoutHost host)
        {
            host.bbspp_cml$prepareStateKeyframeEditor();
        }
    }

    public void finishStateKeyframeSetup(AnimationState nextState)
    {
        UIKeyframeEditor currentEditor = this.keyframeEditorSupplier.get();

        if (currentEditor != null && nextState != null)
        {
            this.addReplayPoseContextActions(currentEditor, nextState);
        }

        if (this.editor instanceof AnimationStateLayoutHost host)
        {
            host.bbspp_cml$attachStateKeyframeEditor(currentEditor);
        }
    }

    private void addReplayPoseContextActions(UIKeyframeEditor currentEditor, AnimationState animationState)
    {
        UIKeyframes view = currentEditor.view;
        view.context(menu ->
        {
            if (this.keyframeEditorSupplier.get() != currentEditor || this.stateSupplier.get() != animationState
                || !(this.editor.form instanceof ModelForm modelForm))
            {
                return;
            }

            ModelInstance model = ModelFormRenderer.getModel(modelForm);
            if (!ModelIKRuntime.getControllers(model).isEmpty() || !ModelIKRuntime.getPoleControllers(model).isEmpty())
            {
                menu.action(Icons.CLOSE, L10n.lang("bbspp.ui.animation_state.clear_ik"), () ->
                {
                    if (this.keyframeEditorSupplier.get() == currentEditor && this.stateSupplier.get() == animationState)
                    {
                        this.clearIKTracks(animationState, modelForm);
                        this.stateEditor.setState(animationState);
                    }
                });
            }
        });
    }

    private void clearIKTracks(AnimationState animationState, ModelForm modelForm)
    {
        ModelInstance model = ModelFormRenderer.getModel(modelForm);

        if (model == null)
        {
            return;
        }

        String formPath = FormUtils.getPath(modelForm);
        List<String> controllers = ModelIKRuntime.getControllers(model);
        List<String> poleControllers = ModelIKRuntime.getPoleControllers(model);

        BaseValue.edit(animationState.properties, (FormProperties properties) ->
        {
            for (String controller : controllers)
            {
                this.clearChannel(properties, TrackId.ikTarget(formPath, controller));
            }

            for (String controller : poleControllers)
            {
                this.clearChannel(properties, TrackId.poleTarget(formPath, controller));
            }
        });
    }

    private void clearChannel(FormProperties properties, TrackId track)
    {
        KeyframeChannel<?> channel = properties.get(track);

        if (channel != null)
        {
            channel.removeAll();
        }
    }
}
