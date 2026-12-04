package gbeic.bbsplusplus.client.filmpack;

import com.google.gson.JsonParser;
import gbeic.bbsplusplus.mixin.FilmPackAssetProviderAccessor;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.storage.DataStorage;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.resources.packs.ExternalAssetsSourcePack;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.LevelStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class FilmPackDependenciesTest
{
    private static final int MINECRAFT_1_20_4_DATA_VERSION = 3700;
    private static final String STRUCTURE = "generated/minecraft/structures/stage/tower.nbt";
    private static final String OTHER_STRUCTURE = "generated/demo/structures/unreferenced.nbt";
    private static final List<String> ASSETS = List.of("textures/image.png", "videos/trailer.mp4", "audio/trailer.ogg",
        "textures/replay.png", "videos/replay.mp4", "structures/demo/arch.nbt");

    @TempDir
    Path temp;

    @BeforeAll
    static void bootstrapMinecraft()
    {
        SharedConstants.createGameVersion();
    }

    @Test
    void unboundPackageInstallsReferencedMediaAndStructuresAndPreservesFilmIds() throws Exception
    {
        Path source = Files.createDirectory(this.temp.resolve("source"));
        FilmPackScan.Report report = this.scan(source, true);
        var assets = report.assetFiles().values().stream().map(file -> file.link().path).toList();
        assertEquals(Set.copyOf(ASSETS), Set.copyOf(assets));
        assertEquals(Set.of(STRUCTURE), report.worldStructures().keySet());
        assertEquals(2, report.films().size());
        assertEquals(1, report.selected());
        assertTrue(report.films().get(0).uses().stream().anyMatch(use -> use.entry().reason().equals("structure_missing")));
        assertTrue(report.films().get(0).uses().stream().anyMatch(use -> use.entry().reason().equals("external_source")));

        Path archive = this.writePack("unbound", report, null);
        var pack = FilmPackImport.inspectArchive(archive).film();
        assertTrue(pack.entries().containsKey(FilmPackManifest.STRUCTURES_PATH + STRUCTURE));
        assertNull(pack.manifest().binding());
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        Path destination = this.world(storage.getSavesDirectory().resolve("Existing"));
        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, pack.filmEntries()))
        {
            assertEquals(new FilmPackImportTarget.Result(2, 0), target(destination).install(storage, staged));
        }
        this.checkRestore(destination, report);
        var marker = FilmPackWorld.readId(destination.resolve(FilmPackWorld.ID_PATH));
        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, pack.filmEntries()))
        {
            assertEquals(new FilmPackImportTarget.Result(0, 2), target(destination).install(storage, staged));
        }
        assertEquals(marker, FilmPackWorld.readId(destination.resolve(FilmPackWorld.ID_PATH)));
    }

    @Test
    void skipsExistingFilmAndInstallsOtherFilmWithItsResources() throws Exception
    {
        Path source = Files.createDirectory(this.temp.resolve("source"));
        FilmPackScan.Report report = this.scan(source, true);
        Path archive = this.writePack("partial", report, null);
        var pack = FilmPackImport.inspectArchive(archive).film();
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        Path existing = this.world(storage.getSavesDirectory().resolve("Existing"));
        Path films = existing.resolve(FilmPackWorld.FILMS_PATH);
        write(films.resolve("Related.dat"), "existing related film");
        write(films.resolve("another/Main.dat"), "same basename in another folder");

        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, pack.filmEntries()))
        {
            assertEquals(new FilmPackImportTarget.Result(1, 1), target(existing).install(storage, staged));
        }

        assertEquals("existing related film", Files.readString(films.resolve("Related.dat")));
        assertEquals("same basename in another folder", Files.readString(films.resolve("another/Main.dat")));
        var main = report.films().stream().filter(film -> film.entry().name().equals("Main")).findFirst().orElseThrow();
        this.checkFilm(existing, main);
        Path image = Path.of("textures/image.png");
        assertEquals(-1, Files.mismatch(this.temp.resolve("assets").resolve(image),
            existing.resolve(FilmPackWorld.ASSETS_PATH).resolve(image)));
    }

    @Test
    void skipsAllExistingFilmsWithoutInstallingResourcesOrMarker() throws Exception
    {
        Path source = Files.createDirectory(this.temp.resolve("source"));
        Path archive = this.writePack("duplicates", this.scan(source, true), null);
        var pack = FilmPackImport.inspectArchive(archive).film();
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        Path existing = this.world(storage.getSavesDirectory().resolve("Existing"));
        Path films = existing.resolve(FilmPackWorld.FILMS_PATH);
        write(films.resolve("Main.dat"), "existing main film");
        write(films.resolve("Related.dat"), "existing related film");
        write(existing.resolve(STRUCTURE), "different structure");

        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, pack.filmEntries()))
        {
            assertEquals(new FilmPackImportTarget.Result(0, 2), target(existing).install(storage, staged));
        }

        assertEquals("existing main film", Files.readString(films.resolve("Main.dat")));
        assertEquals("existing related film", Files.readString(films.resolve("Related.dat")));
        assertEquals("different structure", Files.readString(existing.resolve(STRUCTURE)));
        assertFalse(Files.exists(existing.resolve(FilmPackWorld.ASSETS_PATH)));
        assertFalse(Files.exists(existing.resolve(FilmPackWorld.ID_PATH)));
    }

    @Test
    void installsOnlyCheckedFilmsAndIgnoresUncheckedFilmTargets() throws Exception
    {
        Path source = Files.createDirectory(this.temp.resolve("source"));
        FilmPackScan.Report report = this.scan(source, true);
        Path archive = this.writePack("checked", report, null);
        var pack = FilmPackImport.inspectArchive(archive).film();
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        Path existing = this.world(storage.getSavesDirectory().resolve("Existing"));
        String selected = pack.manifest().selected().get(0);
        Path unchecked = existing.resolve(FilmPackWorld.FILMS_PATH + "Related.dat");
        Files.createDirectories(unchecked);

        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, Set.of(selected)))
        {
            assertFalse(Files.exists(staged.world().resolve(FilmPackWorld.FILMS_PATH + "Related.dat")));
            assertEquals(new FilmPackImportTarget.Result(1, 0), target(existing).install(storage, staged));
        }
        this.checkFilm(existing, report.films().get(0));
        assertTrue(Files.isDirectory(unchecked));
        assertEquals(-1, Files.mismatch(source.resolve(STRUCTURE), existing.resolve(STRUCTURE)));

        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, Set.of(selected)))
        {
            assertEquals(new FilmPackImportTarget.Result(0, 1), target(existing).install(storage, staged));
        }
        assertThrows(IOException.class, () -> FilmPackImport.stageFilms(archive, pack, storage, Set.of()));
    }

    @Test
    void boundPackageRestoresOnlyReferencedStructuresToExistingSave() throws Exception
    {
        BoundPack fixture = this.boundPack();
        var pack = FilmPackImport.inspectArchive(fixture.archive()).film();
        assertTrue(pack.entries().containsKey(fixture.snapshot().prefix() + STRUCTURE));
        assertFalse(pack.entries().containsKey(FilmPackManifest.STRUCTURES_PATH + STRUCTURE));
        assertFalse(pack.entries().containsKey(fixture.snapshot().prefix() + "voxy/cache.bin"));

        var storage = LevelStorage.create(this.temp.resolve("saves"));
        Path existing = this.world(storage.getSavesDirectory().resolve("Existing"));
        write(existing.resolve("region/r.0.0.mca"), "local terrain");
        try (var staged = FilmPackImport.stageFilms(fixture.archive(), pack, storage, pack.filmEntries()))
        {
            target(existing).install(storage, staged);
        }
        this.checkRestore(existing, fixture.report());
        assertNotEquals(fixture.snapshot().binding().id(), FilmPackWorld.readId(existing.resolve(FilmPackWorld.ID_PATH)));
        assertFalse(Files.exists(existing.resolve(OTHER_STRUCTURE)));
        assertEquals("local terrain", Files.readString(existing.resolve("region/r.0.0.mca")));
    }

    @Test
    void boundPackageRestoresTheFullSnapshotToNewSave() throws Exception
    {
        assumeTrue(FilmPackWorldVersion.currentDataVersion() <= MINECRAFT_1_20_4_DATA_VERSION,
            "Newer level summaries need the Minecraft runtime registry bootstrap");
        BoundPack fixture = this.boundPack();
        var pack = FilmPackImport.inspectArchive(fixture.archive()).film();
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        try (var staged = FilmPackImport.stage(fixture.archive(), pack, storage, pack.filmEntries()))
        {
            Path imported = staged.publish();
            this.checkRestore(imported, fixture.report());
            assertEquals(fixture.snapshot().binding().id(), FilmPackWorld.readId(imported.resolve(FilmPackWorld.ID_PATH)));
            assertEquals("unreferenced", Files.readString(imported.resolve(OTHER_STRUCTURE)));
            assertEquals("source terrain", Files.readString(imported.resolve("region/r.0.0.mca")));
        }
    }

    @Test
    void boundPackageCanRestoreTheSnapshotWithOnlyACheckedRelatedFilm() throws Exception
    {
        assumeTrue(FilmPackWorldVersion.currentDataVersion() <= MINECRAFT_1_20_4_DATA_VERSION,
            "Newer level summaries need the Minecraft runtime registry bootstrap");
        BoundPack fixture = this.boundPack();
        var pack = FilmPackImport.inspectArchive(fixture.archive()).film();
        String related = pack.filmEntries().stream().filter(entry -> !pack.manifest().selected().contains(entry)).findFirst().orElseThrow();
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        try (var staged = FilmPackImport.stage(fixture.archive(), pack, storage, Set.of(related)))
        {
            Path imported = staged.publish();
            assertFalse(Files.exists(imported.resolve(FilmPackWorld.FILMS_PATH + "Main.dat")));
            this.checkFilm(imported, fixture.report().films().get(1));
            assertEquals(fixture.snapshot().binding().id(), FilmPackWorld.readId(imported.resolve(FilmPackWorld.ID_PATH)));
            assertEquals("unreferenced", Files.readString(imported.resolve(OTHER_STRUCTURE)));
            assertEquals("source terrain", Files.readString(imported.resolve("region/r.0.0.mca")));
        }
    }

    private BoundPack boundPack() throws Exception
    {
        Path source = this.world(this.temp.resolve("Source"));
        write(source.resolve(OTHER_STRUCTURE), "unreferenced");
        write(source.resolve("region/r.0.0.mca"), "source terrain");
        write(source.resolve("voxy/cache.bin"), "voxy");
        FilmPackScan.Report report = this.scan(source, true);
        var world = new FilmPackWorld(source, "Source");
        var snapshot = world.snapshot(new FilmPackWorld.Level("Source", FilmPackWorldVersion.currentDataVersion()), world.levelStamp());
        return new BoundPack(this.writePack("bound", report, snapshot), report, snapshot);
    }

    private record BoundPack(Path archive, FilmPackScan.Report report, FilmPackWorld.Snapshot snapshot) {}

    @Test
    void rejectsDifferentStructureWithoutInstallingFilmsAssetsOrMarker() throws Exception
    {
        Path source = Files.createDirectory(this.temp.resolve("source"));
        Path archive = this.writePack("conflict", this.scan(source, true), null);
        var pack = FilmPackImport.inspectArchive(archive).film();
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        Path existing = this.world(storage.getSavesDirectory().resolve("Existing"));
        write(existing.resolve(STRUCTURE), "different NBT");
        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, pack.filmEntries()))
        {
            assertEquals("path_conflict", assertThrows(FilmPackScan.Problem.class,
                () -> target(existing).install(storage, staged)).reason);
        }
        assertEquals("different NBT", Files.readString(existing.resolve(STRUCTURE)));
        assertFalse(Files.exists(existing.resolve(FilmPackWorld.ID_PATH)));
        assertFalse(Files.exists(existing.resolve(FilmPackWorld.ASSETS_PATH)));
        assertFalse(Files.exists(existing.resolve(FilmPackWorld.FILMS_PATH)));
    }

    @Test
    void readsVersionOneAndRejectsUnsafeStructureIds() throws Exception
    {
        Path source = Files.createDirectory(this.temp.resolve("source"));
        FilmPackScan.Report report = this.scan(source, false);
        Path archive = this.writePack("legacy", report, null);
        var pack = FilmPackImport.inspectArchive(archive).film();
        assertTrue(report.worldStructures().isEmpty());
        byte[] manifest = new FilmPackManifest("test", "test", report, null).encode();
        assertEquals(1, JsonParser.parseString(new String(manifest, StandardCharsets.UTF_8)).getAsJsonObject().get("version").getAsInt());
        var storage = LevelStorage.create(this.temp.resolve("saves"));
        Path destination = this.world(storage.getSavesDirectory().resolve("Existing"));
        try (var staged = FilmPackImport.stageFilms(archive, pack, storage, pack.filmEntries()))
        {
            target(destination).install(storage, staged);
        }
        this.checkRestore(destination, report);
        assertFalse(Files.exists(destination.resolve(STRUCTURE)));
        assertThrows(IOException.class, () -> FilmPackStructures.generatedPath("minecraft:../tower"));
        assertThrows(IOException.class, () -> FilmPackStructures.generatedPath("wrong/namespace:tower"));
        assertThrows(IOException.class, () -> FilmPackStructures.asset("assets:../tower"));
    }

    private FilmPackScan.Report scan(Path source, boolean structures) throws Exception
    {
        Path assets = this.temp.resolve("assets");
        for (String file : ASSETS) write(assets.resolve(file), "fixture bytes for " + file);
        if (structures) write(source.resolve(STRUCTURE), "structure NBT bytes");

        MapType main = DataToString.fromString("""
            {
              "camera": [
                {"type": "bbs:image", "texture": "assets:textures/image.png"},
                {"type": "bbs:video", "audio": "assets:videos/trailer.mp4"},
                {"type": "bbs:video", "audio": "assets:audio/trailer.ogg"},
                {"type": "bbs:film", "film": "Related", "world": ""}
              ],
              "replays": [
                {"form": {"id": "bbs:billboard", "texture": "assets:textures/replay.png"}},
                {"form": {"id": "bbs:video", "video": "https://example.invalid/video.mp4"}},
                {"form": {"id": "bbs:structure", "structure": "assets:demo/arch"}},
                {"form": {"id": "bbs:structure", "structure": "minecraft:missing"}}
              ]
            }
            """).asMap();
        MapType related = DataToString.fromString("""
            {
              "replays": [
                {"form": {"id": "bbs:video", "video": "assets:videos/replay.mp4"}},
                {"form": {"id": "bbs:structure", "structure": "stage/tower"}},
                {"form": {"id": "bbs:structure", "structure": "minecraft:stage/tower"}}
              ]
            }
            """).asMap();
        Map<String, MapType> films = Map.of("Main", main, "Related", related);
        var provider = new FileAssetProvider(assets);
        return new FilmPackScan(provider, source.getFileName().toString(), source.resolve("generated")).scan(List.of("Main"),
            new FilmPackScan.Source()
            {
                @Override
                public MapType load(String name)
                {
                    return films.get(name);
                }

                @Override
                public void progress(int finished, int known)
                {}
            });
    }

    private Path writePack(String name, FilmPackScan.Report report, FilmPackWorld.Snapshot snapshot) throws Exception
    {
        return FilmPackArchive.write(this.temp.resolve(name + ".zip"), report, snapshot, false, null, "test", "test", () -> {}).films();
    }

    private void checkRestore(Path world, FilmPackScan.Report report) throws IOException
    {
        for (String asset : ASSETS)
        {
            assertEquals(-1, Files.mismatch(this.temp.resolve("assets").resolve(asset), world.resolve(FilmPackWorld.ASSETS_PATH + asset)));
        }
        for (var structure : report.worldStructures().entrySet())
        {
            assertEquals(-1, Files.mismatch(structure.getValue().path(), world.resolve(structure.getKey())));
        }
        for (var film : report.films())
        {
            this.checkFilm(world, film);
        }
    }

    private void checkFilm(Path world, FilmPackScan.Film film) throws IOException
    {
        Path path = world.resolve(FilmPackWorld.FILMS_PATH + film.entry().name() + ".dat");
        try (var input = new GZIPInputStream(Files.newInputStream(path)))
        {
            assertEquals(DataToString.toString(film.data()), DataToString.toString(DataStorage.readFromStream(input)));
        }
    }

    private Path world(Path folder) throws IOException
    {
        Path root = Files.createDirectories(folder).toRealPath();
        NbtCompound version = new NbtCompound();
        int dataVersion = FilmPackWorldVersion.currentDataVersion();
        version.putInt("Id", dataVersion);
        version.putString("Name", "test");
        version.putString("Series", "main");
        NbtCompound data = new NbtCompound();
        data.put("Version", version);
        data.putInt("DataVersion", dataVersion);
        data.putInt("version", 19133);
        data.putString("LevelName", root.getFileName().toString());
        NbtCompound level = new NbtCompound();
        level.put("Data", data);
        try (var output = Files.newOutputStream(root.resolve(FilmPackWorld.LEVEL)))
        {
            NbtIo.writeCompressed(level, output);
        }
        return root;
    }

    private static FilmPackImportTarget target(Path world) throws IOException
    {
        String name = world.getFileName().toString();
        return new FilmPackImportTarget(name, name, FilmPackScan.Stamp.read(world.resolve(FilmPackWorld.LEVEL)), null);
    }

    private static void write(Path file, String text) throws IOException
    {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private static final class FileAssetProvider extends AssetProvider implements FilmPackAssetProviderAccessor
    {
        private final ExternalAssetsSourcePack pack;

        FileAssetProvider(Path assets)
        {
            this.pack = new ExternalAssetsSourcePack("assets", assets.toFile());
            this.register(this.pack);
        }

        @Override
        public Map<String, List<ISourcePack>> bbspp$getSourcePacks()
        {
            return Map.of("assets", List.of(this.pack));
        }
    }
}
