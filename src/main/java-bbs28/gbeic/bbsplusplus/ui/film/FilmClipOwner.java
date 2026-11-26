package gbeic.bbsplusplus.ui.film;

import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

final class FilmClipOwner
{
    private FilmClipOwner()
    {}

    static UIFilmPanel getFilmPanel(UIClipsPanel panel)
    {
        return panel.owner instanceof UIFilmPanel film ? film : null;
    }
}
