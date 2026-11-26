package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.actions.ActionPlayer;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.DataPath;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ActionPlayer.class)
public class ActionPlayerMixin
{
    @Inject(method = "syncData", at = @At("HEAD"))
    private void bbspp$createMissingReplayChannel(DataPath path, BaseType data, CallbackInfo ci)
    {
        ActionPlayer player = (ActionPlayer) (Object) this;
        if (player.film == null || path == null || path.size() < 4
            || !"replays".equals(path.strings.get(0)) || !"properties".equals(path.strings.get(2)))
        {
            return;
        }

        if (player.film.replays.get(path.strings.get(1)) instanceof Replay replay)
        {
            Form form = replay.form.get();
            if (form != null)
            {
                // The first synced keyframe can arrive before the server has created the channel.
                replay.properties.getOrCreate(form, path.strings.get(3));
            }
        }
    }
}
