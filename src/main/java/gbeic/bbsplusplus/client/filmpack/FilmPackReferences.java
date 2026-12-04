package gbeic.bbsplusplus.client.filmpack;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.MultiLink;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class FilmPackReferences
{
    enum Kind { FILM, MODEL, PARTICLE, ASSET, STRUCTURE, REGISTRY, INVALID }

    record Reference(Kind kind, String location, String name, String world, Link link) {}

    private static final Set<String> ASSETS = Set.of("texture", "audio", "video", "font", "preview");
    private static final Set<String> REGISTRIES = Set.of("item_stack", "block_state", "biome", "entity_type", "particle", "sound_event");
    private static final Set<String> STACK_FIELDS = Set.of("stack", "projectile", "item_off_hand", "head", "chest", "legs", "feet", "hotbar", "items");

    private FilmPackReferences()
    {}

    static List<Reference> read(MapType data)
    {
        return read(data, "");
    }

    static List<Reference> read(MapType data, String location)
    {
        List<Reference> references = new ArrayList<>();
        visit(data, location, "", references);
        return references;
    }

    private static void visit(BaseType data, String location, String property, List<Reference> references)
    {
        if (data.isList())
        {
            int i = 0;
            for (BaseType element : data.asList())
            {
                visit(element, location + "[" + i++ + "]", property, references);
            }
            return;
        }
        if (!data.isMap())
        {
            return;
        }
        MapType map = data.asMap();
        String type = map.getString("type");
        if (isFilmClip(map, type))
        {
            String film = map.getString("film");
            if (!film.isEmpty())
            {
                references.add(new Reference(Kind.FILM, child(location, "film"), film, map.getString("world"), null));
            }
            if (map.has("part"))
            {
                asset(map.get("part"), child(location, "part"), references);
            }
        }
        if (map.getString("id").equals("bbs:particle"))
        {
            String effect = map.getString("effect");
            if (!effect.isEmpty())
            {
                references.add(new Reference(Kind.PARTICLE, child(location, "effect"), effect, "", null));
            }
        }
        for (String key : map.keys().stream().sorted().toList())
        {
            BaseType value = map.get(key);
            String path = child(location, key);
            String field = key.equals("value") && map.has("tick") ? property : field(key);
            if (key.equals("channel") && BaseType.isString(map.get("prop")))
            {
                visit(value, path, field(map.getString("prop")), references);
            }
            else if (key.equals("keyframes"))
            {
                visit(value, path, REGISTRIES.contains(type) || STACK_FIELDS.contains(type) ? type : property, references);
            }
            else if (value.isMap() && value.asMap().has("keyframes"))
            {
                visit(value, path, field, references);
            }
            else if (field.equals("material_textures") && value.isMap())
            {
                for (Map.Entry<String, BaseType> entry : value.asMap())
                {
                    asset(entry.getValue(), child(path, entry.getKey()), references);
                }
            }
            else if ((field.equals("model") || field.equals("structure")) && BaseType.isString(value))
            {
                String name = value.asString();
                if (!name.isEmpty())
                {
                    Kind kind = field.equals("model") ? Kind.MODEL : Kind.STRUCTURE;
                    references.add(new Reference(kind, path, name, "", null));
                }
            }
            else if (ASSETS.contains(field) && !value.isMap())
            {
                asset(value, path, references);
            }
            else if (REGISTRIES.contains(field) || STACK_FIELDS.contains(field) || field.equals("state") && value.isMap() && value.asMap().has("Name"))
            {
                registry(value, path, REGISTRIES.contains(field), references);
            }
            else
            {
                visit(value, path, field.isEmpty() ? property : field, references);
            }
        }
    }

    private static boolean isFilmClip(MapType map, String type)
    {
        return type.equals("bbs:film") || type.equals("film") && map.has("world");
    }

    static boolean rebindWorld(BaseType data, String location, String sourceScope, Set<String> films, Map<String, String> links)
    {
        boolean changed = false;
        if (data.isMap())
        {
            MapType map = data.asMap();
            if (isFilmClip(map, map.getString("type")))
            {
                String world = map.getString("world");
                String film = map.getString("film");
                if (!world.isEmpty() && films.contains(film)
                    && (sourceScope.equals(world) || film.equals(links.get(child(location, "film")))))
                {
                    // An empty scope resolves against the destination world, including renamed copies.
                    map.putString("world", "");
                    changed = true;
                }
            }
            for (var field : map)
            {
                changed |= rebindWorld(field.getValue(), child(location, field.getKey()), sourceScope, films, links);
            }
        }
        else if (data.isList())
        {
            int index = 0;
            for (BaseType value : data.asList())
            {
                changed |= rebindWorld(value, location + "[" + index++ + "]", sourceScope, films, links);
            }
        }
        return changed;
    }

    private static void registry(BaseType data, String location, boolean acceptsString, List<Reference> references)
    {
        if (data.isList())
        {
            int index = 0;
            for (BaseType element : data.asList())
            {
                registry(element, location + "[" + index++ + "]", acceptsString, references);
            }
            return;
        }
        String id = data.isMap() ? data.asMap().getString("Name", data.asMap().getString("id"))
            : acceptsString && BaseType.isString(data) ? data.asString() : "";
        if (!id.isEmpty() && (id.contains(":") || !id.chars().anyMatch(Character::isWhitespace)))
        {
            references.add(new Reference(Kind.REGISTRY, location, id, "", null));
        }
        else if (data.isMap())
        {
            visit(data, location, "", references);
        }
    }

    private static String field(String key)
    {
        int separator = Math.max(key.lastIndexOf('/'), key.lastIndexOf('.'));
        return key.substring(separator + 1).toLowerCase(Locale.ROOT);
    }

    private static String child(String location, String key)
    {
        return location.isEmpty() ? key : location + "." + key;
    }

    private static void asset(BaseType data, String location, List<Reference> references)
    {
        if (BaseType.isString(data) && data.asString().isEmpty() || data.isList() && data.asList().size() == 0)
        {
            return;
        }
        link(LinkUtils.create(data), location, references);
    }

    private static void link(Link link, String location, List<Reference> references)
    {
        if (link instanceof MultiLink multi && !multi.children.isEmpty())
        {
            int index = 0;
            for (FilteredLink child : multi.children)
            {
                link(child.path, location + "[" + index++ + "]", references);
            }
        }
        else if (link == null || link instanceof MultiLink || link.source.isEmpty() || link.path.isEmpty())
        {
            references.add(new Reference(Kind.INVALID, location, link == null ? location : link.toString(), "", null));
        }
        else
        {
            references.add(new Reference(Kind.ASSET, location, link.toString(), "", link));
        }
    }
}
