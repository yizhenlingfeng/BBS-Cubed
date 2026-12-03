package gbeic.bbsplusplus.client.modelpack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static gbeic.bbsplusplus.client.modelpack.ModelPackException.Code.*;

public record ModelPackManifest(String bbsVersion, List<Model> entries, List<Category> categories)
{
    public static final String FORMAT = "bbs-model-pack";
    public static final int VERSION = 1;
    public static final String MANIFEST_PATH = "metadata/manifest.json";
    public static final String MODELS_PATH = "content/models/";
    private static final Pattern PLUGIN_ID = Pattern.compile("[a-z][a-z0-9_-]{1,63}");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    public ModelPackManifest
    {
        entries = List.copyOf(entries);
        categories = List.copyOf(categories);
    }

    public record Model(String modelKey, String path, String folderCategory, String pluginId)
    {
        public Model(String modelKey)
        {
            this(modelKey, MODELS_PATH + modelKey, ModelPackPaths.parent(modelKey), null);
        }

        public static Model builtIn(String modelKey, String pluginId)
        {
            return new Model(modelKey, null, ModelPackPaths.parent(modelKey), pluginId);
        }

        public boolean isBuiltIn()
        {
            return this.pluginId != null;
        }
    }

    public record Member(String modelKey, JsonObject formData)
    {
        public Member
        {
            formData = formData.deepCopy();
        }

        @Override
        public JsonObject formData()
        {
            return this.formData.deepCopy();
        }
    }

    public record Category(String sourceId, String title, List<Member> members)
    {
        public Category
        {
            members = List.copyOf(members);
        }
    }

    public static JsonObject readRoot(Reader source) throws ModelPackException
    {
        try
        {
            JsonReader reader = new JsonReader(source);
            JsonObject root = object(readJson(reader, 0), MANIFEST_PATH);
            if (reader.peek() != JsonToken.END_DOCUMENT)
            {
                throw new ModelPackException(INVALID_MANIFEST, MANIFEST_PATH);
            }
            return root;
        }
        catch (ModelPackException e)
        {
            throw e;
        }
        catch (IOException | IllegalArgumentException | IllegalStateException e)
        {
            throw new ModelPackException(INVALID_MANIFEST, MANIFEST_PATH, e);
        }
    }

    static ModelPackManifest read(Reader source) throws ModelPackException
    {
        JsonObject root = readRoot(source);

        String format = string(root, "format");
        if (!FORMAT.equals(format))
        {
            throw new ModelPackException(UNSUPPORTED_FORMAT, format);
        }

        JsonElement version = root.get("version");
        if (!(version instanceof JsonPrimitive number) || !number.isNumber() || !number.toString().matches("-?[0-9]+"))
        {
            throw new ModelPackException(INVALID_MANIFEST, "version");
        }
        if (!Integer.toString(VERSION).equals(number.toString()))
        {
            throw new ModelPackException(UNSUPPORTED_VERSION, number.toString());
        }

        List<Model> models = new ArrayList<>();
        for (JsonElement entry : array(root, "entries"))
        {
            JsonObject data = object(entry, "entries[]");
            String type = string(data, "type");
            switch (type)
            {
                case "model" -> models.add(new Model(string(data, "modelKey"), string(data, "path"),
                    string(data, "folderCategory"), null));
                case "builtin_model" ->
                {
                    if (data.has("path"))
                    {
                        throw new ModelPackException(INVALID_MANIFEST, "path");
                    }
                    models.add(new Model(string(data, "modelKey"), null, string(data, "folderCategory"), string(data, "pluginId")));
                }
                default -> throw new ModelPackException(UNSUPPORTED_ENTRY_TYPE, type);
            }
        }

        List<Category> categories = new ArrayList<>();
        for (JsonElement entry : array(root, "categories"))
        {
            JsonObject data = object(entry, "categories[]");
            List<Member> members = new ArrayList<>();
            for (JsonElement element : array(data, "members"))
            {
                JsonObject member = object(element, "members[]");
                members.add(new Member(string(member, "modelKey"), object(member.get("formData"), "formData")));
            }
            categories.add(new Category(string(data, "sourceId"), string(data, "title"), members));
        }

        ModelPackManifest manifest = new ModelPackManifest(root.has("bbsVersion") ? string(root, "bbsVersion") : null,
            models, categories);
        manifest.validate();
        return manifest;
    }

    void validate() throws ModelPackException
    {
        if (this.entries.isEmpty())
        {
            throw new ModelPackException(INVALID_MANIFEST, "entries");
        }

        Set<String> keys = new HashSet<>();
        Set<String> foldedKeys = new HashSet<>();
        for (Model model : this.entries)
        {
            String key = ModelPackPaths.relative(model.modelKey());
            String folder = model.folderCategory().isEmpty() ? "" : ModelPackPaths.relative(model.folderCategory());
            boolean validSource = model.isBuiltIn()
                ? model.path() == null && PLUGIN_ID.matcher(model.pluginId()).matches()
                : (MODELS_PATH + key).equals(ModelPackPaths.relative(model.path()));
            if (!validSource || !folder.equals(ModelPackPaths.parent(key))
                || !foldedKeys.add(ModelPackPaths.fold(key)))
            {
                throw new ModelPackException(INVALID_MANIFEST, key);
            }
            keys.add(key);
        }

        Set<String> ids = new HashSet<>();
        for (Category category : this.categories)
        {
            if (category.sourceId().isBlank() || !ids.add(category.sourceId()) || category.members().isEmpty())
            {
                throw new ModelPackException(INVALID_MANIFEST, category.sourceId());
            }
            for (Member member : category.members())
            {
                if (!keys.contains(ModelPackPaths.relative(member.modelKey())))
                {
                    throw new ModelPackException(INVALID_MANIFEST, member.modelKey());
                }
            }
        }
    }

    byte[] encode() throws ModelPackException
    {
        this.validate();
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        root.addProperty("version", VERSION);
        if (this.bbsVersion != null)
        {
            root.addProperty("bbsVersion", this.bbsVersion);
        }

        JsonArray models = new JsonArray();
        for (Model model : this.entries)
        {
            JsonObject data = new JsonObject();
            data.addProperty("modelKey", model.modelKey());
            if (model.isBuiltIn())
            {
                data.addProperty("type", "builtin_model");
                data.addProperty("pluginId", model.pluginId());
            }
            else
            {
                data.addProperty("type", "model");
                data.addProperty("path", model.path());
            }
            data.addProperty("folderCategory", model.folderCategory());
            models.add(data);
        }
        root.add("entries", models);

        JsonArray categories = new JsonArray();
        for (Category category : this.categories)
        {
            JsonObject data = new JsonObject();
            data.addProperty("sourceId", category.sourceId());
            data.addProperty("title", category.title());
            JsonArray members = new JsonArray();
            for (Member member : category.members())
            {
                JsonObject item = new JsonObject();
                item.addProperty("modelKey", member.modelKey());
                item.add("formData", member.formData);
                members.add(item);
            }
            data.add("members", members);
            categories.add(data);
        }
        root.add("categories", categories);
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static JsonElement readJson(JsonReader reader, int depth) throws IOException
    {
        if (depth > 96)
        {
            throw new ModelPackException(LIMIT_EXCEEDED, MANIFEST_PATH);
        }
        return switch (reader.peek())
        {
            case BEGIN_OBJECT -> {
                JsonObject object = new JsonObject();
                reader.beginObject();
                while (reader.hasNext())
                {
                    String name = reader.nextName();
                    if (object.has(name))
                    {
                        throw new ModelPackException(INVALID_MANIFEST, name);
                    }
                    object.add(name, readJson(reader, depth + 1));
                }
                reader.endObject();
                yield object;
            }
            case BEGIN_ARRAY -> {
                JsonArray array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext())
                {
                    array.add(readJson(reader, depth + 1));
                }
                reader.endArray();
                yield array;
            }
            case STRING -> new JsonPrimitive(reader.nextString());
            case NUMBER -> JsonParser.parseString(reader.nextString());
            case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
            case NULL -> {
                reader.nextNull();
                yield JsonNull.INSTANCE;
            }
            default -> throw new ModelPackException(INVALID_MANIFEST, reader.getPath());
        };
    }

    private static JsonObject object(JsonElement element, String field) throws ModelPackException
    {
        if (!(element instanceof JsonObject object))
        {
            throw new ModelPackException(INVALID_MANIFEST, field);
        }
        return object;
    }

    private static JsonArray array(JsonObject parent, String field) throws ModelPackException
    {
        if (!(parent.get(field) instanceof JsonArray array))
        {
            throw new ModelPackException(INVALID_MANIFEST, field);
        }
        return array;
    }

    private static String string(JsonObject parent, String field) throws ModelPackException
    {
        if (!(parent.get(field) instanceof JsonPrimitive value) || !value.isString())
        {
            throw new ModelPackException(INVALID_MANIFEST, field);
        }
        return value.getAsString();
    }
}
