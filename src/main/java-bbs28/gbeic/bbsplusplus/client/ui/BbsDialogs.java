package gbeic.bbsplusplus.client.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UIPromptPopup;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

import java.util.function.Consumer;

public final class BbsDialogs
{
    private BbsDialogs()
    {}

    public static void openPrompt(UIContext context, IKey title, IKey message, String initialText,
        boolean filename, Consumer<String> onConfirm)
    {
        UIPromptPopup prompt = new UIPromptPopup(title, message, onConfirm);

        prompt.text.setText(initialText);

        if (filename)
        {
            prompt.text.filename();
        }

        context.replaceContextMenu(prompt);
    }

    public static void openOverlay(UIContext context, UIOverlayPanel panel, int width, int height)
    {
        panel.w(width).h(height);
        UIOverlay.addOverlay(context, panel);
    }

    public static void openOverlay(UIContext context, UIOverlayPanel panel, int width, float height)
    {
        panel.w(width).h(height);
        UIOverlay.addOverlay(context, panel);
    }

    public static void openOverlay(UIContext context, UIOverlayPanel panel, float width, float height)
    {
        panel.w(width).h(height);
        UIOverlay.addOverlay(context, panel);
    }
}
