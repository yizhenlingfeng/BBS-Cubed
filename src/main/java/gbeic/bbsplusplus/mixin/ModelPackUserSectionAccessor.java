package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.forms.sections.UserFormSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.ExecutorService;

@Mixin(value = UserFormSection.class, remap = false)
public interface ModelPackUserSectionAccessor
{
    @Accessor("writer")
    ExecutorService bbspp$modelPackWriter();
}
