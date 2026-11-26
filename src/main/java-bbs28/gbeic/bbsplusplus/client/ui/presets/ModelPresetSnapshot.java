package gbeic.bbsplusplus.client.ui.presets;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Kind;
import mchorse.bbs_mod.cubic.rig.RigPresets;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.function.Supplier;

final class ModelPresetSnapshot
{
    static Supplier<MapType> capture(Kind kind, ModelForm form)
    {
        if (kind != Kind.RIG)
        {
            throw new IllegalArgumentException("Model snapshots come from the rig editor");
        }

        MapType data = RigPresets.write(form);
        return () -> data;
    }

    static Supplier<MapType> capture(Pose pose)
    {
        Pose detached = pose.copy();
        if (pose.isEmpty() || !detached.isEmpty())
        {
            return detached::toData;
        }

        /* BBS writes an empty pose map when every stored transform is neutral. */
        return () ->
        {
            MapType data = new MapType();
            data.put("pose", new MapType());
            return data;
        };
    }

    private ModelPresetSnapshot()
    {}
}
