package gbeic.bbsplusplus.client.filmpack;

import net.minecraft.SaveVersion;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;

final class FilmPackWorldVersion
{
    private FilmPackWorldVersion()
    {}

    static void saveAndQuit(MinecraftClient client)
    {
        client.world.disconnect();
        client.disconnect(new MessageScreen(Text.translatable("menu.savingLevel")));
        client.setScreen(new TitleScreen());
    }

    static int dataVersion(SaveVersion version)
    {
        return version.getId();
    }

    static int currentDataVersion()
    {
        return dataVersion(SharedConstants.getGameVersion().getSaveVersion());
    }
}
