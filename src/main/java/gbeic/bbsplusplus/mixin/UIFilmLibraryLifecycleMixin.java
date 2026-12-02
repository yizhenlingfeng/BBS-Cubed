package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.film.IFilmLibraryLayoutToggle;
import gbeic.bbsplusplus.client.ui.film.IFilmLibraryPathList;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(UIFilmPanel.class)
public abstract class UIFilmLibraryLifecycleMixin extends UIDataDashboardPanel<Film>
{
    protected UIFilmLibraryLifecycleMixin(UIDashboard dashboard)
    {
        super(dashboard);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbspp$registerFilmLibraryCleanup(CallbackInfo ci)
    {
        this.onClose(this::bbspp$clearFilmLibrarySelection);
        this.onDisappear(this::bbspp$clearFilmLibrarySelection);
    }

    @Unique
    private void bbspp$clearFilmLibrarySelection()
    {
        if (this.landing instanceof IFilmLibraryLayoutToggle landingLibrary)
        {
            landingLibrary.bbspp$clearFilmLibrarySelection();
        }
        if (this.overlay != null && this.overlay.namesList instanceof IFilmLibraryPathList pathList)
        {
            pathList.bbspp$clearFilmPackSelection();
        }
    }
}
