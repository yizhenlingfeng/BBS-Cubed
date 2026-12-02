package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.BbsModelPackAccess;
import gbeic.bbsplusplus.client.modelpack.ModelPackArchive;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import mchorse.bbs_mod.data.storage.DataStorage;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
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
    enum Kind { FILM, MODEL, FILE, EXTERNAL, MISSING }

    record Entry(Kind kind, String name, long bytes, String reason) {}
    record Use(Entry entry, String location) {}
    record Film(Entry entry, boolean selected, List<Use> uses) {}

    record Report(List<Film> films, Map<Entry, Set<Entry>> modelFiles, Set<Entry> files, long bytes)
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

    private static final Set<String> EXTERNAL_SOURCES = Set.of("http", "https", "color", "skin", "skins", "minecraft");
    private final AssetProvider provider;
    private final String world;
    private final Map<String, Entry> filmEntries = new LinkedHashMap<>();
    private final Map<String, Entry> models = new HashMap<>();
    private final Map<Link, Entry> assets = new HashMap<>();
    private final Map<Path, Entry> files = new LinkedHashMap<>();
    private final Map<Entry, Set<Entry>> modelFiles = new LinkedHashMap<>();

    FilmPackScan(AssetProvider provider, String world)
    {
        this.provider = provider;
        this.world = world;
    }

    Report scan(List<String> selection, Source source) throws IOException, InterruptedException
    {
        Set<String> selected = new LinkedHashSet<>(selection);
        Set<String> known = new LinkedHashSet<>(selected);
        ArrayDeque<String> pending = new ArrayDeque<>(selected);
        Map<String, List<FilmPackReferences.Reference>> films = new LinkedHashMap<>();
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
                this.filmEntries.put(path, new Entry(Kind.FILM, path, filmBytes(data), ""));
                List<FilmPackReferences.Reference> refs = FilmPackReferences.read(data);
                films.put(path, refs);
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
            List<Use> uses = new ArrayList<>();
            for (FilmPackReferences.Reference ref : film.getValue())
            {
                if (Thread.interrupted())
                {
                    throw new InterruptedException();
                }
                uses.add(new Use(this.resolve(ref), ref.location()));
            }
            result.add(new Film(this.filmEntries.get(film.getKey()), selected.contains(film.getKey()), List.copyOf(uses)));
        }
        long bytes = result.stream().mapToLong(film -> film.entry().bytes()).sum()
            + this.files.values().stream().mapToLong(Entry::bytes).sum();
        return new Report(List.copyOf(result), this.modelFiles, new LinkedHashSet<>(this.files.values()), bytes);
    }

    private Entry resolve(FilmPackReferences.Reference ref)
    {
        return switch (ref.kind())
        {
            case FILM -> this.inWorld(ref.world()) ? this.filmEntries.get(ref.name())
                : issue(Kind.EXTERNAL, ref.world() + " / " + ref.name(), "other_world");
            case MODEL -> this.models.computeIfAbsent(ref.name(), this::scanModel);
            case ASSET -> this.assets.computeIfAbsent(ref.link(), this::scanAsset);
            case REGISTRY -> issue(Kind.EXTERNAL, ref.name(), "registry");
            case INVALID -> issue(Kind.MISSING, ref.name(), "unresolved");
        };
    }

    private boolean inWorld(String scope)
    {
        return scope.isEmpty() || scope.equals(this.world);
    }

    private Entry scanModel(String key)
    {
        try
        {
            ModelPackPaths.relative(key);
            Path root = BbsModelPackAccess.modelFolder(key);
            if (root == null || !Files.exists(root, LinkOption.NOFOLLOW_LINKS))
            {
                return issue(Kind.MISSING, key, "model_missing");
            }
            ModelPackArchive.Export export = ModelPackArchive.scan(Map.of(key, root), List.of(), null,
                BbsModelPackAccess::isModelResource);
            String prefix = MODELS_PATH + key + "/";
            List<ModelPackArchive.FileEntry> fileEntries = export.files().stream().filter(file -> !file.directory())
                .sorted(java.util.Comparator.comparing(ModelPackArchive.FileEntry::name)).toList();
            Map<String, Entry> included = new LinkedHashMap<>();
            for (ModelPackArchive.FileEntry file : fileEntries)
            {
                Path path = root.resolve(file.name().substring(prefix.length())).toAbsolutePath().normalize();
                included.put(file.name(), this.file(path, file.name().substring(MODELS_PATH.length()), file.size()));
            }
            for (var model : export.manifest().entries())
            {
                String modelPrefix = MODELS_PATH + model.modelKey() + "/";
                Set<Entry> children = this.modelFiles.computeIfAbsent(model(model.modelKey()), ignored -> new LinkedHashSet<>());
                included.forEach((path, file) ->
                {
                    if (path.startsWith(modelPrefix))
                    {
                        children.add(file);
                    }
                });
            }
            return model(key);
        }
        catch (IOException | RuntimeException exception)
        {
            return issue(Kind.MISSING, key, "model_unreadable");
        }
    }

    private Entry scanAsset(Link link)
    {
        if (EXTERNAL_SOURCES.contains(link.source))
        {
            return issue(Kind.EXTERNAL, link.toString(), "external_source");
        }
        try
        {
            ModelPackPaths.relative(link.source);
            ModelPackPaths.relative(link.path);
            File local = this.provider.getFile(link);
            if (local != null)
            {
                Path path = local.toPath().toAbsolutePath().normalize();
                BasicFileAttributes attributes = attributes(path);
                if (attributes != null)
                {
                    return this.file(path, link.toString(), attributes.size());
                }
                if (Files.exists(path, LinkOption.NOFOLLOW_LINKS))
                {
                    return issue(Kind.MISSING, link.toString(), "asset_unreadable");
                }
            }
            return this.provider.hasAsset(link) ? issue(Kind.EXTERNAL, link.toString(), "bundled")
                : issue(Kind.MISSING, link.toString(), "asset_missing");
        }
        catch (IOException | RuntimeException exception)
        {
            return issue(Kind.MISSING, link.toString(), "asset_unreadable");
        }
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

    private Entry file(Path path, String name, long bytes)
    {
        return this.files.computeIfAbsent(path, ignored -> new Entry(Kind.FILE, name, bytes, ""));
    }

    private static Entry issue(Kind kind, String name, String reason)
    {
        return new Entry(kind, name, 0, reason);
    }

    private static Entry model(String name)
    {
        return new Entry(Kind.MODEL, name, 0, "");
    }

    private static long filmBytes(MapType data) throws IOException
    {
        CountingOutput output = new CountingOutput();
        try (GZIPOutputStream stream = new GZIPOutputStream(output))
        {
            DataStorage.writeToStream(stream, data);
        }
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
