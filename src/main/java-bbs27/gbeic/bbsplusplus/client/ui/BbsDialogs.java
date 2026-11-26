package gbeic.bbsplusplus.client.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;

import java.util.function.Consumer;

public final class BbsDialogs
{
    private BbsDialogs()
    {}

    public static void openPrompt(UIContext context, IKey title, IKey message, String initialText,
        boolean filename, Consumer<String> onConfirm)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(title, message, onConfirm);

        prompt.text.setText(initialText);

        if (filename)
        {
            prompt.text.filename();
        }

        UIOverlay.addOverlay(context, prompt);
    }

    public static void openOverlay(UIContext context, UIOverlayPanel panel, int width, int height)
    {
        UIOverlay.addOverlay(context, panel, width, height);
    }

    public static void openOverlay(UIContext context, UIOverlayPanel panel, int width, float height)
    {
        UIOverlay.addOverlay(context, panel, width, height);
    }

    public static void openOverlay(UIContext context, UIOverlayPanel panel, float width, float height)
    {
        UIOverlay.addOverlay(context, panel, width, height);
    }
}
