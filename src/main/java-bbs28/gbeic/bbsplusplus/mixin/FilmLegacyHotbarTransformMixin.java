package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.keyframes.EquipmentKeyframeTransforms;
import gbeic.bbsplusplus.keyframes.HotbarTransforms;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmLegacy;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.TreeSet;

@Mixin(value = FilmLegacy.class, remap = false)
public abstract class FilmLegacyHotbarTransformMixin
{
    @Inject(method = "migrateHotbarSlots", at = @At("RETURN"))
    private static void bbspp$restoreSlotTransforms(Replay replay, BaseType data, CallbackInfo ci)
    {
        if (!(data instanceof MapType map) || replay.keyframes.hotbar.isEmpty()) return;
        MapType tracks = map.getMap("keyframes");
        if (tracks.has("hotbar")) return;

        for (int slot = 0; slot < ReplayKeyframes.HOTBAR_SIZE; slot++)
        {
            KeyframeChannel<ItemStack> legacy = bbspp$readLegacyTransformTrack(tracks, FilmLegacy.LEGACY_SLOT + slot);
            if (legacy == null) continue;

            for (var row : replay.keyframes.hotbar.getKeyframes())
            {
                Transform transform = EquipmentKeyframeTransforms.interpolate(legacy, row.getTick());
                if (!transform.isDefault()) HotbarTransforms.edit(row, slot).copy(transform);
            }
        }
    }

    @Inject(method = "migrateHotbar", at = @At("RETURN"))
    private static void bbspp$restoreMainHandTransforms(Film film, BaseType data, CallbackInfo ci)
    {
        if (!(data instanceof MapType map)) return;
        var replaysData = map.getList("replays");
        List<Replay> replays = film.replays.getList();

        for (int i = 0; i < replays.size() && i < replaysData.size(); i++)
        {
            if (!(replaysData.get(i) instanceof MapType replayData)) continue;
            MapType tracks = replayData.getMap("keyframes");
            if (tracks.has("hotbar") || tracks.keys().stream().anyMatch(id -> id.startsWith(FilmLegacy.LEGACY_SLOT))) continue;
            KeyframeChannel<ItemStack> legacy = bbspp$readLegacyTransformTrack(tracks, FilmLegacy.LEGACY_MAIN_HAND);
            if (legacy == null) continue;

            ReplayKeyframes keyframes = replays.get(i).keyframes;
            TreeSet<Float> ticks = new TreeSet<>();
            keyframes.hotbar.getKeyframes().forEach(key -> ticks.add(key.getTick()));
            keyframes.selectedSlot.getKeyframes().forEach(key -> ticks.add(key.getTick()));
            legacy.getKeyframes().forEach(key -> ticks.add(key.getTick()));

            for (float tick : ticks)
            {
                var row = keyframes.hotbar.get(keyframes.hotbar.insert(tick, keyframes.getHotbar(tick).copy()));
                Transform transform = EquipmentKeyframeTransforms.interpolate(legacy, tick);
                if (!transform.isDefault())
                {
                    for (int slot = 0; slot < ReplayKeyframes.HOTBAR_SIZE; slot++)
                    {
                        HotbarTransforms.edit(row, slot).copy(transform);
                    }
                }
            }
        }
    }

    @Unique
    private static KeyframeChannel<ItemStack> bbspp$readLegacyTransformTrack(MapType tracks, String id)
    {
        if (!tracks.has(id)) return null;
        KeyframeChannel<ItemStack> legacy = new KeyframeChannel<>(id, KeyframeFactories.ITEM_STACK);
        legacy.fromData(tracks.get(id));
        return legacy.getKeyframes().stream().anyMatch(key -> EquipmentKeyframeTransforms.get(key) != null) ? legacy : null;
    }
}
