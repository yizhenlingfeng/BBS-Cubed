package gbeic.bbsplusplus.client.filmpack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gbeic.bbsplusplus.client.modelpack.ModelPackManifest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

record FilmPackManifest(String minecraftVersion, String bbsVersion, FilmPackScan.Report report, FilmPackWorld.Snapshot snapshot)
{
    static final String FORMAT = "bbs-film-pack";
    static final int VERSION = 1;
    static final int STRUCTURE_VERSION = 2;
    static final String STRUCTURE_TYPE = "world_structure";
    static final String STRUCTURES_PATH = "content/structures/";
    static final String PATH = ModelPackManifest.MANIFEST_PATH;
    static final String FILMS_PATH = "content/films/";
    static final String ASSETS_PATH = "content/assets/";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    String filmPath(String name)
    {
        String source = this.snapshot == null ? "unbound" : this.snapshot.binding().id().toString();
        return FILMS_PATH + source + "/" + name + ".dat";
    }

    String structurePath(String target)
    {
        return (this.snapshot == null ? STRUCTURES_PATH : this.snapshot.prefix()) + target;
    }

    byte[] encode() throws IOException
    {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        root.addProperty("version", this.report.worldStructures().isEmpty() ? VERSION : STRUCTURE_VERSION);
        root.addProperty("minecraftVersion", this.minecraftVersion);
        root.addProperty("bbsVersion", this.bbsVersion);
        FilmPackWorld.Binding binding = this.snapshot == null ? null : this.snapshot.binding();
        if (binding != null)
        {
            JsonObject world = new JsonObject();
            world.addProperty("id", binding.id().toString());
            world.addProperty("name", binding.name());
            world.addProperty("sourceScope", this.snapshot.world().root().getFileName().toString());
            root.add("worldBinding", world);
        }

        Map<String, String> assetPaths = new LinkedHashMap<>();
        this.report.assetFiles().forEach((path, file) -> assetPaths.put(file.link().toString(), path));
        JsonArray entries = new JsonArray();
        JsonArray selected = new JsonArray();
        JsonArray dependencies = new JsonArray();
        Set<FilmPackScan.Entry> external = new LinkedHashSet<>();
        Set<FilmPackScan.Entry> missing = new LinkedHashSet<>();
        for (FilmPackScan.Film film : this.report.films())
        {
            String path = this.filmPath(film.entry().name());
            JsonObject entry = item("film", film.entry().name());
            entry.addProperty("path", path);
            entry.addProperty("size", film.entry().bytes());
            if (binding != null)
            {
                entry.addProperty("worldId", binding.id().toString());
            }
            entries.add(entry);
            if (film.selected())
            {
                selected.add(path);
            }
            for (FilmPackScan.Use use : film.uses())
            {
                JsonObject dependency = new JsonObject();
                dependency.addProperty("film", path);
                dependency.addProperty("location", use.location());
                dependency.add("target", this.reference(use.entry(), assetPaths));
                dependencies.add(dependency);
                classify(use.entry(), external, missing);
            }
        }
        this.report.assetFiles().forEach((path, file) ->
        {
            JsonObject asset = item("asset", file.link().path);
            asset.addProperty("sourceId", file.link().source);
            asset.addProperty("path", path);
            asset.addProperty("size", file.stamp().size());
            entries.add(asset);
        });
        this.report.worldStructures().forEach((target, file) ->
        {
            JsonObject structure = item(STRUCTURE_TYPE, file.id());
            structure.addProperty("path", this.structurePath(target));
            structure.addProperty("size", file.stamp().size());
            entries.add(structure);
        });
        JsonArray modelDependencies = new JsonArray();
        for (var modelGroup : this.report.modelFiles().entrySet())
        {
            FilmPackScan.Entry model = modelGroup.getKey();
            if (this.report.localModels().contains(model.name()))
            {
                entries.add(this.reference(model, assetPaths));
            }
            JsonObject modelEntry = this.reference(model, assetPaths);
            JsonArray children = new JsonArray();
            for (FilmPackScan.Entry file : modelGroup.getValue())
            {
                children.add(this.reference(file, assetPaths));
                classify(file, external, missing);
            }
            modelEntry.add("dependencies", children);
            modelDependencies.add(modelEntry);
        }
        if (this.snapshot != null)
        {
            JsonObject world = item("world", binding.name());
            world.addProperty("worldId", binding.id().toString());
            world.addProperty("path", this.snapshot.prefix());
            world.addProperty("dataVersion", this.snapshot.dataVersion());
            world.addProperty("files", this.snapshot.files().size());
            world.addProperty("size", this.snapshot.bytes());
            entries.add(world);
        }
        root.add("entries", entries);
        root.add("selectedFilms", selected);
        root.add("dependencies", dependencies);
        root.add("modelDependencies", modelDependencies);
        root.add("externalDependencies", this.references(external, assetPaths));
        root.add("missingDependencies", this.references(missing, assetPaths));
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static JsonObject item(String type, String name)
    {
        JsonObject object = new JsonObject();
        object.addProperty("type", type);
        object.addProperty("name", name);
        return object;
    }

    private JsonObject reference(FilmPackScan.Entry entry, Map<String, String> assetPaths) throws IOException
    {
        String type = switch (entry.kind())
        {
            case FILM -> "film";
            case MODEL -> "model";
            case PARTICLE -> "particle";
            case FILE -> "asset";
            case WORLD_STRUCTURE -> STRUCTURE_TYPE;
            case EXTERNAL -> "external";
            case MISSING -> "missing";
        };
        JsonObject result = item(type, entry.name());
        if (entry.kind() == FilmPackScan.Kind.FILM)
        {
            result.addProperty("path", this.filmPath(entry.name()));
        }
        else if (entry.kind() == FilmPackScan.Kind.MODEL)
        {
            result.addProperty("modelKey", entry.name());
            if (this.report.localModels().contains(entry.name()))
            {
                result.addProperty("path", ModelPackManifest.MODELS_PATH + entry.name());
            }
        }
        else if (entry.kind() == FilmPackScan.Kind.FILE)
        {
            result.addProperty("path", assetPaths.get(entry.name()));
        }
        else if (entry.kind() == FilmPackScan.Kind.WORLD_STRUCTURE)
        {
            result.addProperty("path", this.structurePath(FilmPackStructures.generatedPath(entry.name())));
        }
        if (entry.plugin() != null)
        {
            result.addProperty("pluginId", entry.plugin().id());
            result.addProperty("pluginName", entry.plugin().name());
        }
        if (!entry.reason().isEmpty())
        {
            result.addProperty("reason", entry.reason());
        }
        return result;
    }

    private JsonArray references(Set<FilmPackScan.Entry> entries, Map<String, String> assetPaths) throws IOException
    {
        JsonArray list = new JsonArray();
        for (FilmPackScan.Entry entry : entries)
        {
            list.add(this.reference(entry, assetPaths));
        }
        return list;
    }

    private static void classify(FilmPackScan.Entry entry, Set<FilmPackScan.Entry> external, Set<FilmPackScan.Entry> missing)
    {
        if (entry.kind() == FilmPackScan.Kind.EXTERNAL || entry.kind() == FilmPackScan.Kind.PARTICLE
            || entry.kind() == FilmPackScan.Kind.MODEL && entry.plugin() != null)
        {
            external.add(entry);
        }
        else if (entry.kind() == FilmPackScan.Kind.MISSING)
        {
            missing.add(entry);
        }
    }
}
