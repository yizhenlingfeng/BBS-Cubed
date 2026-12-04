package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.BbsModelPackAccess;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import gbeic.bbsplusplus.client.particlepack.ParticlePackFiles;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.migration.SaveVersion;
import mchorse.bbs_mod.data.storage.DataStorage;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

import static gbeic.bbsplusplus.client.modelpack.ModelPackManifest.MODELS_PATH;

final class FilmPackScan
{
    enum Kind { FILM, MODEL, PARTICLE, FILE, WORLD_STRUCTURE, EXTERNAL, MISSING }

    record Entry(Kind kind, String name, long bytes, String reason, FilmPackAssets.Plugin plugin) {}
    record Use(Entry entry, String location) {}
    record Film(Entry entry, boolean selected, List<Use> uses, MapType data, FilmPackContents contents) {}

    record Stamp(long size, FileTime modified, Object key)
    {
        static Stamp read(Path file) throws IOException
        {
            BasicFileAttributes attributes = FilmPackScan.attributes(file);
            return attributes == null ? null : new Stamp(attributes.size(), attributes.lastModifiedTime(), attributes.fileKey());
        }
    }

    record AssetFile(Path path, Stamp stamp, Link link) {}
    record WorldStructure(String id, Path path, Stamp stamp) {}

    record Report(List<Film> films, Map<Entry, Set<Entry>> modelFiles, Map<String, AssetFile> assetFiles,
        Map<String, WorldStructure> worldStructures, Set<String> localModels, List<String> particles, long bytes)
    {
        int selected()
        {
            return (int) this.films.stream().filter(Film::selected).count();
        }
    }

    interface Source
    {
        MapType load(String path) throws IOException, InterruptedException;

        void progress(int finished, int known);
    }

    static final class Problem extends IOException
    {
        final String reason;

        Problem(String reason, String detail)
        {
            super(detail);
            this.reason = reason;
        }
    }

    private static final int MAX_CONFIG_BYTES = 8 << 20;
    private final AssetProvider provider;
    private final FilmPackAssets sourcePacks;
    private final String world;
    private final Path generated;
    private final Map<String, Entry> filmEntries = new LinkedHashMap<>();
    private final Map<String, Entry> models = new HashMap<>();
    private final Map<String, Entry> particles = new LinkedHashMap<>();
    private final Map<Link, Entry> assets = new HashMap<>();
    private final Map<String, AssetFile> files = new LinkedHashMap<>();
    private final Map<String, Entry> structures = new HashMap<>();
    private final Map<String, WorldStructure> worldStructures = new LinkedHashMap<>();
    private final Map<Entry, Set<Entry>> modelFiles = new LinkedHashMap<>();
    private final Set<String> localModels = new LinkedHashSet<>();

    FilmPackScan(AssetProvider provider, String world, Path generated)
    {
        this.provider = provider;
        this.sourcePacks = new FilmPackAssets(provider);
        this.world = world;
        this.generated = generated;
    }

    Report scan(List<String> selection, Source source) throws IOException, InterruptedException
    {
        Set<String> selected = new LinkedHashSet<>(selection);
        Set<String> known = new LinkedHashSet<>(selected);
        ArrayDeque<String> pending = new ArrayDeque<>(selected);
        Map<String, MapType> films = new LinkedHashMap<>();
        Map<String, List<FilmPackReferences.Reference>> references = new LinkedHashMap<>();
        source.progress(0, known.size());
        while (!pending.isEmpty())
        {
            if (Thread.interrupted())
            {
                throw new InterruptedException();
            }
            String path = pending.removeFirst();
            MapType data;
            try
            {
                ModelPackPaths.relative(path + ".dat");
                data = source.load(path);
            }
            catch (Problem problem)
            {
                throw problem;
            }
            catch (IOException exception)
            {
                data = null;
            }
            if (data == null)
            {
                if (selected.contains(path))
                {
                    throw new Problem("film_unreadable", path);
                }
                this.filmEntries.put(path, issue(Kind.MISSING, path, "film_unreadable"));
            }
            else
            {
                data = data.copy().asMap();
                SaveVersion.stamp(data);
                films.put(path, data);
                this.filmEntries.put(path, new Entry(Kind.FILM, path, filmBytes(data), "", null));
                List<FilmPackReferences.Reference> refs = FilmPackReferences.read(data);
                references.put(path, refs);
                for (FilmPackReferences.Reference ref : refs)
                {
                    if (ref.kind() == FilmPackReferences.Kind.FILM && this.inWorld(ref.world()) && known.add(ref.name()))
                    {
                        pending.addLast(ref.name());
                    }
                }
            }
            source.progress(this.filmEntries.size(), known.size());
        }

        List<Film> result = new ArrayList<>();
        for (var film : films.entrySet())
        {
            String path = film.getKey();
            List<Use> uses = new ArrayList<>();
            for (FilmPackReferences.Reference ref : references.get(path))
            {
                if (Thread.interrupted())
                {
                    throw new InterruptedException();
                }
                uses.add(new Use(this.resolve(ref), ref.location()));
            }
            result.add(new Film(this.filmEntries.get(path), selected.contains(path), List.copyOf(uses),
                film.getValue(), FilmPackContents.read(film.getValue())));
        }
        long bytes = result.stream().mapToLong(film -> film.entry().bytes()).sum()
            + this.files.values().stream().mapToLong(file -> file.stamp().size()).sum()
            + this.worldStructures.values().stream().mapToLong(file -> file.stamp().size()).sum();
        List<String> exportableParticles = this.particles.values().stream()
            .filter(entry -> entry.kind() == Kind.PARTICLE).map(Entry::name).toList();
        return new Report(List.copyOf(result), Collections.unmodifiableMap(this.modelFiles),
            Collections.unmodifiableMap(this.files), Collections.unmodifiableMap(this.worldStructures),
            Collections.unmodifiableSet(this.localModels), exportableParticles, bytes);
    }

    private Entry resolve(FilmPackReferences.Reference ref)
    {
        return switch (ref.kind())
        {
            case FILM -> this.inWorld(ref.world()) ? this.filmEntries.get(ref.name())
                : issue(Kind.EXTERNAL, ref.world() + " / " + ref.name(), "other_world");
            case MODEL -> this.models.computeIfAbsent(ref.name(), this::scanModel);
            case PARTICLE -> this.particles.computeIfAbsent(ref.name(), FilmPackScan::scanParticle);
            case ASSET -> this.assets.computeIfAbsent(ref.link(), this::scanAsset);
            case STRUCTURE -> this.structures.computeIfAbsent(ref.name(), this::scanStructure);
            case REGISTRY -> new Entry(Kind.EXTERNAL, ref.name(), 0, "registry", this.sourcePacks.registryOwner(ref.name()));
            case INVALID -> issue(Kind.MISSING, ref.name(), "unresolved");
        };
    }

    private boolean inWorld(String scope)
    {
        return scope.isEmpty() || scope.equals(this.world);
    }

    private static Entry scanParticle(String key)
    {
        try
        {
            ParticlePackFiles.checkParticle(key);
            return new Entry(Kind.PARTICLE, key, 0, "particle", null);
        }
        catch (FileNotFoundException | NoSuchFileException exception)
        {
            return issue(Kind.MISSING, key, "particle_missing");
        }
        catch (IOException | RuntimeException exception)
        {
            return issue(Kind.MISSING, key, "particle_unreadable");
        }
    }

    private Entry scanModel(String key)
    {
        try
        {
            String prefix = "models/" + key + "/";
            List<Link> links = this.sourcePacks.modelLinks(key);
            List<Link> geometry = links.stream().filter(link -> link.path.substring(prefix.length()).indexOf('/') < 0
                && geometry(link.path)).toList();
            if (geometry.isEmpty())
            {
                return issue(Kind.MISSING, key, "model_missing");
            }
            List<Entry> geometryEntries = geometry.stream().map(link -> this.assets.computeIfAbsent(link, this::scanAsset)).toList();
            boolean local = geometryEntries.stream().anyMatch(entry -> entry.kind() == Kind.FILE);
            boolean readable = geometryEntries.stream().anyMatch(entry -> entry.kind() == Kind.FILE || entry.kind() == Kind.EXTERNAL);
            if (!readable)
            {
                return issue(Kind.MISSING, key, "model_unreadable");
            }
            FilmPackAssets.Plugin plugin = local ? null : geometryEntries.stream().map(Entry::plugin).filter(java.util.Objects::nonNull)
                .findFirst().orElse(null);
            Entry model = new Entry(Kind.MODEL, key, 0, "", plugin);
            Set<Entry> children = new LinkedHashSet<>();
            for (Link link : links)
            {
                Entry entry = this.assets.computeIfAbsent(link, this::scanAsset);
                children.add(entry);
                if (link.path.endsWith("/config.json") && entry.kind() != Kind.MISSING)
                {
                    this.scanConfig(link, children);
                }
            }
            this.modelFiles.put(model, Collections.unmodifiableSet(children));
            if (local)
            {
                this.localModels.add(key);
            }
            return model;
        }
        catch (IOException | RuntimeException exception)
        {
            return issue(Kind.MISSING, key, "model_unreadable");
        }
    }

    static boolean geometry(String path)
    {
        return BbsModelPackAccess.isModelResource(path) && !path.endsWith("/config.json") && !path.endsWith(".animation.json");
    }

    private void scanConfig(Link link, Set<Entry> children)
    {
        try (InputStream input = this.provider.getAsset(link))
        {
            byte[] data = input.readNBytes(MAX_CONFIG_BYTES + 1);
            if (data.length > MAX_CONFIG_BYTES || !(DataToString.fromString(new String(data, StandardCharsets.UTF_8)) instanceof MapType map))
            {
                children.add(issue(Kind.MISSING, link.toString(), "config_unreadable"));
                return;
            }
            for (FilmPackReferences.Reference ref : FilmPackReferences.read(map, link.toString()))
            {
                if (ref.kind() != FilmPackReferences.Kind.MODEL && ref.kind() != FilmPackReferences.Kind.FILM)
                {
                    children.add(this.resolve(ref));
                }
            }
        }
        catch (IOException | RuntimeException exception)
        {
            children.add(issue(Kind.MISSING, link.toString(), "config_unreadable"));
        }
    }

    private Entry scanAsset(Link link)
    {
        try
        {
            FilmPackAssets.Asset asset = this.sourcePacks.find(link);
            if (asset.file() == null)
            {
                Kind kind = asset.reason().equals("asset_missing") ? Kind.MISSING : Kind.EXTERNAL;
                return new Entry(kind, link.toString(), 0, asset.reason(), asset.plugin());
            }
            Stamp stamp = Stamp.read(asset.file());
            if (stamp == null)
            {
                return issue(Kind.MISSING, link.toString(), "asset_unreadable");
            }
            String name = assetPath(link);
            this.files.putIfAbsent(ModelPackPaths.relative(name), new AssetFile(asset.file(), stamp, link));
            return new Entry(Kind.FILE, link.toString(), stamp.size(), "", null);
        }
        catch (IOException | RuntimeException exception)
        {
            return issue(Kind.MISSING, link.toString(), "asset_unreadable");
        }
    }

    private Entry scanStructure(String id)
    {
        try
        {
            Link asset = FilmPackStructures.asset(id);
            if (asset != null)
            {
                return this.assets.computeIfAbsent(asset, this::scanAsset);
            }

            String target = FilmPackStructures.generatedPath(id);
            if (this.generated == null)
            {
                return issue(Kind.EXTERNAL, id, "structure_world_unavailable");
            }

            WorldStructure structure = this.worldStructures.get(target);
            if (structure == null)
            {
                Path path = this.generated.resolve(target.substring(FilmPackStructures.GENERATED.length()));
                Stamp stamp = Stamp.read(path);
                if (stamp == null)
                {
                    return issue(Kind.MISSING, id, "structure_missing");
                }
                structure = new WorldStructure(id, path, stamp);
                this.worldStructures.put(target, structure);
            }

            return new Entry(Kind.WORLD_STRUCTURE, id, structure.stamp().size(), "", null);
        }
        catch (IOException | RuntimeException exception)
        {
            return issue(Kind.MISSING, id, "structure_unreadable");
        }
    }

    static String assetPath(Link link)
    {
        return Link.isAssets(link) && link.path.startsWith("models/")
            ? MODELS_PATH + link.path.substring("models/".length()) : FilmPackManifest.ASSETS_PATH + link.source + "/" + link.path;
    }

    static BasicFileAttributes attributes(Path file) throws IOException
    {
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS))
        {
            return null;
        }
        BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isRegularFile() || !Files.isReadable(file))
        {
            return null;
        }
        for (Path folder = file.getParent(); folder != null; folder = folder.getParent())
        {
            if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS))
            {
                return null;
            }
        }
        return attributes;
    }

    private static Entry issue(Kind kind, String name, String reason)
    {
        return new Entry(kind, name, 0, reason, null);
    }

    static void writeFilm(OutputStream output, MapType data) throws IOException
    {
        try (GZIPOutputStream stream = new GZIPOutputStream(output))
        {
            DataStorage.writeToStream(stream, data);
        }
    }

    private static long filmBytes(MapType data) throws IOException
    {
        CountingOutput output = new CountingOutput();
        writeFilm(output, data);
        return output.bytes;
    }

    private static final class CountingOutput extends OutputStream
    {
        long bytes;

        @Override
        public void write(int value)
        {
            this.bytes++;
        }

        @Override
        public void write(byte[] buffer, int offset, int length)
        {
            this.bytes += length;
        }
    }
}
