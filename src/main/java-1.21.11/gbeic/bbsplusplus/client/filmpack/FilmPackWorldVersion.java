package gbeic.bbsplusplus.client.filmpack;

import net.minecraft.SaveVersion;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

final class FilmPackWorldVersion
{
    private FilmPackWorldVersion()
    {}

    static void saveAndQuit(MinecraftClient client)
    {
        client.disconnect(Text.translatable("menu.savingLevel"));
    }

    static int dataVersion(SaveVersion version)
    {
        return version.id();
    }

    static int currentDataVersion()
    {
        return dataVersion(SharedConstants.getGameVersion().dataVersion());
    }
}
