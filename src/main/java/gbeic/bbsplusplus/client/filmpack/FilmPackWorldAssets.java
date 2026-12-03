package gbeic.bbsplusplus.client.filmpack;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSResources;
import mchorse.bbs_mod.api.BBSApi;
import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.ExternalAssetsSourcePack;
import mchorse.bbs_mod.utils.resources.MultiLinkThread;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.WorldSavePath;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.Collection;

/** Provides world-local assets on BBS 2.7, which only registers global sources. */
public final class FilmPackWorldAssets implements ISourcePack
{
    private IntegratedServer server;
    private volatile ExternalAssetsSourcePack assets;

    private FilmPackWorldAssets()
    {}

    public static void register()
    {
        if (BBSApi.VERSION == 2)
        {
            var source = new FilmPackWorldAssets();
            BBSMod.getProvider().registerFirst(source);
            ClientTickEvents.END_CLIENT_TICK.register(source::tick);
        }
    }

    private void tick(MinecraftClient client)
    {
        IntegratedServer entered = client.world == null ? null : client.getServer();
        if (entered == this.server) return;
        this.server = entered;

        ExternalAssetsSourcePack next = null;
        if (entered != null)
        {
            var world = entered.getSavePath(WorldSavePath.ROOT);
            var folder = world.resolve(FilmPackWorld.ASSETS_PATH);
            if (Files.isRegularFile(world.resolve(FilmPackWorld.ID_PATH), LinkOption.NOFOLLOW_LINKS)
                && Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS))
            {
                next = new ExternalAssetsSourcePack(Link.ASSETS, folder.toFile()).providesFiles();
            }
        }
        if (next == null && this.assets == null) return;

        MultiLinkThread.clear();
        synchronized (BBSModClient.getModels())
        {
            this.assets = next;
            BBSModClient.getModels().reload();
        }
        BBSModClient.getVideos().delete();
        BBSModClient.getSounds().deleteSounds();
        BBSModClient.getFonts().delete();
        BBSModClient.getTextures().delete();
        BBSResources.markAssetsChanged();
    }

    @Override
    public String getPrefix()
    {
        return Link.ASSETS;
    }

    @Override
    public boolean hasAsset(Link link)
    {
        var source = this.assets;
        return source != null && source.hasAsset(link);
    }

    @Override
    public InputStream getAsset(Link link) throws IOException
    {
        var source = this.assets;
        if (source == null) throw new FileNotFoundException(link.toString());
        return source.getAsset(link);
    }

    @Override
    public File getFile(Link link)
    {
        var source = this.assets;
        File file = source == null ? null : source.getFile(link);

        /* BBS 2.7 stops at the first returned path, even if it does not exist. */
        return file != null && file.exists() ? file : null;
    }

    @Override
    public Link getLink(File file)
    {
        var source = this.assets;
        return source == null ? null : source.getLink(file);
    }

    @Override
    public void getLinksFromPath(Collection<Link> links, Link link, boolean recursive)
    {
        var source = this.assets;
        if (source != null) source.getLinksFromPath(links, link, recursive);
    }
}
