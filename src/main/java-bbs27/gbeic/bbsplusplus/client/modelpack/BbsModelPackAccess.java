package gbeic.bbsplusplus.client.modelpack;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.resources.Link;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

public final class BbsModelPackAccess
{
    private BbsModelPackAccess()
    {}

    public static Path modelFolder(String key)
    {
        var folder = BBSMod.getProvider().getFile(Link.assets(ModelManager.MODELS_PREFIX + key));
        return folder == null ? null : folder.toPath();
    }

    static Link modelSource(String key)
    {
        var model = BBSModClient.getModels().models.get(key);
        return model == null ? null : model.getModelFile();
    }

    public static boolean isModelResource(String path)
    {
        return BBSModClient.getModels().isRelodable(Link.assets(path));
    }

    public static String version()
    {
        return FabricLoader.getInstance().getModContainer("bbs").map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse(null);
    }
}
