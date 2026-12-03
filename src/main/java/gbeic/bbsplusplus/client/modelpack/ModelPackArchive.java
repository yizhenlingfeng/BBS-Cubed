package gbeic.bbsplusplus.client.modelpack;

import com.google.gson.JsonPrimitive;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.zip.CRC32;

import static gbeic.bbsplusplus.client.modelpack.ModelPackException.Code.*;
import static gbeic.bbsplusplus.client.modelpack.ModelPackManifest.MANIFEST_PATH;
import static gbeic.bbsplusplus.client.modelpack.ModelPackManifest.MODELS_PATH;

public final class ModelPackArchive
{
    private static final int MAX_ENTRIES = 20_000;
    private static final long MAX_MANIFEST = 8L << 20;
    private static final long MAX_FILE = 512L << 20;
    private static final long MAX_TOTAL = 2L << 30;
    private static final long MAX_ARCHIVE = MAX_TOTAL + (32L << 20);
    private static final String MODELS_DIRECTORY = "content/models";

    public record FileEntry(String name, boolean directory, long size) {}

    public record Inspection(ModelPackManifest manifest, List<FileEntry> files, String fingerprint)
    {
        public Inspection
        {
            files = List.copyOf(files);
        }
    }

    private record Source(Path path, FileEntry entry) {}

    public static final class Export
    {
        private final ModelPackManifest manifest;
        private final List<Source> sources;
        private final List<FileEntry> files;

        private Export(ModelPackManifest manifest, Collection<Source> sources)
        {
            this.manifest = manifest;
            this.sources = List.copyOf(sources);
            this.files = sources.stream().map(Source::entry).toList();
        }

        public ModelPackManifest manifest()
        {
            return this.manifest;
        }

        public List<FileEntry> files()
        {
            return this.files;
        }
    }

    private ModelPackArchive()
    {}

    public static Export scan(Map<String, Path> selected, List<ModelPackManifest.Category> categories,
        String bbsVersion, Predicate<String> modelResource) throws IOException
    {
        return scan(selected, List.of(), categories, bbsVersion, modelResource);
    }

    static Export scan(Map<String, Path> selected, List<ModelPackManifest.Model> builtIns,
        List<ModelPackManifest.Category> categories, String bbsVersion, Predicate<String> modelResource) throws IOException
    {
        Set<String> referenceRoots = new LinkedHashSet<>();
        builtIns.forEach(model -> referenceRoots.add(MODELS_PATH + model.modelKey()));
        Map<String, Source> sources = new LinkedHashMap<>();
        Layout layout = new Layout();
        for (Map.Entry<String, Path> model : selected.entrySet())
        {
            String key = ModelPackPaths.relative(model.getKey());
            Path root = model.getValue().toAbsolutePath().normalize();
            for (Path path = root; path != null; path = path.getParent())
            {
                BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (!attributes.isDirectory() || attributes.isSymbolicLink() || attributes.isOther())
                {
                    throw new ModelPackException(INVALID_PATH, path.toString());
                }
            }

            Source existing = sources.get(MODELS_PATH + key);
            if (existing != null && existing.path.equals(root))
            {
                continue;
            }
            Files.walkFileTree(root, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attributes) throws IOException
                {
                    if (referenceRoots.contains(archiveName(path)))
                    {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    if (attributes.isOther() || attributes.isSymbolicLink())
                    {
                        throw new ModelPackException(INVALID_PATH, path.toString());
                    }
                    add(path, true, 0);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) throws IOException
                {
                    if (!attributes.isRegularFile() || attributes.isSymbolicLink())
                    {
                        throw new ModelPackException(INVALID_PATH, path.toString());
                    }
                    add(path, false, attributes.size());
                    return FileVisitResult.CONTINUE;
                }

                private String archiveName(Path path)
                {
                    String suffix = root.relativize(path).toString().replace(path.getFileSystem().getSeparator(), "/");
                    return MODELS_PATH + key + (suffix.isEmpty() ? "" : "/" + suffix);
                }

                private void add(Path path, boolean directory, long size) throws IOException
                {
                    String name = archiveName(path);
                    FileEntry entry = new FileEntry(ModelPackPaths.relative(name), directory, size);
                    Source source = new Source(path, entry);
                    Source before = sources.putIfAbsent(name, source);
                    if (before != null && !before.equals(source))
                    {
                        throw new ModelPackException(INVALID_PATH, name);
                    }
                    if (before == null)
                    {
                        layout.add(entry);
                    }
                }
            });
        }

        return export(selected.keySet(), builtIns, categories, bbsVersion, modelResource, sources.values());
    }

    public static Export scanFiles(Collection<String> selected, Map<String, Path> files, String bbsVersion,
        Predicate<String> modelResource) throws IOException
    {
        Layout layout = new Layout();
        List<Source> sources = new ArrayList<>();
        for (var file : files.entrySet())
        {
            String name = ModelPackPaths.relative(file.getKey());
            Path path = file.getValue();
            BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!name.startsWith(MODELS_PATH) || !attributes.isRegularFile())
            {
                throw new ModelPackException(INVALID_PATH, name);
            }
            FileEntry entry = new FileEntry(name, false, attributes.size());
            layout.add(entry);
            sources.add(new Source(path, entry));
        }
        return export(selected, List.of(), List.of(), bbsVersion, modelResource, sources);
    }

    private static Export export(Collection<String> selected, List<ModelPackManifest.Model> builtIns,
        List<ModelPackManifest.Category> categories, String bbsVersion, Predicate<String> modelResource,
        Collection<Source> sources) throws ModelPackException
    {
        Set<String> keys = new LinkedHashSet<>();
        List<FileEntry> files = sources.stream().map(Source::entry).toList();
        Set<String> discovered = discover(files, modelResource);
        for (String key : selected)
        {
            if (!discovered.contains(key))
            {
                throw new ModelPackException(MODEL_NOT_FOUND, key);
            }
            keys.add(key);
        }
        discovered.stream().sorted().forEach(keys::add);
        List<ModelPackManifest.Model> models = new ArrayList<>(keys.stream().map(ModelPackManifest.Model::new).toList());
        models.addAll(builtIns);
        ModelPackManifest manifest = new ModelPackManifest(bbsVersion, models, categories);
        manifest.validate();
        return new Export(manifest, sources);
    }

    public static void write(Path destination, Export plan, Predicate<String> modelResource) throws IOException
    {
        Path target = destination.toAbsolutePath();
        Path parent = target.getParent();
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
        {
            throw new ModelPackException(TARGET_CONFLICT, target.toString());
        }
        for (Source source : plan.sources)
        {
            if (source.entry.directory() && parent.startsWith(source.path))
            {
                throw new ModelPackException(INVALID_PATH, target.toString());
            }
        }
        Path temporary = Files.createTempFile(parent, ".bbs-model-pack-", ".tmp");
        try
        {
            byte[] manifest = plan.manifest.encode();
            if (manifest.length > MAX_MANIFEST)
            {
                throw new ModelPackException(LIMIT_EXCEEDED, MANIFEST_PATH);
            }
            try (ZipArchiveOutputStream zip = new ZipArchiveOutputStream(temporary.toFile()))
            {
                zip.setEncoding(StandardCharsets.UTF_8.name());
                zip.putArchiveEntry(new ZipArchiveEntry(MANIFEST_PATH));
                zip.write(manifest);
                zip.closeArchiveEntry();
                for (Source source : plan.sources)
                {
                    FileEntry file = source.entry;
                    ZipArchiveEntry entry = new ZipArchiveEntry(file.name + (file.directory ? "/" : ""));
                    entry.setUnixMode(file.directory ? 040755 : 0100644);
                    zip.putArchiveEntry(entry);
                    if (!file.directory)
                    {
                        try (InputStream in = Files.newInputStream(source.path, LinkOption.NOFOLLOW_LINKS))
                        {
                            copy(in, zip, file.size, -1, file.name);
                        }
                    }
                    zip.closeArchiveEntry();
                }
            }
            inspect(temporary, modelResource);
            Files.move(temporary, target);
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }

    static boolean hasModelPackManifest(Path archive)
    {
        try (ZipFile zip = open(archive))
        {
            ZipArchiveEntry entry = zip.getEntry(MANIFEST_PATH);
            if (entry == null || !zip.canReadEntryData(entry))
            {
                return false;
            }

            var format = ModelPackManifest.readRoot(manifestReader(zip, entry)).get("format");
            return format instanceof JsonPrimitive value && value.isString()
                && ModelPackManifest.FORMAT.equals(value.getAsString());
        }
        catch (IOException ignored)
        {
            return false;
        }
    }

    public static Inspection inspect(Path archive, Predicate<String> modelResource) throws IOException
    {
        String before = fingerprint(archive);
        try (ZipFile zip = open(archive))
        {
            Map<String, ZipArchiveEntry> entries = entries(zip);
            ModelPackManifest manifest = ModelPackManifest.read(manifestReader(zip, entries.get(MANIFEST_PATH)));
            List<FileEntry> files = files(entries);
            checkModels(manifest, files, modelResource);
            for (FileEntry file : files)
            {
                if (!file.directory())
                {
                    copy(zip, entries.get(file.name()), OutputStream.nullOutputStream());
                }
            }
            ensureUnchanged(archive, before);
            return new Inspection(manifest, files, before);
        }
    }

    public static void extract(Path archive, Inspection verified, Collection<String> roots, Path stage) throws IOException
    {
        ensureUnchanged(archive, verified.fingerprint());
        if (roots.isEmpty())
        {
            return;
        }
        try (ZipFile zip = open(archive))
        {
            Map<String, ZipArchiveEntry> entries = entries(zip);
            Set<String> selectedRoots = new LinkedHashSet<>();
            for (String key : roots)
            {
                selectedRoots.add(MODELS_PATH + ModelPackPaths.relative(key));
            }
            for (FileEntry file : verified.files())
            {
                if (containingRoot(file.name(), selectedRoots) == null)
                {
                    continue;
                }
                Path target = ModelPackPaths.resolve(stage, file.name().substring(MODELS_PATH.length()));
                if (file.directory())
                {
                    Files.createDirectories(target);
                }
                else
                {
                    Files.createDirectories(target.getParent());
                    try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW))
                    {
                        copy(zip, entries.get(file.name()), out);
                    }
                }
            }
            ensureUnchanged(archive, verified.fingerprint());
        }
    }

    private static ZipFile open(Path path) throws IOException
    {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
        {
            throw new ModelPackException(INVALID_ARCHIVE, path.toString());
        }
        try
        {
            return new ZipFile(path.toFile(), StandardCharsets.UTF_8.name(), false);
        }
        catch (IOException e)
        {
            throw new ModelPackException(INVALID_ARCHIVE, path.toString(), e);
        }
    }

    private static Map<String, ZipArchiveEntry> entries(ZipFile zip) throws IOException
    {
        Map<String, ZipArchiveEntry> entries = new LinkedHashMap<>();
        Layout layout = new Layout();
        var enumeration = zip.getEntries();
        while (enumeration.hasMoreElements())
        {
            ZipArchiveEntry entry = enumeration.nextElement();
            String name = entry.getName();
            boolean directory = entry.isDirectory();
            name = ModelPackPaths.relative(directory ? name.substring(0, name.length() - 1) : name);
            if (!name.equals(new String(entry.getRawName(), StandardCharsets.UTF_8).replaceFirst(directory ? "/$" : "(?!)", ""))
                || name.indexOf('\uFFFD') >= 0)
            {
                throw new ModelPackException(INVALID_PATH, name);
            }
            int mode = entry.getUnixMode() & 0170000;
            if ((mode != 0 && mode != (directory ? 0040000 : 0100000)) || entry.isUnixSymlink()
                || !zip.canReadEntryData(entry) || (directory && entry.getSize() != 0)
                || entry.getCrc() < 0 || entries.putIfAbsent(name, entry) != null)
            {
                throw new ModelPackException(INVALID_ARCHIVE, name);
            }
            layout.add(new FileEntry(name, directory, entry.getSize()));
            if (!(name.equals(MANIFEST_PATH) && !directory) && !name.startsWith(MODELS_PATH)
                && !(directory && Set.of("metadata", "content", MODELS_DIRECTORY).contains(name)))
            {
                throw new ModelPackException(INVALID_ARCHIVE, name);
            }
        }
        return entries;
    }

    private static InputStreamReader manifestReader(ZipFile zip, ZipArchiveEntry entry) throws IOException
    {
        if (entry == null)
        {
            throw new ModelPackException(INVALID_MANIFEST, MANIFEST_PATH);
        }
        if (entry.getSize() < 0 || entry.getSize() > MAX_MANIFEST)
        {
            throw new ModelPackException(LIMIT_EXCEEDED, MANIFEST_PATH);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream((int) entry.getSize());
        copy(zip, entry, bytes);
        var decoder = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
        return new InputStreamReader(new ByteArrayInputStream(bytes.toByteArray()), decoder);
    }

    private static List<FileEntry> files(Map<String, ZipArchiveEntry> entries)
    {
        List<FileEntry> files = new ArrayList<>();
        entries.forEach((name, entry) ->
        {
            if (name.startsWith(MODELS_PATH))
            {
                files.add(new FileEntry(name, entry.isDirectory(), entry.getSize()));
            }
        });
        return files;
    }

    private static Set<String> discover(List<FileEntry> files, Predicate<String> modelResource)
    {
        Set<String> keys = new LinkedHashSet<>();
        for (FileEntry file : files)
        {
            String parent = ModelPackPaths.parent(file.name);
            if (!file.directory && parent.startsWith(MODELS_PATH)
                && modelResource.test(file.name.substring("content/".length())))
            {
                keys.add(parent.substring(MODELS_PATH.length()));
            }
        }
        return keys;
    }

    private static void checkModels(ModelPackManifest manifest, List<FileEntry> files, Predicate<String> resource)
        throws ModelPackException
    {
        Set<String> discovered = discover(files, resource);
        Set<String> roots = new LinkedHashSet<>();
        Set<String> references = new LinkedHashSet<>();
        for (ModelPackManifest.Model model : manifest.entries())
        {
            if (model.isBuiltIn())
            {
                references.add(MODELS_PATH + model.modelKey());
                continue;
            }
            if (!discovered.remove(model.modelKey()))
            {
                throw new ModelPackException(MODEL_NOT_FOUND, model.modelKey());
            }
            roots.add(model.path());
        }
        if (!discovered.isEmpty())
        {
            throw new ModelPackException(INVALID_MANIFEST, discovered.iterator().next());
        }
        for (FileEntry file : files)
        {
            String root = containingRoot(file.name(), roots);
            String reference = containingRoot(file.name(), references);
            boolean belongsToModel = root != null && (reference == null || root.length() > reference.length());
            if (!belongsToModel
                && !(file.directory() && roots.stream().anyMatch(path -> ModelPackPaths.inside(path, file.name()))))
            {
                throw new ModelPackException(INVALID_ARCHIVE, file.name());
            }
        }
    }

    private static String containingRoot(String name, Set<String> roots)
    {
        for (String path = name; path.startsWith(MODELS_PATH); path = ModelPackPaths.parent(path))
        {
            if (roots.contains(path))
            {
                return path;
            }
        }
        return null;
    }

    private static void copy(ZipFile zip, ZipArchiveEntry entry, OutputStream out) throws IOException
    {
        if (entry == null)
        {
            throw new ModelPackException(INVALID_ARCHIVE, MANIFEST_PATH);
        }
        try (InputStream in = zip.getInputStream(entry))
        {
            copy(in, out, entry.getSize(), entry.getCrc(), entry.getName());
        }
    }

    private static void copy(InputStream in, OutputStream out, long size, long expectedCrc, String name) throws IOException
    {
        CRC32 crc = new CRC32();
        byte[] buffer = new byte[32 * 1024];
        long read = 0;
        int count;
        while ((count = in.read(buffer)) != -1)
        {
            read += count;
            if (read > size)
            {
                throw new ModelPackException(INVALID_ARCHIVE, name);
            }
            crc.update(buffer, 0, count);
            out.write(buffer, 0, count);
        }
        if (read != size || (expectedCrc >= 0 && expectedCrc != crc.getValue()))
        {
            throw new ModelPackException(INVALID_ARCHIVE, name);
        }
    }

    private static void ensureUnchanged(Path archive, String expected) throws IOException
    {
        try
        {
            if (expected.equals(fingerprint(archive)))
            {
                return;
            }
        }
        catch (IOException e)
        {
            throw new ModelPackException(ARCHIVE_CHANGED, archive.toString(), e);
        }
        throw new ModelPackException(ARCHIVE_CHANGED, archive.toString());
    }

    private static String fingerprint(Path archive) throws IOException
    {
        long size = Files.size(archive);
        if (size > MAX_ARCHIVE)
        {
            throw new ModelPackException(LIMIT_EXCEEDED, archive.toString());
        }
        MessageDigest digest;
        try
        {
            digest = MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
        try (InputStream input = Files.newInputStream(archive, LinkOption.NOFOLLOW_LINKS);
             DigestInputStream in = new DigestInputStream(input, digest))
        {
            copy(in, OutputStream.nullOutputStream(), size, -1, archive.toString());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static final class Layout
    {
        private final Map<String, FileEntry> nodes = new HashMap<>();
        private long total;
        private int entries;

        void add(FileEntry entry) throws ModelPackException
        {
            if (++this.entries > MAX_ENTRIES || entry.size < 0 || entry.size > MAX_FILE || (this.total += entry.size) > MAX_TOTAL)
            {
                throw new ModelPackException(LIMIT_EXCEEDED, entry.name);
            }
            addNode(entry);
            String parent = ModelPackPaths.parent(entry.name);
            while (!parent.isEmpty())
            {
                if (!addNode(new FileEntry(parent, true, 0)))
                {
                    break;
                }
                parent = ModelPackPaths.parent(parent);
            }
        }

        private boolean addNode(FileEntry entry) throws ModelPackException
        {
            FileEntry previous = this.nodes.putIfAbsent(ModelPackPaths.fold(entry.name), entry);
            if (previous != null && (!previous.name.equals(entry.name) || !previous.directory || !entry.directory))
            {
                throw new ModelPackException(INVALID_PATH, entry.name);
            }
            return previous == null;
        }
    }
}
