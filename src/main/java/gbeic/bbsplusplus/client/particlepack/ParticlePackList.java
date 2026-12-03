package gbeic.bbsplusplus.client.particlepack;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.utils.DataPath;

public interface ParticlePackList
{
    void bbspp$attachParticlePack(ParticlePackMenus packs);

    boolean bbspp$clickParticlePack(DataPath row);

    boolean bbspp$isParticlePackSelected(DataPath row);

    void bbspp$addParticlePackIcons(ContextMenuManager menu, UIContext context, DataPath row);
}
