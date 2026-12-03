package gbeic.bbsplusplus.client.particlepack;

import gbeic.bbsplusplus.client.filmpack.FilmPackAssets;
import gbeic.bbsplusplus.client.modelpack.ModelPackException;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ParticlePackFiles
{
    enum Status { NEW, REUSED, CONFLICT }

    public static final class Export
    {
        private final ParticlePackArchive.Pack pack;

        private Export(ParticlePackArchive.Pack pack)
        {
            this.pack = pack;
        }

        public void write(Path destination) throws IOException
        {
            ParticlePackArchive.write(destination, this.pack);
        }
    }

    private final Path root = BBSMod.getAssetsFolder().toPath().toAbsolutePath().normalize();
    private final FilmPackAssets assets = new FilmPackAssets(BBSMod.getProvider());

    public static void checkParticle(String key) throws IOException
    {
        String path = ParticlePackArchive.particlePath(key);
        ParticlePackReferences.read(key, readParticle(key, path, ParticlePackArchive.MAX_PARTICLE_BYTES));
    }

    public static Export snapshot(List<String> keys) throws IOException
    {
        return new Export(new ParticlePackFiles().gather(keys));
    }

    ParticlePackArchive.Pack gather(List<String> keys) throws IOException
    {
        List<ParticlePackArchive.Particle> particles = new ArrayList<>();
        Map<String, byte[]> files = new LinkedHashMap<>();
        Map<Link, FilmPackAssets.Asset> textures = new LinkedHashMap<>();
        int remaining = ParticlePackArchive.MAX_TOTAL_BYTES;
        for (String key : keys)
        {
            String path = ParticlePackArchive.particlePath(key);
            byte[] json = readParticle(key, path, remaining);
            files.put(path, json);
            remaining -= json.length;
            var references = ParticlePackReferences.read(key, json);
            List<String> included = new ArrayList<>();
            List<ParticlePackArchive.Dependency> dependencies = new ArrayList<>();
            for (Link texture : references.textures())
            {
                var asset = textures.get(texture);
                if (asset == null)
                {
                    asset = this.findTexture(texture);
                    textures.put(texture, asset);
                }
                if (asset.file() != null && Link.isAssets(texture) && texture.path.startsWith("textures/"))
                {
                    if (!files.containsKey(texture.path))
                    {
                        byte[] bytes = readSource(asset.file(), texture.path, remaining);
                        files.put(texture.path, bytes);
                        remaining -= bytes.length;
                    }
                    included.add(texture.path);
                }
                else
                {
                    String plugin = asset.plugin() == null ? "" : asset.plugin().id();
                    String status = asset.file() == null ? asset.reason() : "external_source";
                    dependencies.add(new ParticlePackArchive.Dependency("texture", texture.toString(), status, plugin));
                }
            }
            for (String model : references.models())
            {
                dependencies.add(new ParticlePackArchive.Dependency("model", model, "external_model", ""));
            }
            particles.add(new ParticlePackArchive.Particle(key, List.copyOf(included), List.copyOf(dependencies)));
        }
        ParticlePackArchive.expectedFiles(particles);
        return new ParticlePackArchive.Pack(particles, files);
    }

    private static byte[] readParticle(String key, String path, int remaining) throws IOException
    {
        File file = BBSModClient.getParticles().getFile(key);
        if (file != null && Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS))
        {
            return readSource(file.toPath(), path, remaining);
        }
        try (var input = BBSMod.getProvider().getAsset(Link.assets(path)))
        {
            return ParticlePackArchive.read(input, Math.min(remaining, ParticlePackArchive.fileLimit(path)), path);
        }
    }

    private FilmPackAssets.Asset findTexture(Link link) throws IOException
    {
        try
        {
            return this.assets.find(link);
        }
        catch (ModelPackException invalid)
        {
            return new FilmPackAssets.Asset(null, null, "asset_missing");
        }
    }

    private static byte[] readSource(Path source, String relative, int remaining) throws IOException
    {
        Path file = source.toAbsolutePath().normalize();
        requireOrdinaryFile(file);
        int limit = Math.min(remaining, ParticlePackArchive.fileLimit(relative));
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS))
        {
            return ParticlePackArchive.read(input, limit, relative);
        }
    }

    Map<String, Status> inspect(ParticlePackArchive.Pack pack) throws IOException
    {
        Map<String, Status> result = new LinkedHashMap<>();
        for (var file : pack.files().entrySet())
        {
            result.put(file.getKey(), this.inspectTarget(file.getKey(), file.getValue()));
        }
        return Collections.unmodifiableMap(result);
    }

    static Set<String> installable(ParticlePackArchive.Pack pack, Map<String, Status> files) throws IOException
    {
        Set<String> keys = new LinkedHashSet<>();
        for (var particle : pack.particles())
        {
            if (files.get(ParticlePackArchive.particlePath(particle.key())) != Status.CONFLICT
                && particle.textures().stream().noneMatch(path -> files.get(path) == Status.CONFLICT))
            {
                keys.add(particle.key());
            }
        }
        return keys;
    }

    static Set<String> filesFor(ParticlePackArchive.Pack pack, Set<String> keys) throws IOException
    {
        Set<String> files = new LinkedHashSet<>();
        for (var particle : pack.particles())
        {
            if (keys.contains(particle.key()))
            {
                files.addAll(particle.textures());
                files.add(ParticlePackArchive.particlePath(particle.key()));
            }
        }
        return files;
    }

    private Status inspectTarget(String relative, byte[] bytes) throws IOException
    {
        Path target;
        try
        {
            target = this.resolve(relative, null);
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS))
            {
                requireOrdinaryFile(target);
                if (!matches(target, bytes)) return Status.CONFLICT;
            }

            if (relative.startsWith("particles/"))
            {
                String key = relative.substring("particles/".length(), relative.length() - ".json".length());
                File effective = BBSModClient.getParticles().getFile(key);
                if (effective != null && Files.exists(effective.toPath(), LinkOption.NOFOLLOW_LINKS))
                {
                    Path file = effective.toPath().toAbsolutePath().normalize();
                    requireOrdinaryFile(file);
                    return matches(file, bytes) ? Status.REUSED : Status.CONFLICT;
                }
            }
            Link link = Link.assets(relative);
            var effective = this.assets.find(link);
            if (effective.file() != null)
            {
                requireOrdinaryFile(effective.file());
                return matches(effective.file(), bytes) ? Status.REUSED : Status.CONFLICT;
            }
            if (effective.reason().equals("bundled"))
            {
                try (var input = BBSMod.getProvider().getAsset(link))
                {
                    return matches(input, bytes) ? Status.REUSED : Status.CONFLICT;
                }
            }
        }
        catch (FileAlreadyExistsException conflict)
        {
            return Status.CONFLICT;
        }
        return Files.exists(target, LinkOption.NOFOLLOW_LINKS) ? Status.REUSED : Status.NEW;
    }

    void install(ParticlePackArchive.Pack pack, Set<String> keys) throws IOException
    {
        Set<String> files = filesFor(pack, keys);
        List<Path> createdDirectories = new ArrayList<>();
        List<Map.Entry<Path, byte[]>> published = new ArrayList<>();
        try
        {
            for (String relative : files)
            {
                if (this.inspectTarget(relative, pack.files().get(relative)) == Status.CONFLICT)
                {
                    throw new FileAlreadyExistsException(relative);
                }
            }
            /* Publish textures first so a newly visible preset always has its local textures. */
            List<String> ordered = files.stream().sorted((a, b) -> Boolean.compare(a.startsWith("particles/"), b.startsWith("particles/"))).toList();
            for (String relative : ordered)
            {
                byte[] bytes = pack.files().get(relative);
                Status status = this.inspectTarget(relative, bytes);
                if (status == Status.REUSED) continue;
                if (status == Status.CONFLICT) throw new FileAlreadyExistsException(relative);

                Path path = this.resolve(relative, createdDirectories);
                Path staged = Files.createTempFile(path.getParent(), ".bbs-particle-", ".tmp");
                try
                {
                    Files.write(staged, bytes);
                    Files.move(staged, path);
                    published.add(Map.entry(path, bytes));
                }
                finally
                {
                    Files.deleteIfExists(staged);
                }
            }
        }
        catch (IOException | RuntimeException failure)
        {
            for (int i = published.size() - 1; i >= 0; i--)
            {
                var file = published.get(i);
                try
                {
                    if (Files.isRegularFile(file.getKey(), LinkOption.NOFOLLOW_LINKS) && matches(file.getKey(), file.getValue()))
                    {
                        Files.deleteIfExists(file.getKey());
                    }
                }
                catch (IOException rollback)
                {
                    failure.addSuppressed(rollback);
                }
            }
            for (int i = createdDirectories.size() - 1; i >= 0; i--)
            {
                try
                {
                    Files.deleteIfExists(createdDirectories.get(i));
                }
                catch (IOException rollback)
                {
                    failure.addSuppressed(rollback);
                }
            }
            throw failure;
        }
    }

    private Path resolve(String relative, List<Path> createdDirectories) throws IOException
    {
        Path directory = this.root;
        String[] parts = ModelPackPaths.relative(relative).split("/");
        for (int i = 0; i < parts.length; i++)
        {
            BasicFileAttributes attributes = attributes(directory);
            if (attributes != null)
            {
                if (!attributes.isDirectory() || attributes.isOther())
                {
                    throw new FileAlreadyExistsException(directory.toString());
                }
                String part = parts[i];
                String folded = ModelPackPaths.fold(part);
                try (var children = Files.newDirectoryStream(directory, child ->
                    !child.getFileName().toString().equals(part) && ModelPackPaths.fold(child.getFileName().toString()).equals(folded)))
                {
                    if (children.iterator().hasNext()) throw new FileAlreadyExistsException(directory.resolve(part).toString());
                }
            }
            else if (createdDirectories != null)
            {
                Files.createDirectory(directory);
                createdDirectories.add(directory);
            }
            directory = directory.resolve(parts[i]);
        }
        return directory;
    }

    private static BasicFileAttributes attributes(Path path) throws IOException
    {
        try
        {
            return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        }
        catch (NoSuchFileException missing)
        {
            return null;
        }
    }

    private static void requireOrdinaryFile(Path path) throws IOException
    {
        BasicFileAttributes attributes = attributes(path);
        if (attributes == null) throw new NoSuchFileException(path.toString());
        if (!attributes.isRegularFile() || attributes.isOther()) throw new FileAlreadyExistsException(path.toString());
        for (Path parent = path.getParent(); parent != null; parent = parent.getParent())
        {
            var parentAttributes = attributes(parent);
            if (parentAttributes == null || !parentAttributes.isDirectory() || parentAttributes.isOther())
            {
                throw new FileAlreadyExistsException(parent.toString());
            }
        }
    }

    private static boolean matches(Path path, byte[] bytes) throws IOException
    {
        if (Files.size(path) != bytes.length) return false;
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))
        {
            return matches(input, bytes);
        }
    }

    private static boolean matches(java.io.InputStream input, byte[] bytes) throws IOException
    {
        return Arrays.equals(input.readNBytes(bytes.length + 1), bytes);
    }
}
