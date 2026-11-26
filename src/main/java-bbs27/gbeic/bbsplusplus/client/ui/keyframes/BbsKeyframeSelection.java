package gbeic.bbsplusplus.client.ui.keyframes;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

public final class BbsKeyframeSelection
{
    private BbsKeyframeSelection()
    {}

    public static UIKeyframeSheet sheetAt(UIKeyframes view, UIContext context)
    {
        return view.getGraph().getSheet(context.mouseY);
    }

    public static Keyframe<?> poseKeyframe(UIKeyframeEditor editor, UIPoseKeyframeFactory factory)
    {
        return factory.getKeyframe();
    }
}
