package gbeic.bbsplusplus.client.modelpack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.IntArrayType;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

import static gbeic.bbsplusplus.client.modelpack.ModelPackException.Code.*;
import static gbeic.bbsplusplus.client.modelpack.ModelPackManifest.MANIFEST_PATH;
import static org.junit.jupiter.api.Assertions.*;

class ModelPackArchiveTest
{
    private static final String PARENT = "示例/parent";
    private static final String CHILD = PARENT + "/child";
    private static final String OTHER = PARENT + "/other";

    @TempDir
    Path temp;

    @Test
    void roundTripsCompleteDirectoriesAndOrderedFormData() throws IOException
    {
        var plan = this.plan();
        assertEquals(List.of(PARENT, CHILD, OTHER), keys(plan.manifest()));
        Path archive = this.temp.resolve("模型包.zip");
        ModelPackArchive.write(archive, plan, ModelPackArchiveTest::isModel);
        var inspected = ModelPackArchive.inspect(archive, ModelPackArchiveTest::isModel);
        assertEquals(plan.manifest(), inspected.manifest());
        assertEquals(plan.files(), inspected.files());
        var members = inspected.manifest().categories().get(0).members();
        assertEquals(List.of(CHILD, PARENT, PARENT), members.stream().map(ModelPackManifest.Member::modelKey).toList());
        assertEquals(List.of("子", "预设一", "预设二"), members.stream().map(member -> member.formData().get("name").getAsString()).toList());

        Path stage = Files.createDirectory(this.temp.resolve("stage"));
        ModelPackArchive.extract(archive, inspected, List.of(PARENT), stage);
        assertArrayEquals(new byte[]{0, -1, 17}, Files.readAllBytes(stage.resolve(PARENT + "/unknown.bin")));
        assertTrue(Files.isDirectory(stage.resolve(PARENT + "/empty")));
        assertEquals("child", Files.readString(stage.resolve(CHILD + "/model.geo.json")));
        assertEquals("other", Files.readString(stage.resolve(OTHER + "/model.geo.json")));
        assertEquals(TARGET_CONFLICT, assertThrows(ModelPackException.class, () ->
            ModelPackArchive.write(archive, plan, ModelPackArchiveTest::isModel)).code());
        assertEquals(inspected.fingerprint(), ModelPackArchive.inspect(archive, ModelPackArchiveTest::isModel).fingerprint());
    }

    @Test
    void selectsChildWithoutWritingParentOrSiblingAndFiltersCategoryMembers() throws IOException
    {
        var plan = this.plan();
        var selection = new ModelPackSelection(plan.manifest(), Map.of());
        assertEquals(List.of(PARENT), selection.freeze().roots());
        selection.select(CHILD, false);
        assertEquals(List.of(OTHER), selection.freeze().models());
        assertTrue(selection.freeze().categories().isEmpty());
        selection.selectAll(false);
        selection.select(CHILD, true);
        var chosen = selection.freeze();
        assertEquals(List.of(CHILD), chosen.roots());
        assertEquals(1, chosen.members());
        assertEquals("子", chosen.categories().get(0).members().get(0).formData().get("name").getAsString());
        selection.selectCategory("source", false);
        assertEquals(List.of(CHILD), selection.freeze().models());
        assertTrue(selection.freeze().categories().isEmpty());
        selection.select(PARENT, true);
        assertEquals(List.of(PARENT, CHILD, OTHER), selection.freeze().models());
        assertEquals(List.of(PARENT), selection.freeze().roots());

        Path archive = this.temp.resolve("partial.zip");
        ModelPackArchive.write(archive, plan, ModelPackArchiveTest::isModel);
        var inspected = ModelPackArchive.inspect(archive, ModelPackArchiveTest::isModel);
        Path stage = Files.createDirectory(this.temp.resolve("partial"));
        ModelPackArchive.extract(archive, inspected, chosen.roots(), stage);
        assertTrue(Files.isRegularFile(stage.resolve(CHILD + "/model.geo.json")));
        assertFalse(Files.exists(stage.resolve(PARENT + "/model.geo.json")));
        assertFalse(Files.exists(stage.resolve(OTHER)));
    }

    @Test
    void blocksExistingKeysAndPathsAndPropagatesChildConflictToParent() throws IOException
    {
        var plan = this.plan();
        Path destination = this.temp.resolve("models");
        var conflicts = ModelPackSelection.conflicts(destination, keys(plan.manifest()), List.of(CHILD.toUpperCase(java.util.Locale.ROOT)));
        assertEquals(ModelPackSelection.ConflictKind.MODEL_KEY, conflicts.get(CHILD).kind());
        var selection = new ModelPackSelection(plan.manifest(), conflicts);
        assertEquals(ModelPackSelection.ConflictKind.DESCENDANT, selection.conflicts().get(PARENT).kind());
        selection.select(PARENT, true);
        assertEquals(List.of(OTHER), selection.freeze().roots());
        assertTrue(selection.freeze().categories().isEmpty());

        Path existing = Files.createDirectories(destination.resolve(PARENT));
        assertEquals(Map.of(PARENT, new ModelPackSelection.Conflict(ModelPackSelection.ConflictKind.DESTINATION, existing.toString())),
            ModelPackSelection.conflicts(destination, keys(plan.manifest()), List.of()));
        Path blocked = Files.writeString(destination.resolve(CHILD), "existing file");
        conflicts = ModelPackSelection.conflicts(destination, keys(plan.manifest()), List.of());
        assertEquals(blocked.toString(), conflicts.get(CHILD).detail());
        assertEquals("existing file", Files.readString(blocked));
        assertEquals(List.of(OTHER), new ModelPackSelection(plan.manifest(), conflicts).freeze().models());
    }

    @Test
    void keepsExactInstalledModelKeysInSelectedCategoriesWithoutSelectingTheirFiles() throws IOException
    {
        var manifest = this.plan().manifest();
        Path destination = this.temp.resolve("models");
        var conflicts = ModelPackSelection.conflicts(destination, keys(manifest), List.of(CHILD, PARENT.toUpperCase(java.util.Locale.ROOT)));
        assertEquals(ModelPackSelection.ConflictKind.EXISTING_MODEL, conflicts.get(CHILD).kind());
        assertEquals(ModelPackSelection.ConflictKind.MODEL_KEY, conflicts.get(PARENT).kind());
        var selection = new ModelPackSelection(manifest, conflicts);
        assertEquals(List.of(OTHER), selection.freeze().models());
        selection.selectAll(false);
        var chosen = selection.freeze();
        assertFalse(chosen.isEmpty());
        assertTrue(chosen.models().isEmpty());
        assertTrue(chosen.roots().isEmpty());
        assertEquals(List.of(CHILD), chosen.categories().get(0).members().stream().map(ModelPackManifest.Member::modelKey).toList());
        selection.selectCategory("source", false);
        assertTrue(selection.freeze().isEmpty());
    }

    @Test
    void sharesBuiltInFormsWithoutIncludingPluginGeometry() throws IOException
    {
        var model = ModelPackManifest.Model.builtIn("emoticons/steve_simple", "bbs");
        var appearance = member(model.modelKey(), "Steve variant");
        var category = new ModelPackManifest.Category("built-in", "Built-in forms", List.of(appearance));
        var plan = ModelPackArchive.scan(Map.of(), List.of(model), List.of(category), "2.8", ModelPackArchiveTest::isModel);
        Path archive = this.temp.resolve("built-in.zip");
        ModelPackArchive.write(archive, plan, ModelPackArchiveTest::isModel);
        var inspected = ModelPackArchive.inspect(archive, ModelPackArchiveTest::isModel);
        assertEquals(plan.manifest(), inspected.manifest());
        assertTrue(inspected.files().isEmpty());
        assertEquals("bbs", inspected.manifest().entries().get(0).pluginId());

        var status = new ModelPackSelection.Conflict(ModelPackSelection.ConflictKind.BUILTIN_MODEL, "bbs");
        var chosen = new ModelPackSelection(inspected.manifest(), Map.of(model.modelKey(), status)).freeze();
        assertTrue(chosen.roots().isEmpty());
        assertEquals(List.of(category), chosen.categories());
        ModelPackArchive.extract(archive, inspected, chosen.roots(), Files.createDirectory(this.temp.resolve("reference-stage")));

        String manifest = new String(plan.manifest().encode(), StandardCharsets.UTF_8);
        assertRejected(INVALID_ARCHIVE, zip("bundled-payload.zip", manifest,
            "content/models/emoticons/steve_simple/copied.png", 0100644));
        var invalid = JsonParser.parseString(manifest).getAsJsonObject();
        invalid.getAsJsonArray("entries").get(0).getAsJsonObject().addProperty("pluginId", "Bad Plugin");
        assertRejected(INVALID_MANIFEST, zip("invalid-plugin.zip", invalid.toString(), null, 0));
    }

    @Test
    void missingPluginMemberLeavesItsLocalParentAndTheRestOfTheCategoryImportable() throws IOException
    {
        Path parent = Files.createDirectory(this.temp.resolve("parent"));
        Files.writeString(parent.resolve("model.geo.json"), "parent geometry");
        Path referenceDirectory = Files.createDirectory(parent.resolve("child"));
        Files.writeString(referenceDirectory.resolve("overlay.png"), "local overlay for the plugin model");
        var reference = ModelPackManifest.Model.builtIn(CHILD, "separate_addon");
        var parentForm = member(PARENT, "Local appearance");
        var category = new ModelPackManifest.Category("mix", "Mixed forms", List.of(member(CHILD, "Plugin appearance"), parentForm));
        var plan = ModelPackArchive.scan(Map.of(PARENT, parent), List.of(reference), List.of(category), "2.8",
            ModelPackArchiveTest::isModel);
        Path archive = this.temp.resolve("mixed.zip");
        ModelPackArchive.write(archive, plan, ModelPackArchiveTest::isModel);
        var inspected = ModelPackArchive.inspect(archive, ModelPackArchiveTest::isModel);
        var missing = new ModelPackSelection.Conflict(ModelPackSelection.ConflictKind.MISSING_PLUGIN, "separate_addon");
        var chosen = new ModelPackSelection(inspected.manifest(), Map.of(CHILD, missing)).freeze();
        assertEquals(List.of(PARENT), chosen.roots());
        assertEquals(List.of(parentForm), chosen.categories().get(0).members());
        Path stage = Files.createDirectory(this.temp.resolve("mixed-stage"));
        ModelPackArchive.extract(archive, inspected, chosen.roots(), stage);
        assertEquals("parent geometry", Files.readString(stage.resolve(PARENT + "/model.geo.json")));
        assertFalse(Files.exists(stage.resolve(CHILD)));
    }

    @Test
    void rejectsUnsupportedVersionAndEntryType() throws IOException
    {
        JsonObject manifest = JsonParser.parseString(new String(this.plan().manifest().encode(), StandardCharsets.UTF_8)).getAsJsonObject();
        manifest.addProperty("version", 2);
        assertRejected(UNSUPPORTED_VERSION, zip("version.zip", manifest.toString(), null, 0));
        manifest.addProperty("version", 1);
        manifest.getAsJsonArray("entries").get(0).getAsJsonObject().addProperty("type", "plugin");
        assertRejected(UNSUPPORTED_ENTRY_TYPE, zip("type.zip", manifest.toString(), null, 0));
        String duplicate = """
            {"format":"bbs-model-pack","format":"bbs-model-pack"}
            """;
        assertRejected(INVALID_MANIFEST, zip("duplicate.json.zip", duplicate, null, 0));
    }

    @Test
    void rejectsTraversalCaseCollisionsAndLinks() throws IOException
    {
        assertRejected(INVALID_PATH, zip("traversal.zip", "{}", "content/models/../../escape", 0100644));
        assertRejected(INVALID_PATH, zip("absolute.zip", "{}", "C:/outside", 0100644));
        assertRejected(INVALID_ARCHIVE, zip("symlink.zip", "{}", "content/models/pack/link", 0120777));
        Path duplicate = this.temp.resolve("collision.zip");
        try (var out = new ZipArchiveOutputStream(duplicate.toFile()))
        {
            add(out, MANIFEST_PATH, "{}", 0100644);
            add(out, "content/models/Model/file", "1", 0100644);
            add(out, "content/models/model/other", "2", 0100644);
        }
        assertRejected(INVALID_PATH, duplicate);
    }

    @Test
    void checksCrcAndRejectsAnArchiveChangedAfterPreview() throws IOException
    {
        var plan = this.plan();
        Path archive = this.temp.resolve("changed.zip");
        ModelPackArchive.write(archive, plan, ModelPackArchiveTest::isModel);
        var checked = ModelPackArchive.inspect(archive, ModelPackArchiveTest::isModel);
        Files.writeString(archive, "changed", java.nio.file.StandardOpenOption.APPEND);
        Path stage = Files.createDirectory(this.temp.resolve("unchanged-stage"));
        assertEquals(ARCHIVE_CHANGED, assertThrows(ModelPackException.class, () ->
            ModelPackArchive.extract(archive, checked, List.of(PARENT), stage)).code());
        try (var children = Files.list(stage))
        {
            assertEquals(0, children.count());
        }

        Path crc = this.temp.resolve("crc.zip");
        var manifest = new ModelPackManifest(null, List.of(new ModelPackManifest.Model("example")), List.of());
        String payload = "payload-with-expected-crc";
        try (var out = new ZipArchiveOutputStream(crc.toFile()))
        {
            add(out, MANIFEST_PATH, new String(manifest.encode(), StandardCharsets.UTF_8), 0100644);
            var entry = new ZipArchiveEntry("content/models/example/model.geo.json");
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            CRC32 expected = new CRC32();
            expected.update(bytes);
            entry.setMethod(ZipArchiveOutputStream.STORED);
            entry.setSize(bytes.length);
            entry.setCrc(expected.getValue());
            out.putArchiveEntry(entry);
            out.write(bytes);
            out.closeArchiveEntry();
        }
        byte[] bytes = Files.readAllBytes(crc);
        int offset = new String(bytes, StandardCharsets.ISO_8859_1).indexOf(payload);
        assertTrue(offset >= 0);
        bytes[offset] ^= 1;
        Files.write(crc, bytes);
        assertRejected(INVALID_ARCHIVE, crc);
    }

    @Test
    void keepsNativeDataTypesIncludingNestedReservedKeys() throws IOException
    {
        MapType nativeData = new MapType(false);
        nativeData.putString("model", PARENT);
        nativeData.putLong("seed", Long.MAX_VALUE);
        nativeData.putDouble("value", -0.125D);
        nativeData.put("mask", new IntArrayType(new int[]{0, -17, Integer.MAX_VALUE}));
        MapType nested = new MapType(false);
        nested.putString("$bbsType", "custom data");
        nativeData.put("properties", nested);
        var result = ModelPackForms.decodeMap(ModelPackForms.encodeMap(nativeData));
        assertEquals(ModelPackForms.encodeMap(nativeData), ModelPackForms.encodeMap(result));
        assertInstanceOf(IntArrayType.class, result.get("mask"));
        assertEquals("custom data", result.getMap("properties").getString("$bbsType"));
    }

    private ModelPackArchive.Export plan() throws IOException
    {
        Path source = Files.createDirectories(this.temp.resolve("source"));
        Files.writeString(source.resolve("model.geo.json"), "parent");
        Files.write(source.resolve("unknown.bin"), new byte[]{0, -1, 17});
        Files.createDirectory(source.resolve("empty"));
        Path child = Files.createDirectory(source.resolve("child"));
        Files.writeString(child.resolve("model.geo.json"), "child");
        Files.writeString(Files.createDirectory(source.resolve("other")).resolve("model.geo.json"), "other");
        var selected = new LinkedHashMap<String, Path>();
        selected.put(PARENT, source);
        selected.put(CHILD, child);
        return ModelPackArchive.scan(selected, List.of(new ModelPackManifest.Category("source", "类别",
            List.of(member(CHILD, "子"), member(PARENT, "预设一"), member(PARENT, "预设二")))), "2.8", ModelPackArchiveTest::isModel);
    }

    private static ModelPackManifest.Member member(String model, String name)
    {
        JsonObject form = new JsonObject();
        form.addProperty("model", model);
        form.addProperty("name", name);
        return new ModelPackManifest.Member(model, form);
    }

    private static List<String> keys(ModelPackManifest manifest)
    {
        return manifest.entries().stream().map(ModelPackManifest.Model::modelKey).toList();
    }

    private static boolean isModel(String path)
    {
        return path.endsWith(".geo.json");
    }

    private Path zip(String file, String manifest, String extra, int mode) throws IOException
    {
        Path path = this.temp.resolve(file);
        try (var out = new ZipArchiveOutputStream(path.toFile()))
        {
            add(out, MANIFEST_PATH, manifest, 0100644);
            if (extra != null) add(out, extra, "data", mode);
        }
        return path;
    }

    private static void add(ZipArchiveOutputStream out, String name, String payload, int mode) throws IOException
    {
        var entry = new ZipArchiveEntry(name);
        entry.setUnixMode(mode);
        out.putArchiveEntry(entry);
        out.write(payload.getBytes(StandardCharsets.UTF_8));
        out.closeArchiveEntry();
    }

    private static void assertRejected(ModelPackException.Code code, Path archive)
    {
        assertEquals(code, assertThrows(ModelPackException.class, () ->
            ModelPackArchive.inspect(archive, ModelPackArchiveTest::isModel)).code());
    }
}
