package gbeic.bbsplusplus.client.particlepack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class ParticlePackArchive
{
    public static final String FORMAT = "bbs-particle-pack";
    static final int VERSION = 1;
    static final String MANIFEST = "metadata/manifest.json";
    static final String CONTENT = "content/";
    static final int MAX_PARTICLE_BYTES = 4 * 1024 * 1024;
    static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    static final int MAX_TOTAL_BYTES = 128 * 1024 * 1024;
    private static final int MAX_MANIFEST_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ENTRIES = 4096;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    record Dependency(String kind, String id, String status, String plugin) {}

    record Particle(String key, List<String> textures, List<Dependency> dependencies) {}

    private record Manifest(String format, int version, List<Particle> particles) {}

    record Pack(List<Particle> particles, Map<String, byte[]> files)
    {
        Pack
        {
            particles = List.copyOf(particles);
            files = Collections.unmodifiableMap(new LinkedHashMap<>(files));
        }
    }

    private ParticlePackArchive()
    {}

    static String particlePath(String key) throws IOException
    {
        return ModelPackPaths.relative("particles/" + ModelPackPaths.relative(key) + ".json");
    }

    static Pack read(Path archive) throws IOException
    {
        if (Files.size(archive) > MAX_TOTAL_BYTES + MAX_MANIFEST_BYTES)
        {
            throw new IOException("ZIP size limit exceeded");
        }

        try (ZipFile zip = new ZipFile(archive.toFile(), StandardCharsets.UTF_8))
        {
            if (zip.size() > MAX_ENTRIES + 1)
            {
                throw new IOException("ZIP entry limit exceeded");
            }

            Map<String, ZipEntry> entries = new LinkedHashMap<>();
            for (Enumeration<? extends ZipEntry> iterator = zip.entries(); iterator.hasMoreElements();)
            {
                ZipEntry entry = iterator.nextElement();
                String name = entry.getName();
                ModelPackPaths.relative(entry.isDirectory() ? name.substring(0, name.length() - 1) : name);
                if (entries.putIfAbsent(name, entry) != null)
                {
                    throw new IOException("Duplicate ZIP entry: " + name);
                }
            }

            ZipEntry metadata = entries.remove(MANIFEST);
            if (metadata == null)
            {
                throw new IOException("Missing " + MANIFEST);
            }
            Manifest manifest = GSON.fromJson(new String(read(zip, metadata, MAX_MANIFEST_BYTES), StandardCharsets.UTF_8), Manifest.class);
            if (manifest == null || !FORMAT.equals(manifest.format()) || manifest.version() != VERSION)
            {
                throw new IOException("Expected " + FORMAT + " version " + VERSION);
            }

            Set<String> expected = expectedFiles(manifest.particles());
            Set<String> directories = new TreeSet<>();
            directories.add("metadata/");
            for (String name : expected)
            {
                String path = CONTENT + name;
                for (int slash = path.indexOf('/'); slash >= 0; slash = path.indexOf('/', slash + 1))
                {
                    directories.add(path.substring(0, slash + 1));
                }
            }
            entries.keySet().removeAll(directories);
            if (entries.size() != expected.size())
            {
                throw new IOException("ZIP files do not match the manifest");
            }

            int remaining = MAX_TOTAL_BYTES;
            Map<String, byte[]> files = new LinkedHashMap<>();
            for (String path : expected)
            {
                ZipEntry entry = entries.get(CONTENT + path);
                if (entry == null)
                {
                    throw new IOException("Missing ZIP file: " + path);
                }
                byte[] bytes = read(zip, entry, Math.min(remaining, fileLimit(path)));
                files.put(path, bytes);
                remaining -= bytes.length;
            }

            Pack pack = new Pack(manifest.particles(), files);
            ParticlePackReferences.validate(pack);
            return pack;
        }
        catch (JsonParseException | IllegalArgumentException error)
        {
            throw new IOException("Invalid particle pack manifest", error);
        }
    }

    static void write(Path destination, Pack pack) throws IOException
    {
        byte[] manifest = GSON.toJson(new Manifest(FORMAT, VERSION, pack.particles())).getBytes(StandardCharsets.UTF_8);
        if (manifest.length > MAX_MANIFEST_BYTES || !expectedFiles(pack.particles()).equals(pack.files().keySet()))
        {
            throw new IOException("Invalid particle pack contents");
        }
        Path temporary = Files.createTempFile(destination.toAbsolutePath().getParent(), ".bbs-particles-", ".zip");
        try
        {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary), StandardCharsets.UTF_8))
            {
                put(zip, MANIFEST, manifest);
                for (var file : pack.files().entrySet())
                {
                    put(zip, CONTENT + file.getKey(), file.getValue());
                }
            }
            try
            {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            catch (AtomicMoveNotSupportedException ignored)
            {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }

    static byte[] read(InputStream input, int limit, String path) throws IOException
    {
        byte[] bytes = input.readNBytes(limit + 1);
        if (bytes.length == 0 || bytes.length > limit)
        {
            throw new IOException("Invalid file size: " + path);
        }
        return bytes;
    }

    private static byte[] read(ZipFile zip, ZipEntry entry, int limit) throws IOException
    {
        if (entry.getSize() < 1 || entry.getSize() > limit)
        {
            throw new IOException("Invalid ZIP file size: " + entry.getName());
        }
        try (InputStream input = zip.getInputStream(entry))
        {
            byte[] bytes = read(input, limit, entry.getName());
            var crc = new java.util.zip.CRC32();
            crc.update(bytes);
            if (entry.getSize() != bytes.length || entry.getCrc() != crc.getValue())
            {
                throw new IOException("Damaged ZIP entry: " + entry.getName());
            }
            return bytes;
        }
    }

    private static void put(ZipOutputStream zip, String path, byte[] bytes) throws IOException
    {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(bytes);
        zip.closeEntry();
    }

    static int fileLimit(String path)
    {
        return path.startsWith("particles/") ? MAX_PARTICLE_BYTES : MAX_FILE_BYTES;
    }

    static Set<String> expectedFiles(List<Particle> particles) throws IOException
    {
        if (particles == null || particles.isEmpty() || particles.size() >= MAX_ENTRIES)
        {
            throw new IOException("Invalid number of particle presets");
        }

        Set<String> files = new TreeSet<>();
        for (Particle particle : particles)
        {
            if (particle == null || particle.textures() == null || particle.dependencies() == null
                || !files.add(particlePath(particle.key())))
            {
                throw new IOException("Invalid or duplicate particle entry");
            }
            for (String texture : particle.textures())
            {
                if (!ModelPackPaths.relative(texture).startsWith("textures/"))
                {
                    throw new IOException("Invalid texture path: " + texture);
                }
                files.add(texture);
            }
            for (Dependency dependency : particle.dependencies())
            {
                if (dependency == null || !validText(dependency.kind()) || !validText(dependency.id())
                    || !validText(dependency.status()) || !validText(dependency.plugin()))
                {
                    throw new IOException("Invalid particle dependency: " + particle.key());
                }
            }
            if (files.size() > MAX_ENTRIES)
            {
                throw new IOException("Too many particle pack files");
            }
        }

        Map<String, String> names = new HashMap<>();
        for (String path : files)
        {
            for (String name = path; !name.isEmpty();)
            {
                String old = names.putIfAbsent(ModelPackPaths.fold(name), name);
                if (old != null && !old.equals(name))
                {
                    throw new IOException("Conflicting paths: " + old + " / " + name);
                }
                int slash = name.lastIndexOf('/');
                if (slash < 0) break;
                name = name.substring(0, slash);
                if (files.contains(name))
                {
                    throw new IOException("File path used as a folder: " + name);
                }
            }
        }
        return files;
    }

    private static boolean validText(String text)
    {
        return text != null && text.length() <= 2048 && text.codePoints().noneMatch(Character::isISOControl);
    }
}
