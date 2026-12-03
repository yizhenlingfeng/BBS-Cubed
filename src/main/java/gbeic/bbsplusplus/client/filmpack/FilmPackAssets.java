package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import gbeic.bbsplusplus.mixin.FilmPackAssetProviderAccessor;
import gbeic.bbsplusplus.mixin.FilmPackDynamicAssetsAccessor;
import gbeic.bbsplusplus.mixin.FilmPackInternalAssetsAccessor;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.DynamicSourcePack;
import mchorse.bbs_mod.resources.packs.ExternalAssetsSourcePack;
import mchorse.bbs_mod.resources.packs.InternalAssetsSourcePack;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class FilmPackAssets
{
    public record Plugin(String id, String name) {}

    public record Asset(Path file, Plugin plugin, String reason) {}

    private static final Set<String> EXTERNAL_SOURCES = Set.of("http", "https", "color", "skin", "skins", "minecraft");
    private final Map<String, List<ISourcePack>> packs;
    private final List<ModContainer> mods = List.copyOf(FabricLoader.getInstance().getAllMods());

    public FilmPackAssets(AssetProvider provider)
    {
        this.packs = ((FilmPackAssetProviderAccessor) provider).bbspp$getSourcePacks();
    }

    public Asset find(Link link) throws IOException
    {
        if (EXTERNAL_SOURCES.contains(link.source))
        {
            return new Asset(null, null, "external_source");
        }
        ModelPackPaths.relative(link.source);
        ModelPackPaths.relative(link.path);
        for (ISourcePack pack : this.packs(link.source))
        {
            if (!pack.hasAsset(link))
            {
                continue;
            }
            if (pack instanceof InternalAssetsSourcePack internal)
            {
                return new Asset(null, this.owner(internal, link), "bundled");
            }
            File file = pack.getFile(link);
            if (file == null && pack instanceof ExternalAssetsSourcePack external)
            {
                file = external.getFolder().toPath().resolve(link.path).toFile();
            }
            if (file == null)
            {
                return new Asset(null, null, "bundled");
            }
            Path path = file.toPath().toAbsolutePath().normalize();
            return new Asset(path, null, "");
        }
        return new Asset(null, null, "asset_missing");
    }

    List<Link> modelLinks(String key) throws IOException
    {
        return this.modelLinks(key, true);
    }

    public List<Link> modelLinks(String key, boolean recursive) throws IOException
    {
        Link root = Link.assets("models/" + ModelPackPaths.relative(key));
        Set<Link> links = new TreeSet<>(Comparator.comparing(Link::toString));
        for (ISourcePack pack : this.packs(root.source))
        {
            if (pack instanceof ExternalAssetsSourcePack external)
            {
                Path directory = external.getFolder().toPath().resolve(root.path);
                if (Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS))
                {
                    try (var paths = Files.walk(directory, recursive ? Integer.MAX_VALUE : 1))
                    {
                        paths.filter(path -> !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                            .map(path -> directory.relativize(path).toString().replace(File.separatorChar, '/'))
                            .map(path -> root.combine(path)).forEach(links::add);
                    }
                }
            }
            else
            {
                pack.getLinksFromPath(links, root, recursive);
                if (pack instanceof InternalAssetsSourcePack internal)
                {
                    this.collectInternal(internal, root, links, recursive);
                }
            }
        }
        return links.stream().filter(link -> link.source.equals(root.source) && link.path.startsWith(root.path + "/")
            && !link.path.endsWith("/")).toList();
    }

    Plugin registryOwner(String id)
    {
        int separator = id.indexOf(':');
        return separator < 0 ? null : FabricLoader.getInstance().getModContainer(id.substring(0, separator))
            .map(FilmPackAssets::plugin).orElse(null);
    }

    private List<ISourcePack> packs(String source)
    {
        List<ISourcePack> flattened = new ArrayList<>();
        for (ISourcePack pack : this.packs.getOrDefault(source, List.of()))
        {
            addPack(pack, flattened);
        }
        return flattened;
    }

    private static void addPack(ISourcePack pack, List<ISourcePack> list)
    {
        if (pack instanceof DynamicSourcePack dynamic)
        {
            addPack(((FilmPackDynamicAssetsAccessor) dynamic).bbspp$getSecondary(), list);
            addPack(dynamic.getSourcePack(), list);
        }
        else if (pack != null)
        {
            list.add(pack);
        }
    }

    private void collectInternal(InternalAssetsSourcePack pack, Link root, Set<Link> links, boolean recursive) throws IOException
    {
        FilmPackInternalAssetsAccessor access = (FilmPackInternalAssetsAccessor) pack;
        String directory = access.bbspp$getInternalPrefix() + "/" + root.path;
        /* Fabric's development class and resources directories can have different roots. */
        for (ModContainer mod : this.mods)
        {
            Path folder = mod.findPath(directory).orElse(null);
            if (folder == null || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS))
            {
                continue;
            }
            try (var paths = Files.walk(folder, recursive ? Integer.MAX_VALUE : 1))
            {
                for (Path path : (Iterable<Path>) paths::iterator)
                {
                    if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    {
                        Link candidate = root.combine(folder.relativize(path).toString().replace(File.separatorChar, '/'));
                        if (pack.hasAsset(candidate))
                        {
                            links.add(candidate);
                        }
                    }
                }
            }
        }
    }

    private Plugin owner(InternalAssetsSourcePack pack, Link link)
    {
        FilmPackInternalAssetsAccessor access = (FilmPackInternalAssetsAccessor) pack;
        String prefix = access.bbspp$getInternalPrefix();
        String resource = prefix + "/" + link.path;
        Class<?> resourceClass = access.bbspp$getResourceClass();
        URL loaded = resourceClass.getClassLoader().getResource(resource);
        if (loaded == null)
        {
            return null;
        }

        String[] segments = prefix.split("/");
        String namespace = segments.length > 1 && segments[0].equals("assets") ? segments[1] : "";
        String classFile = resourceClass.getName().replace('.', '/') + ".class";
        ModContainer sole = null;
        boolean ambiguous = false;
        for (ModContainer mod : this.mods)
        {
            Path path = mod.findPath(resource).orElse(null);
            if (path == null || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
            {
                continue;
            }
            if (loaded.toExternalForm().equals(path.toUri().toString()))
            {
                return plugin(mod);
            }
            if (sole != null)
            {
                ambiguous = true;
            }
            else
            {
                sole = mod;
            }
        }
        if (!ambiguous)
        {
            return sole == null ? null : plugin(sole);
        }
        for (ModContainer mod : this.mods)
        {
            if ((mod.getMetadata().getId().equals(namespace) || mod.findPath(classFile).isPresent())
                && mod.findPath(resource).isPresent())
            {
                return plugin(mod);
            }
        }
        return null;
    }

    private static Plugin plugin(ModContainer mod)
    {
        return new Plugin(mod.getMetadata().getId(), mod.getMetadata().getName());
    }
}
