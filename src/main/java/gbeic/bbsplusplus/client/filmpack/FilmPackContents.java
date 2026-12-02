package gbeic.bbsplusplus.client.filmpack;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

record FilmPackContents(List<Clip> camera, List<Replay> replays, List<Marker> markers, List<String> replayFolders,
    List<Setting> settings)
{
    record Clip(String type, String title, int tick) {}

    record Replay(String name, int keyframes, List<Clip> actions) {}

    record Marker(int tick, String title) {}

    record Setting(String name, String value) {}

    private static final Set<String> SECTIONS = Set.of("camera", "replays", "markers", "replay_categories", "bbs_version");

    static FilmPackContents read(MapType data)
    {
        Set<String> replayFolders = new LinkedHashSet<>(mapList(data.get("replay_categories"), folder -> folder.getString("path")));
        List<Replay> replays = mapList(data.get("replays"), replay ->
        {
            replayFolders.add(replay.getString("category"));
            String name = replay.getString("label");
            if (name.isEmpty())
            {
                name = replay.getString("name_tag");
            }
            return new Replay(name, countKeys(replay), clips(replay.get("actions")));
        });
        replayFolders.remove("");

        List<Setting> settings = new ArrayList<>();
        for (String key : data.keys().stream().sorted().toList())
        {
            if (!SECTIONS.contains(key))
            {
                BaseType value = data.get(key);
                String display = value.isString() ? value.asString() : value.isNumeric() ? DataToString.toString(value, false) : "";
                settings.add(new Setting(key, display));
            }
        }
        List<Marker> markers = mapList(data.get("markers"), marker -> new Marker(marker.getInt("tick"), marker.getString("title")));
        return new FilmPackContents(clips(data.get("camera")), replays, markers, List.copyOf(replayFolders), List.copyOf(settings));
    }

    int keyframes()
    {
        return this.replays.stream().mapToInt(Replay::keyframes).sum();
    }

    private static List<Clip> clips(BaseType data)
    {
        return mapList(data, clip -> new Clip(clip.getString("type"), clip.getString("title"), clip.getInt("tick")));
    }

    private static <T> List<T> mapList(BaseType data, Function<MapType, T> convert)
    {
        if (data == null || !data.isList())
        {
            return List.of();
        }
        List<T> list = new ArrayList<>();
        for (BaseType element : data.asList())
        {
            if (element.isMap())
            {
                list.add(convert.apply(element.asMap()));
            }
        }
        return List.copyOf(list);
    }

    private static int countKeys(BaseType data)
    {
        int count = 0;
        if (data.isMap())
        {
            MapType map = data.asMap();
            if (BaseType.isNumeric(map.get("tick")) && map.has("value"))
            {
                count++;
            }
            for (var field : map)
            {
                count += countKeys(field.getValue());
            }
        }
        else if (data.isList())
        {
            for (BaseType element : data.asList())
            {
                count += countKeys(element);
            }
        }
        return count;
    }
}
