package gbeic.bbsplusplus.client.keyframes;

import gbeic.bbsplusplus.client.ui.keyframes.TrackMetadataSelection;
import gbeic.bbsplusplus.keyframes.EquipmentKeyframeTransforms;
import gbeic.bbsplusplus.keyframes.HotbarTransforms;
import mchorse.bbs_mod.film.replays.Hotbar;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITrackValue;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframePropTransform;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

public class UIEquipmentKeyframeTransform extends UIKeyframePropTransform
{
    private final UITrackValue<?> track;
    private final boolean hotbar;

    public UIEquipmentKeyframeTransform(UITrackValue<?> track, boolean hotbar)
    {
        this.track = track;
        this.hotbar = hotbar;
        this.enableHotkeys();
        this.refresh();
    }

    public void refresh()
    {
        if (!this.isUserEditing()) this.syncTargetTransform();
    }

    @Override
    protected UIKeyframes getKeyframes()
    {
        return this.track.editor;
    }

    @Override
    protected Transform getTargetTransform()
    {
        UIKeyframeSheet sheet = this.track.sheet;
        float tick = this.track.getValueTick();
        if (this.track.editor.getAutoKeyframeTick() != null)
        {
            return this.sample(sheet, tick).copy();
        }

        Keyframe<?> key = TrackMetadataSelection.getKey(this.track);
        Transform transform = this.hotbar ? HotbarTransforms.get(key, slot(sheet, tick)) : EquipmentKeyframeTransforms.get(key);
        return transform == null ? new Transform() : transform.copy();
    }

    @Override
    protected void applyToSelection(Consumer<Transform> edit)
    {
        UIKeyframes editor = this.track.editor;
        Float automatic = editor.getAutoKeyframeTick();
        Set<UIKeyframeSheet> sheets = new LinkedHashSet<>(editor.getOperationSheets());
        sheets.add(this.track.sheet);

        for (UIKeyframeSheet sheet : sheets)
        {
            if (!sheet.selection.hasAny() || sheet.channel.getFactory() != this.track.getFactory()
                || (!this.hotbar && !EquipmentKeyframeTransforms.isEquipmentChannel(sheet.channel.getId())))
            {
                continue;
            }
            editor.applyValueChange(sheet, () ->
            {
                if (automatic != null)
                {
                    float tick = editor.getTick();
                    Transform sample = this.sample(sheet, tick).copy();
                    Keyframe<?> key = sheet.ensureKeyframe(tick);
                    Transform target = this.editTarget(sheet, key, tick);
                    target.copy(sample);
                    edit.accept(target);
                }
                else
                {
                    for (Keyframe<?> key : sheet.selection.getSelected())
                    {
                        edit.accept(this.editTarget(sheet, key, key.getTick()));
                    }
                }
            });
        }
        editor.triggerChange();
    }

    private Transform editTarget(UIKeyframeSheet sheet, Keyframe<?> key, float tick)
    {
        return this.hotbar ? HotbarTransforms.edit(key, slot(sheet, tick)) : EquipmentKeyframeTransforms.getOrCreate(key);
    }

    @SuppressWarnings("unchecked")
    private Transform sample(UIKeyframeSheet sheet, float tick)
    {
        return this.hotbar ? HotbarTransforms.interpolate((KeyframeChannel<Hotbar>) sheet.channel, slot(sheet, tick), tick)
            : EquipmentKeyframeTransforms.interpolate(sheet.channel, tick);
    }

    private static int slot(UIKeyframeSheet sheet, float tick)
    {
        return sheet.channel.getParent() instanceof ReplayKeyframes replay ? replay.getSelectedSlot(tick) : 0;
    }
}
