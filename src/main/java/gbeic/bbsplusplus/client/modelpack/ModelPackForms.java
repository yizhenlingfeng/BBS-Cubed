package gbeic.bbsplusplus.client.modelpack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteArrayType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntArrayType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.LongArrayType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.data.types.ShortArrayType;
import mchorse.bbs_mod.data.types.ShortType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.forms.UIFormList;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static gbeic.bbsplusplus.client.modelpack.ModelPackException.Code.INVALID_FORM;
import static gbeic.bbsplusplus.client.modelpack.ModelPackException.Code.MODEL_NOT_FOUND;

final class ModelPackForms
{
    // JSON objects and lists keep the native fields. This escape retains native array and numeric types.
    private static final String NATIVE_TYPE = "$bbsType";
    private static final String VALUE = "value";

    record Snapshot(Map<String, Path> models, List<ModelPackManifest.Model> builtIns, List<ModelPackManifest.Category> categories)
    {
        Snapshot
        {
            models = Collections.unmodifiableMap(new LinkedHashMap<>(models));
            builtIns = List.copyOf(builtIns);
            categories = List.copyOf(categories);
        }
    }

    private ModelPackForms()
    {}

    static Snapshot snapshot(UIFormList list, List<ModelForm> selected) throws IOException
    {
        ModelPackSources sources = new ModelPackSources();
        Map<String, Path> models = new LinkedHashMap<>();
        Map<String, ModelPackManifest.Model> builtIns = new LinkedHashMap<>();
        Set<String> keys = new LinkedHashSet<>();
        List<ModelPackManifest.Member> uncategorized = new ArrayList<>();
        Set<Form> picked = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<UserFormCategory> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<UserFormCategory> categories = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (ModelForm form : selected)
        {
            picked.add(form);
            String key = ModelPackPaths.relative(form.model.get());
            if (keys.add(key))
            {
                ModelPackSources.Source source = sources.find(key);
                if (source != null && source.pluginId() != null)
                {
                    builtIns.put(key, ModelPackManifest.Model.builtIn(key, source.pluginId()));
                }
                else
                {
                    Path folder = source == null ? BbsModelPackAccess.modelFolder(key) : source.folder();
                    if (folder == null || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS))
                    {
                        missing.add(key);
                    }
                    else
                    {
                        models.put(key, folder);
                    }
                }
            }
            if (list.categoryOf(form) instanceof UserFormCategory category)
            {
                if (seen.add(category)) categories.add(category);
            }
            else if (builtIns.containsKey(key))
            {
                uncategorized.add(write(form));
            }
        }
        if (!missing.isEmpty())
        {
            throw new ModelPackException(MODEL_NOT_FOUND, String.join(", ", missing));
        }

        List<ModelPackManifest.Category> records = new ArrayList<>();
        for (UserFormCategory category : categories)
        {
            List<ModelPackManifest.Member> members = new ArrayList<>();
            for (Form form : category.getForms())
            {
                if (picked.contains(form) && form instanceof ModelForm model && list.categoryOf(form) == category)
                {
                    members.add(write(model));
                }
            }
            if (!members.isEmpty())
            {
                records.add(new ModelPackManifest.Category(category.visible.getId(), category.title.get(), members));
            }
        }
        if (!uncategorized.isEmpty())
        {
            Set<String> ids = new LinkedHashSet<>();
            records.forEach(category -> ids.add(category.sourceId()));
            String id = "bbspp:builtin-models";
            for (int i = 2; ids.contains(id); i++) id = "bbspp:builtin-models-" + i;
            records.add(new ModelPackManifest.Category(id, UIModelPackPreview.key("builtin_category").get(), uncategorized));
        }
        return new Snapshot(models, List.copyOf(builtIns.values()), records);
    }

    private static ModelPackManifest.Member write(ModelForm form) throws ModelPackException
    {
        String key = form.model.get();
        try
        {
            MapType data = FormUtils.toData(form);
            if (data == null)
            {
                throw new ModelPackException(INVALID_FORM, key);
            }
            return new ModelPackManifest.Member(key, encodeMap(data));
        }
        catch (RuntimeException e)
        {
            throw new ModelPackException(INVALID_FORM, key, e);
        }
    }

    static ModelForm read(ModelPackManifest.Member member) throws ModelPackException
    {
        try
        {
            MapType data = decodeMap(member.formData());
            if (!member.modelKey().equals(data.getString("model")))
            {
                throw new ModelPackException(INVALID_FORM, member.modelKey());
            }
            Form form = FormUtils.fromData(data);
            if (form instanceof ModelForm model && member.modelKey().equals(model.model.get()))
            {
                return model;
            }
            throw new ModelPackException(INVALID_FORM, member.modelKey());
        }
        catch (RuntimeException e)
        {
            throw new ModelPackException(INVALID_FORM, member.modelKey(), e);
        }
    }

    static JsonObject encodeMap(MapType map) throws ModelPackException
    {
        JsonObject object = new JsonObject();
        for (var entry : map)
        {
            object.add(entry.getKey(), encode(entry.getValue()));
        }
        return object;
    }

    static MapType decodeMap(JsonObject object) throws ModelPackException
    {
        MapType map = new MapType(false);
        for (var entry : object.entrySet())
        {
            map.put(entry.getKey(), decode(entry.getValue()));
        }
        return map;
    }

    private static JsonElement encode(BaseType data) throws ModelPackException
    {
        if (data instanceof MapType map)
        {
            JsonObject value = encodeMap(map);
            return value.has(NATIVE_TYPE) ? typed("map", value) : value;
        }
        if (data instanceof ListType list)
        {
            JsonArray value = new JsonArray();
            for (BaseType item : list)
            {
                value.add(encode(item));
            }
            return value;
        }
        if (data.isString())
        {
            return new JsonPrimitive(data.asString());
        }
        if (data instanceof NumericType number)
        {
            return switch (data.getTypeId())
            {
                case BaseType.TYPE_BYTE -> number.intValue() == 0 || number.intValue() == 1
                    ? new JsonPrimitive(number.boolValue()) : typed("byte", new JsonPrimitive(number.intValue()));
                case BaseType.TYPE_SHORT -> typed("short", new JsonPrimitive(number.intValue()));
                case BaseType.TYPE_INT -> new JsonPrimitive(number.intValue());
                case BaseType.TYPE_LONG -> typed("long", new JsonPrimitive(number.longValue()));
                case BaseType.TYPE_FLOAT -> typed("float", new JsonPrimitive(Float.toString(number.floatValue())));
                case BaseType.TYPE_DOUBLE -> typed("double", new JsonPrimitive(Double.toString(number.doubleValue())));
                default -> throw new ModelPackException(INVALID_FORM, data.toString());
            };
        }
        JsonArray array = new JsonArray();
        if (data instanceof ByteArrayType bytes)
        {
            for (byte item : bytes.value) array.add(item);
            return typed("bytes", array);
        }
        if (data instanceof ShortArrayType shorts)
        {
            for (short item : shorts.value) array.add(item);
            return typed("shorts", array);
        }
        if (data instanceof IntArrayType integers)
        {
            for (int item : integers.value) array.add(item);
            return typed("ints", array);
        }
        if (data instanceof LongArrayType longs)
        {
            for (long item : longs.value) array.add(item);
            return typed("longs", array);
        }
        throw new ModelPackException(INVALID_FORM, String.valueOf(data));
    }

    private static JsonObject typed(String type, JsonElement value)
    {
        JsonObject result = new JsonObject();
        result.addProperty(NATIVE_TYPE, type);
        result.add(VALUE, value);
        return result;
    }

    private static BaseType decode(JsonElement json) throws ModelPackException
    {
        if (json instanceof JsonObject object)
        {
            if (!object.has(NATIVE_TYPE))
            {
                return decodeMap(object);
            }
            if (object.size() != 2 || !object.has(VALUE))
            {
                throw new ModelPackException(INVALID_FORM, NATIVE_TYPE);
            }
            JsonElement value = object.get(VALUE);
            return switch (object.get(NATIVE_TYPE).getAsString())
            {
                case "map" -> decodeMap(value.getAsJsonObject());
                case "byte" -> new ByteType(value.getAsBigDecimal().byteValueExact());
                case "short" -> new ShortType(value.getAsBigDecimal().shortValueExact());
                case "long" -> new LongType(value.getAsBigDecimal().longValueExact());
                case "float" -> new FloatType(Float.parseFloat(value.getAsString()));
                case "double" -> new DoubleType(Double.parseDouble(value.getAsString()));
                case "bytes" -> new ByteArrayType(byteArray(value.getAsJsonArray()));
                case "shorts" -> new ShortArrayType(shortArray(value.getAsJsonArray()));
                case "ints" -> new IntArrayType(intArray(value.getAsJsonArray()));
                case "longs" -> new LongArrayType(longArray(value.getAsJsonArray()));
                default -> throw new ModelPackException(INVALID_FORM, NATIVE_TYPE);
            };
        }
        if (json instanceof JsonArray array)
        {
            ListType list = new ListType();
            for (JsonElement element : array)
            {
                list.add(decode(element));
            }
            return list;
        }
        if (json instanceof JsonPrimitive primitive)
        {
            if (primitive.isString()) return new StringType(primitive.getAsString());
            if (primitive.isBoolean()) return new ByteType(primitive.getAsBoolean());
            String number = primitive.getAsString();
            if (number.indexOf('.') >= 0 || number.indexOf('e') >= 0 || number.indexOf('E') >= 0)
            {
                return new DoubleType(primitive.getAsDouble());
            }
            long integer = new BigDecimal(number).longValueExact();
            return integer >= Integer.MIN_VALUE && integer <= Integer.MAX_VALUE
                ? new IntType((int) integer) : new LongType(integer);
        }
        throw new ModelPackException(INVALID_FORM, String.valueOf(json));
    }

    private static byte[] byteArray(JsonArray array)
    {
        byte[] output = new byte[array.size()];
        for (int i = 0; i < output.length; i++) output[i] = array.get(i).getAsBigDecimal().byteValueExact();
        return output;
    }

    private static short[] shortArray(JsonArray array)
    {
        short[] output = new short[array.size()];
        for (int i = 0; i < output.length; i++) output[i] = array.get(i).getAsBigDecimal().shortValueExact();
        return output;
    }

    private static int[] intArray(JsonArray array)
    {
        int[] output = new int[array.size()];
        for (int i = 0; i < output.length; i++) output[i] = array.get(i).getAsBigDecimal().intValueExact();
        return output;
    }

    private static long[] longArray(JsonArray array)
    {
        long[] output = new long[array.size()];
        for (int i = 0; i < output.length; i++) output[i] = array.get(i).getAsBigDecimal().longValueExact();
        return output;
    }
}
