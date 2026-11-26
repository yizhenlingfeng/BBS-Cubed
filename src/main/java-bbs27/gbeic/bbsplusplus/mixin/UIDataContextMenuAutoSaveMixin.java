package gbeic.bbsplusplus.mixin;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState;
import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Kind;
import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Scope;
import gbeic.bbsplusplus.client.ui.presets.ScopedPresetMenu;
import gbeic.bbsplusplus.client.ui.presets.UIAutoSavePresetList;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenuBar;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.MenuIcon;
import mchorse.bbs_mod.ui.utils.context.MenuVerb;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UIDataContextMenu;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.presets.DataManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Consumer;

@Mixin(value = UIDataContextMenu.class, remap = false)
public abstract class UIDataContextMenuAutoSaveMixin extends UIElement implements ScopedPresetMenu
{
    @Shadow public UISearchList<String> entries;
    @Shadow public UIContextMenuBar bar;
    @Shadow private MapType data;
    @Shadow private DataManager manager;
    @Shadow private String group;
    @Shadow protected abstract void fillPoses();

    @Unique private Kind bbspp$kind;
    @Unique private MenuIcon bbspp$autoSaveIcon;
    @Unique private Scope bbspp$scope;

    @Override
    public void bbspp$setAutoSaveScope(Scope scope)
    {
        this.bbspp$scope = scope;
        if (this.bbspp$autoSaveIcon != null)
        {
            this.bbspp$autoSaveIcon.enabled(scope != null);
        }
    }

    @Redirect(method = "<init>", at = @At(value = "NEW",
        target = "(Ljava/util/function/Consumer;)Lmchorse/bbs_mod/ui/framework/elements/input/list/UIStringList;"))
    private UIStringList bbspp$createPresetList(Consumer<List<String>> pick)
    {
        this.bbspp$kind = AutoSavePresetState.kindOf(this.manager);
        if (this.bbspp$kind == null)
        {
            return new UIStringList(pick);
        }

        return new UIAutoSavePresetList(names ->
        {
            if (AutoSavePresetState.targetName(this.bbspp$scope, this.bbspp$kind) != null)
            {
                AutoSavePresetState.bind(this.bbspp$scope, this.bbspp$kind, names.get(0));
            }

            pick.accept(names);
        }, name -> AutoSavePresetState.status(this.bbspp$scope, this.bbspp$kind, name));
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void bbspp$addAutoSaveButton(CallbackInfo ci)
    {
        if (this.bbspp$kind == null || this.group == null || this.group.isEmpty())
        {
            return;
        }

        this.bbspp$autoSaveIcon = new MenuIcon(Icons.SAVE, L10n.lang("bbspp.ui.preset.auto_save"),
            MenuVerb.Slot.COMMON, this::bbspp$toggleAutoSave).enabled(false).keepOpen();
        this.bar.register(this.bbspp$autoSaveIcon);
    }

    @Unique
    private void bbspp$toggleAutoSave()
    {
        if (this.bbspp$scope == null)
        {
            return;
        }
        if (AutoSavePresetState.targetName(this.bbspp$scope, this.bbspp$kind) != null)
        {
            AutoSavePresetState.unbind(this.bbspp$scope, this.bbspp$kind);
            return;
        }

        String selected = this.entries.list.getCurrentFirst();
        if (selected == null && !this.entries.list.getList().isEmpty())
        {
            selected = this.entries.list.getList().get(0);
        }
        if (selected == null)
        {
            UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(L10n.lang("bbspp.ui.preset.auto_save"),
                L10n.lang("bbspp.ui.preset.auto_save_no_selection")));
            return;
        }

        AutoSavePresetState.bind(this.bbspp$scope, this.bbspp$kind, selected);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void bbspp$refreshModelPresets(UIContext context, CallbackInfo ci)
    {
        if (this.bbspp$kind == null)
        {
            return;
        }

        MapType latest = this.manager.getData(this.group);
        if (latest != null && latest != this.data)
        {
            boolean namesChanged = this.data == null || !this.data.keys().equals(latest.keys());
            this.data = latest;

            if (namesChanged)
            {
                String selection = this.entries.list.getCurrentFirst();
                this.fillPoses();
                this.entries.filter(this.entries.search.getText(), false);

                if (selection != null && latest.has(selection))
                {
                    this.entries.list.setCurrent(selection);
                }
            }
        }

        if (this.bbspp$autoSaveIcon != null)
        {
            UIContextMenuBarAccessor toolbar = (UIContextMenuBarAccessor) this.bar;
            int index = toolbar.bbspp$getIcons().indexOf(this.bbspp$autoSaveIcon);
            List<UIIcon> buttons = toolbar.bbspp$getButtons();
            if (index >= 0 && index < buttons.size())
            {
                String target = AutoSavePresetState.targetName(this.bbspp$scope, this.bbspp$kind);
                buttons.get(index).iconColor = target != null && this.data != null && this.data.has(target)
                    ? Colors.WHITE : 0xFF6E6E6E;
            }
        }
    }
}
