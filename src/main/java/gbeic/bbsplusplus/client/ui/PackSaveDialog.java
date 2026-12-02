package gbeic.bbsplusplus.client.ui;

import gbeic.bbsplusplus.mixin.ModelPackFileDialogsInvoker;
import mchorse.bbs_mod.l10n.keys.IKey;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

public final class PackSaveDialog
{
    private PackSaveDialog()
    {}

    public static void open(IKey title, IKey description, Path suggested, Consumer<Path> callback)
    {
        String text = title.get();
        String filterName = description.get();
        ModelPackFileDialogsInvoker.bbspp$open(() ->
        {
            TinyFileDialogs.tinyfd_setGlobalInt(TinyFileDialogs.tinyfd_winUtf8, 1);
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                var filter = stack.mallocPointer(1);
                filter.put(stack.UTF8("*.zip")).flip();
                return TinyFileDialogs.tinyfd_saveFileDialog(text, suggested.toString(), filter, filterName);
            }
        }, file ->
        {
            Path path = file.toPath().toAbsolutePath().normalize();
            callback.accept(path.resolveSibling(zipName(path.getFileName().toString())));
        });
    }

    public static String zipName(String name)
    {
        return name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name : name + ".zip";
    }
}
