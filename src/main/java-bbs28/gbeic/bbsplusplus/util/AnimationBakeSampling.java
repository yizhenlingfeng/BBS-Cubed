package gbeic.bbsplusplus.util;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.forms.entities.IEntity;

public final class AnimationBakeSampling
{
    private AnimationBakeSampling()
    {}

    public static void apply(IModel model, IEntity entity, Animation animation, float tick, boolean looping)
    {
        model.apply(entity, animation, tick, 1F, 0F, false, looping);
    }
}
