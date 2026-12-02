package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.sections.FormSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(value = FormCategories.class, remap = false)
public interface ModelPackFormCategoriesAccessor
{
    @Accessor("sections")
    List<FormSection> bbspp$modelPackSections();
}
