package gbeic.bbsplusplus.client.filmpack;

import mchorse.bbs_mod.utils.repos.IRepository;

import java.util.Map;
import java.util.function.Consumer;

final class BbsFilmPackRepository
{
    private BbsFilmPackRepository()
    {}

    static void requestModified(IRepository<?> repository, Consumer<Map<String, Long>> callback)
    {
        /* BBS 2.7 has no modified query. The scan compares repository snapshots instead. */
        callback.accept(null);
    }
}
