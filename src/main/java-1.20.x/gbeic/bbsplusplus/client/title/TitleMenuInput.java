package gbeic.bbsplusplus.client.title;

import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.function.BiConsumer;
import java.util.function.IntPredicate;

final class TitleMenuInput
{
    private TitleMenuInput()
    {}

    static void register(TitleScreen screen, BiConsumer<Double, Double> mouse, IntPredicate key, Runnable afterKey)
    {
        ScreenMouseEvents.beforeMouseClick(screen).register((current, x, y, button) -> mouse.accept(x, y));
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, code, scan, modifiers) -> key.test(code));
        ScreenKeyboardEvents.afterKeyPress(screen).register((current, code, scan, modifiers) -> afterKey.run());
    }

    static void press(ButtonWidget button)
    {
        button.onPress();
    }

    static class IconButton extends ButtonWidget
    {
        private static final int ICON_SIZE = 12;
        private final Identifier icon;

        IconButton(int x, int y, int width, int height, Text label, Identifier icon, PressAction action)
        {
            super(x, y, width, height, label, action, DEFAULT_NARRATION_SUPPLIER);
            this.icon = icon;
        }

        @Override
        public void drawMessage(DrawContext context, TextRenderer renderer, int color)
        {
            int x = this.getX() + (this.getWidth() - ICON_SIZE) / 2;
            int y = this.getY() + (this.getHeight() - ICON_SIZE) / 2;
            context.setShaderColor(1F, 1F, 1F, this.alpha);
            context.drawTexture(this.icon, x, y, 0F, 0F, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
            context.setShaderColor(1F, 1F, 1F, 1F);
        }
    }
}
