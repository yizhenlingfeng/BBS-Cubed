package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.filmpack.FilmPackMenus;
import gbeic.bbsplusplus.client.ui.film.FilmLibrarySelection;
import gbeic.bbsplusplus.client.ui.film.FilmLibrarySupport;
import gbeic.bbsplusplus.client.ui.film.IFilmLibraryPathList;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.overlay.UICRUDOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.panels.overlay.UIDataOverlayPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(UIDataOverlayPanel.class)
public abstract class UIFilmPackDataOverlayMixin extends UICRUDOverlayPanel
{
    protected UIFilmPackDataOverlayMixin(IKey title, Consumer<String> callback)
    {
        super(title, callback);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbspp$attachFilmPackMenu(IKey title, UIDataDashboardPanel<?> panel, Consumer<String> callback, CallbackInfo ci)
    {
        if (panel.getType() != ContentType.FILMS || !(this.namesList instanceof IFilmLibraryPathList list))
        {
            return;
        }
        list.bbspp$enableFilmPackSelection();
        FilmLibrarySupport support = new FilmLibrarySupport(panel, this.namesList);
        this.namesList.context(menu ->
        {
            DataPath target = list.bbspp$getFilmPackMenuTarget();
            FilmLibrarySelection selection = list.bbspp$getFilmPackSelection();
            if (!selection.hasGroup(target))
            {
                return;
            }

            menu.action(Icons.FILM, L10n.lang("bbspp.ui.film.library.open_film"), () -> support.openFilm(target));
            if (this.showActionButtons())
            {
                menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () -> support.renameFilm(target));
                menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> support.removeFilm(target));
            }
            FilmPackMenus.addExport(menu, this.namesList, support, selection, target);
        });
        this.onClose(event -> list.bbspp$clearFilmPackSelection());
    }
}
