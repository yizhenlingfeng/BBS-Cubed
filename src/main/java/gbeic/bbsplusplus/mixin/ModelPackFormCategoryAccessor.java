package gbeic.bbsplusplus.mixin;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = UIFormCategory.class, remap = false)
public interface ModelPackFormCategoryAccessor
{
    @Accessor("contextForm")
    void bbspp$setContextForm(Form form);
}
