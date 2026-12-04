package gbeic.bbsplusplus.client.filmpack;

import gbeic.bbsplusplus.client.modelpack.ModelPackPaths;
import mchorse.bbs_mod.resources.Link;

import java.io.IOException;

final class FilmPackStructures
{
    static final String GENERATED = "generated/";
    private static final String ASSET_PREFIX = "assets:";
    private static final String PREVIEW_PREFIX = "bbs:preview/";

    private FilmPackStructures()
    {}

    static Link asset(String id) throws IOException
    {
        if (!id.startsWith(ASSET_PREFIX)) return null;

        String path = ModelPackPaths.relative(id.substring(ASSET_PREFIX.length()));
        if (path.contains("..")) throw new FilmPackScan.Problem("structure_unreadable", id);
        return Link.assets("structures/" + path + ".nbt");
    }

    static String generatedPath(String id) throws IOException
    {
        if (id.startsWith(ASSET_PREFIX) || id.startsWith(PREVIEW_PREFIX))
        {
            throw new FilmPackScan.Problem("structure_unreadable", id);
        }

        int colon = id.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : ModelPackPaths.relative(id.substring(0, colon));
        String path = ModelPackPaths.relative(id.substring(colon + 1));
        String target = ModelPackPaths.relative(GENERATED + namespace + "/structures/" + path + ".nbt");
        if (namespace.contains("/") || FilmPackWorld.excluded(target))
        {
            throw new FilmPackScan.Problem("structure_unreadable", id);
        }
        return target;
    }
}
