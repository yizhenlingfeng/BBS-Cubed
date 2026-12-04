package gbeic.bbsplusplus.client.filmpack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import gbeic.bbsplusplus.client.modelpack.ModelPackManifest;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import mchorse.bbs_mod.resources.Link;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

record FilmPackImportManifest(String minecraftVersion, String bbsVersion, FilmPackWorld.Binding binding,
    String worldPrefix, String sourceScope, int dataVersion, int worldFiles, long worldBytes, Map<String, Content> files,
    List<String> selected, List<String> models, List<Notice> notices, Map<String, Map<String, String>> filmLinks)
{
    record Content(String target, long bytes) {}
    record Notice(String key, String detail) {}

    static FilmPackImportManifest read(JsonObject root) throws IOException
    {
        String version = number(root, "version");
        boolean supportsStructures = version.equals(Integer.toString(FilmPackManifest.STRUCTURE_VERSION));
        if (!supportsStructures && !version.equals(Integer.toString(FilmPackManifest.VERSION)))
        {
            throw new FilmPackScan.Problem("import_version", version);
        }
        JsonArray entries = array(root.get("entries"), "entries");
        JsonObject world = null;
        for (JsonElement element : entries)
        {
            JsonObject entry = object(element, "entries");
            if (string(entry, "type").equals("world"))
            {
                require(world == null, "world");
                world = entry;
            }
        }
        FilmPackWorld.Binding binding = null;
        String prefix = FilmPackWorld.WORLD_PATH;
        String sourceScope = "";
        int dataVersion = 0;
        int fileCount = 0;
        long bytes = 0;
        if (world != null)
        {
            JsonObject info = object(root.get("worldBinding"), "worldBinding");
            String id = string(info, "id");
            UUID uuid;
            try
            {
                uuid = UUID.fromString(id);
            }
            catch (IllegalArgumentException exception)
            {
                throw invalid("worldBinding.id");
            }
            String name = text(info, "name");
            binding = new FilmPackWorld.Binding(uuid, name);
            sourceScope = info.has("sourceScope") ? text(info, "sourceScope") : "";
            prefix += uuid + "/";
            require(uuid.toString().equals(id) && id.equals(string(world, "worldId")) && name.equals(text(world, "name"))
                && prefix.equals(string(world, "path")), "worldBinding");
            dataVersion = (int) integer(world, "dataVersion", Integer.MAX_VALUE);
            require(dataVersion > 0, "dataVersion");
            fileCount = (int) integer(world, "files", FilmPackArchive.MAX_ENTRIES);
            bytes = integer(world, "size", FilmPackArchive.MAX_TOTAL_BYTES);
        }
        else
        {
            require(!root.has("worldBinding"), "worldBinding");
        }
        String id = binding == null ? null : binding.id().toString();
        String filmPrefix = FilmPackManifest.FILMS_PATH + (id == null ? "unbound" : id) + "/";

        Map<String, Content> files = new LinkedHashMap<>();
        Set<String> filmPaths = new HashSet<>();
        Set<String> models = new LinkedHashSet<>();
        Set<Notice> notices = new LinkedHashSet<>();
        for (JsonElement element : entries)
        {
            JsonObject entry = element.getAsJsonObject();
            switch (string(entry, "type"))
            {
                case "world" -> {}
                case "film" ->
                {
                    String film = ModelPackPaths.relative(string(entry, "name") + ".dat");
                    String path = filmPrefix + film;
                    boolean sourceMatches = id == null ? !entry.has("worldId") : id.equals(string(entry, "worldId"));
                    require(sourceMatches && path.equals(string(entry, "path")) && filmPaths.add(path), path);
                    add(files, path, FilmPackWorld.FILMS_PATH + film, entry);
                }
                case "asset" ->
                {
                    String source = ModelPackPaths.relative(string(entry, "sourceId"));
                    require(!source.contains("/"), source);
                    String relative = ModelPackPaths.relative(string(entry, "name"));
                    Link link = new Link(source, relative);
                    String path = FilmPackScan.assetPath(link);
                    require(source.equals(link.source) && relative.equals(link.path) && path.equals(string(entry, "path")), path);
                    String target = null;
                    if (Link.isAssets(link))
                    {
                        target = FilmPackWorld.ASSETS_PATH + relative;
                        require(!FilmPackWorld.excluded(target), target);
                    }
                    else
                    {
                        notices.add(new Notice("import_source", link.toString()));
                    }
                    add(files, path, target, entry);
                }
                case FilmPackManifest.STRUCTURE_TYPE ->
                {
                    require(supportsStructures, "entries.type");
                    String target = FilmPackStructures.generatedPath(string(entry, "name"));
                    String path = (binding == null ? FilmPackManifest.STRUCTURES_PATH : prefix) + target;
                    require(path.equals(string(entry, "path")), path);
                    add(files, path, target, entry);
                }
                case "model" ->
                {
                    String key = ModelPackPaths.relative(string(entry, "modelKey"));
                    require(key.equals(string(entry, "name")) && (ModelPackManifest.MODELS_PATH + key).equals(string(entry, "path"))
                        && models.add(key), key);
                }
                default -> throw invalid("entries.type");
            }
        }

        var filmLinks = sourceScope.isEmpty() ? readFilmLinks(root, filmPaths, filmPrefix) : Map.<String, Map<String, String>>of();
        List<String> selected = new ArrayList<>();
        for (JsonElement item : array(root.get("selectedFilms"), "selectedFilms"))
        {
            String path = string(item, "selectedFilms");
            require(filmPaths.remove(path), path);
            selected.add(path);
        }
        require(!selected.isEmpty(), "selectedFilms");
        readNotices(root, notices, "externalDependencies", "import_external");
        readNotices(root, notices, "missingDependencies", "import_missing");
        return new FilmPackImportManifest(string(root, "minecraftVersion"), string(root, "bbsVersion"),
            binding, prefix, sourceScope, dataVersion, fileCount, bytes,
            Collections.unmodifiableMap(files), List.copyOf(selected), List.copyOf(models), List.copyOf(notices), filmLinks);
    }

    private static Map<String, Map<String, String>> readFilmLinks(JsonObject root, Set<String> films, String prefix) throws IOException
    {
        if (!root.has("dependencies")) return Map.of();
        Map<String, Map<String, String>> links = new LinkedHashMap<>();
        for (JsonElement element : array(root.get("dependencies"), "dependencies"))
        {
            var dependency = object(element, "dependencies");
            var target = object(dependency.get("target"), "target");
            if (!string(target, "type").equals("film")) continue;
            String source = string(dependency, "film");
            String name = string(target, "name");
            String path = string(target, "path");
            require(films.contains(source) && films.contains(path) && path.equals(prefix + name + ".dat"), path);
            String location = string(dependency, "location");
            links.computeIfAbsent(source, ignored -> new LinkedHashMap<>()).put(location, name);
        }
        links.replaceAll((path, locations) -> Map.copyOf(locations));
        return Map.copyOf(links);
    }

    private static void readNotices(JsonObject root, Set<Notice> notices, String field, String warning) throws IOException
    {
        for (JsonElement element : array(root.get(field), field))
        {
            JsonObject entry = object(element, field);
            String key = warning;
            String detail = string(entry, "name");
            if (entry.has("pluginId"))
            {
                String pluginId = string(entry, "pluginId");
                String plugin = string(entry, "pluginName") + " (" + pluginId + ")";
                key = FabricLoader.getInstance().isModLoaded(pluginId) ? "import_plugin" : "import_plugin_missing";
                detail = plugin + " · " + detail;
            }
            notices.add(new Notice(key, detail));
        }
    }

    private static void add(Map<String, Content> files, String path, String target, JsonObject entry) throws IOException
    {
        ModelPackPaths.relative(path);
        long size = integer(entry, "size", FilmPackArchive.MAX_FILE_BYTES);
        require(files.putIfAbsent(path, new Content(target, size)) == null, path);
    }

    static String string(JsonObject object, String key) throws IOException
    {
        return string(object.get(key), key);
    }

    private static String string(JsonElement entry, String key) throws IOException
    {
        require(entry instanceof JsonPrimitive value && value.isString() && !value.getAsString().isEmpty(), key);
        return entry.getAsString();
    }

    private static String text(JsonObject object, String key) throws IOException
    {
        JsonElement entry = object.get(key);
        require(entry instanceof JsonPrimitive value && value.isString(), key);
        return entry.getAsString();
    }

    private static JsonObject object(JsonElement entry, String key) throws IOException
    {
        require(entry instanceof JsonObject, key);
        return entry.getAsJsonObject();
    }

    private static JsonArray array(JsonElement entry, String key) throws IOException
    {
        require(entry instanceof JsonArray, key);
        return entry.getAsJsonArray();
    }

    private static long integer(JsonObject entry, String key, long max) throws IOException
    {
        String value = number(entry, key);
        try
        {
            long number = Long.parseLong(value);
            require(number >= 0 && number <= max, key);
            return number;
        }
        catch (NumberFormatException exception)
        {
            throw invalid(key);
        }
    }

    private static String number(JsonObject entry, String key) throws IOException
    {
        JsonElement value = entry.get(key);
        require(value instanceof JsonPrimitive number && number.isNumber() && number.toString().matches("-?[0-9]+"), key);
        return value.toString();
    }

    static void require(boolean condition, String field) throws IOException
    {
        if (!condition)
        {
            throw invalid(field);
        }
    }

    private static FilmPackScan.Problem invalid(String field)
    {
        return new FilmPackScan.Problem("archive_invalid", field);
    }
}
