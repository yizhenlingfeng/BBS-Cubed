package gbeic.bbsplusplus.mixin.client;

import gbeic.bbsplusplus.util.PresetDataOperations;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenuBar;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.MenuIcon;
import mchorse.bbs_mod.ui.utils.context.MenuVerb;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UIDataContextMenu;
import mchorse.bbs_mod.utils.presets.DataManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

@Mixin(value = UIDataContextMenu.class, remap = false)
public abstract class UIDataContextMenuMixin extends UIElement
{
    @Shadow(remap = false)
    public UIContextMenuBar bar;

    @Shadow(remap = false)
    public UISearchList<String> entries;

    @Shadow(remap = false)
    private DataManager manager;

    @Shadow(remap = false)
    private String group;

    @Shadow(remap = false)
    private MapType data;

    @Shadow(remap = false)
    protected abstract void fillPoses();

    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void bbspp_cml$addPresetActions(CallbackInfo ci)
    {
        File presetFile = PresetDataOperations.getPresetFile(this.manager, this.group);
        File folder = presetFile == null ? null : presetFile.getAbsoluteFile().getParentFile();

        this.bar.register(new MenuIcon(Icons.EDIT, UIKeys.GENERAL_RENAME, MenuVerb.Slot.COMMON, this::bbspp_cml$renameEntry));
        this.bar.register(new MenuIcon(Icons.FOLDER, UIKeys.PRESETS_OPEN, MenuVerb.Slot.COMMON, () -> this.bbspp_cml$openPresetFolder(folder))
            .enabled(folder != null).keepOpen());
        this.bar.register(new MenuIcon(Icons.REMOVE, UIKeys.GENERAL_REMOVE, MenuVerb.Slot.COMMON, this::bbspp_cml$removeEntry));
    }

    @Unique
    private void bbspp_cml$openPresetFolder(File folder)
    {
        if (folder == null)
        {
            return;
        }

        folder.mkdirs();

        if (!folder.isDirectory() || !UIUtils.openFolder(folder))
        {
            this.getContext().notifyError(L10n.lang("bbspp.ui.preset.open_folder_failed").format(folder.getAbsolutePath()));
        }
    }

    @Unique
    private void bbspp_cml$removeEntry()
    {
        String key = this.entries.list.getCurrentFirst();

        if (key == null || key.isEmpty())
        {
            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(UIKeys.GENERAL_REMOVE, UIKeys.PANELS_MODALS_REMOVE, (confirm) ->
        {
            if (confirm)
            {
                PresetDataOperations.removeData(this.manager, this.group, key);
                this.bbspp_cml$refreshPresets();
            }
        }));
    }

    @Unique
    private void bbspp_cml$renameEntry()
    {
        String key = this.entries.list.getCurrentFirst();

        if (key == null || key.isEmpty())
        {
            return;
        }

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(UIKeys.GENERAL_RENAME, UIKeys.PANELS_MODALS_RENAME, (newKey) ->
        {
            PresetDataOperations.renameData(this.manager, this.group, key, newKey);
            this.bbspp_cml$refreshPresets();
        });

        panel.text.setText(key);
        panel.text.filename();

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    @Unique
    private void bbspp_cml$refreshPresets()
    {
        this.data = this.manager.getData(this.group);
        this.entries.search.setText("");
        this.fillPoses();
    }
}
