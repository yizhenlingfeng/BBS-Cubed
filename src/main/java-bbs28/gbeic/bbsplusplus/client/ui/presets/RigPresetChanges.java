package gbeic.bbsplusplus.client.ui.presets;

import mchorse.bbs_mod.cubic.rig.RigStep;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.forms.editors.panels.UIRigFormPanel;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

public final class RigPresetChanges
{
    private record Watch(WeakReference<UIRigFormPanel> panel, String group) {}

    private static final Map<ModelForm, Watch> watches = new WeakHashMap<>();

    public static void watch(ModelForm form, UIRigFormPanel panel, String group)
    {
        if (watches.put(form, new Watch(new WeakReference<>(panel), group)) == null)
        {
            form.bones.postCallback((value, flags) -> schedule(form));

            for (RigStep step : RigStep.SYSTEMS)
            {
                for (String id : step.formValues)
                {
                    BaseValue entry = form.get(id);
                    if (entry != null) entry.postCallback((value, flags) -> schedule(form));
                }
            }
        }
    }

    public static void schedule(ModelForm form)
    {
        Watch watch = watches.get(form);
        UIRigFormPanel panel = watch == null ? null : watch.panel().get();

        if (panel != null && panel.getForm() == form)
        {
            AutoSavePresetState.scheduleModel(panel.getEditor() == null ? panel : panel.getEditor(),
                AutoSavePresetState.Kind.RIG, watch.group(), form);
        }
    }

    private RigPresetChanges() {}
}
