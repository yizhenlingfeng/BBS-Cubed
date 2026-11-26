package gbeic.bbsplusplus.client.ui.keyframes;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITrackValue;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

public final class TrackMetadataSelection
{
    private TrackMetadataSelection()
    {}

    @SuppressWarnings("unchecked")
    public static <T> Keyframe<T> getKey(UITrackValue<T> track)
    {
        Keyframe<?> selected = track.editor.getSelectedKeyframe();
        if (selected != null && selected.getParent() == track.sheet.channel)
        {
            return (Keyframe<T>) selected;
        }

        Keyframe<?> first = track.sheet.selection.getFirst();
        if (first != null)
        {
            return (Keyframe<T>) first;
        }

        Keyframe<?> picked = track.editor.getPickedKeyframe();
        return picked != null && picked.getParent() == track.sheet.channel ? (Keyframe<T>) picked : null;
    }
}
