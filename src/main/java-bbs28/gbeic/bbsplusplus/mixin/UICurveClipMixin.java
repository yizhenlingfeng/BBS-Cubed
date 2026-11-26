package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.compat.iris.ShaderCurveState;
import gbeic.bbsplusplus.client.ui.BbsDialogs;
import gbeic.bbsplusplus.client.ui.curves.UIShaderCurvePickerOverlayPanel;
import gbeic.bbsplusplus.settings.ModSettings;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.clips.UICurveClip;
import mchorse.bbs_mod.ui.film.utils.shader.CurveLabels;
import mchorse.bbs_mod.ui.film.utils.shader.UICurvePicker;
import mchorse.bbs_mod.ui.film.utils.shader.WorldCurve;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

@Mixin(value = UICurveClip.class, remap = false)
public abstract class UICurveClipMixin
{
    @Redirect(method = "openPicker", at = @At(value = "INVOKE", target = "Lmchorse/bbs_mod/ui/film/utils/shader/UICurvePicker;open(Lmchorse/bbs_mod/ui/framework/UIContext;Ljava/util/Collection;Ljava/util/function/Consumer;Ljava/util/function/Consumer;)V"))
    private void bbspp$openCurvePicker(UIContext context, Collection<String> existing, Consumer<String> add, Consumer<String> remove)
    {
        if (ModSettings.shaderCurvePicker == null || !ModSettings.shaderCurvePicker.get())
        {
            UICurvePicker.open(context, existing, add, remove);

            return;
        }

        Map<String, IKey> worldCurves = new LinkedHashMap<>();

        for (WorldCurve curve : WorldCurve.ALL)
        {
            worldCurves.put(curve.id, curve.label);
        }

        BbsDialogs.openOverlay(context, new UIShaderCurvePickerOverlayPanel(existing,
            (id, selected) -> (selected ? add : remove).accept(id), worldCurves, ShaderCurves.getCurvable()), 0.75F, 0.6F);
    }

    @Redirect(method = "lambda$addKeyframeSheet$7", at = @At(value = "INVOKE", target = "Lmchorse/bbs_mod/ui/film/utils/shader/CurveLabels;of(Ljava/lang/String;)Ljava/lang/String;"))
    private static String bbspp$labelIrisCurves(String id)
    {
        if (ShaderCurveState.SUN_PATH_ROTATION.equals(id) || ShaderCurveState.CENTER_DEPTH.equals(id))
        {
            return L10n.lang("bbs.ui.camera.panels.curves." + id).get();
        }

        return CurveLabels.of(id);
    }
}
