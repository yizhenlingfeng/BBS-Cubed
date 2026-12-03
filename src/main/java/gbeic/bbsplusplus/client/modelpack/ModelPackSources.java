package gbeic.bbsplusplus.client.modelpack;

import gbeic.bbsplusplus.client.filmpack.FilmPackAssets;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.resources.Link;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

final class ModelPackSources
{
    /* BBS tries BOBJ, Cubic (BBS/OBJ), Bedrock, JEM and VOX in this order. */
    private static final List<String> EXTENSIONS = List.of(".bobj", ".bbs.json", ".obj", ".geo.json", ".jem", ".vox");
    private final FilmPackAssets assets = new FilmPackAssets(BBSMod.getProvider());

    record Source(Path folder, String pluginId) {}

    Source find(String key) throws IOException
    {
        String prefix = ModelManager.MODELS_PREFIX + key + "/";
        Link loaded = BbsModelPackAccess.modelSource(key);
        if (loaded != null && geometry(loaded, prefix))
        {
            Source source = this.find(loaded);
            if (source != null)
            {
                return source;
            }
        }

        List<Link> candidates = this.assets.modelLinks(key, false).stream().filter(link -> geometry(link, prefix))
            .sorted(Comparator.comparingInt(link -> priority(link.path.substring(prefix.length())))).toList();
        for (Link link : candidates)
        {
            Source source = this.find(link);
            if (source != null)
            {
                return source;
            }
        }
        return null;
    }

    private Source find(Link link) throws IOException
    {
        FilmPackAssets.Asset asset = this.assets.find(link);
        if (asset.plugin() != null)
        {
            return new Source(null, asset.plugin().id());
        }
        if (asset.file() != null && Files.isRegularFile(asset.file(), LinkOption.NOFOLLOW_LINKS))
        {
            return new Source(asset.file().getParent(), null);
        }
        return null;
    }

    ModelPackSelection.Conflict builtInStatus(ModelPackManifest.Model model)
    {
        String pluginId = model.pluginId();
        if (!FabricLoader.getInstance().isModLoaded(pluginId))
        {
            return new ModelPackSelection.Conflict(ModelPackSelection.ConflictKind.MISSING_PLUGIN, pluginId);
        }
        try
        {
            Source source = this.find(model.modelKey());
            if (source != null && pluginId.equals(source.pluginId()))
            {
                return new ModelPackSelection.Conflict(ModelPackSelection.ConflictKind.BUILTIN_MODEL, pluginId);
            }
        }
        catch (IOException ignored)
        {}
        return new ModelPackSelection.Conflict(ModelPackSelection.ConflictKind.MISSING_BUILTIN_MODEL, pluginId);
    }

    private static boolean geometry(Link link, String prefix)
    {
        return Link.ASSETS.equals(link.source) && link.path.startsWith(prefix)
            && link.path.indexOf('/', prefix.length()) < 0 && BbsModelPackAccess.isModelResource(link.path)
            && !link.path.endsWith("/config.json") && !link.path.endsWith(".animation.json");
    }

    private static int priority(String file)
    {
        for (int i = 0; i < EXTENSIONS.size(); i++)
        {
            String extension = EXTENSIONS.get(i);
            if (file.endsWith(extension))
            {
                return i * 2 + (file.equals("model" + extension) ? 0 : 1);
            }
        }
        return EXTENSIONS.size() * 2;
    }
}
