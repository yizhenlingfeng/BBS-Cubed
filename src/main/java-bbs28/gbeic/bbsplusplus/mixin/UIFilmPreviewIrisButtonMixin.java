package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.settings.ModSettings;
import gbeic.bbsplusplus.util.IrisHelper;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.film.UIFilmPreview;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UIFilmPreview.class)
public abstract class UIFilmPreviewIrisButtonMixin
{
    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void bbspp$attachShaderScreen(CallbackInfo ci)
    {
        if (FabricLoader.getInstance().isModLoaded("iris"))
        {
            UIFilmPreview preview = (UIFilmPreview) (Object) this;
            preview.shaders.context(menu ->
            {
                if (ModSettings.enableIrisButton != null && ModSettings.enableIrisButton.get())
                {
                    menu.action(Icons.GEAR, L10n.lang("bbs.config.bbspp.iris_button_tooltip"), IrisHelper::openShaderScreen);
                }
            });
        }
    }
}
