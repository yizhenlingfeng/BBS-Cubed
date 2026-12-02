package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.ui.utils.UIFileDialogs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.io.File;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Mixin(value = UIFileDialogs.class, remap = false)
public interface ModelPackFileDialogsInvoker
{
    @Invoker("open")
    static void bbspp$open(Supplier<String> dialog, Consumer<File> callback)
    {
        throw new AssertionError();
    }
}
