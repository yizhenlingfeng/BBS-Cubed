package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.ModelPresetReload;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.presets.DataManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DataManager.class, remap = false)
public abstract class ModelPresetSaveMixin
{
    @Shadow
    public abstract MapType getData(String group);

    @Inject(method = "saveData", at = @At("HEAD"))
    private void bbspp$loadPresetsBeforeSaving(String group, String key, MapType data, CallbackInfo ci)
    {
        DataManager manager = (DataManager) (Object) this;
        if (!group.isEmpty() && ModelPresetReload.handles(manager))
        {
            AutoSavePresetState.beforeManualWrite(manager, group, key);
            /* A watchdog event can evict the group after the menu has loaded it. */
            this.getData(group);
        }
    }
}
