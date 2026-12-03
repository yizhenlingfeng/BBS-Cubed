package gbeic.bbsplusplus.client.title;

import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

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
        private final TitleMenuButtons.TextureRegion icon;

        IconButton(int x, int y, int width, int height, Text label, TitleMenuButtons.TextureRegion icon, PressAction action)
        {
            super(x, y, width, height, label, action, DEFAULT_NARRATION_SUPPLIER);
            this.icon = icon;
        }

        @Override
        public void drawMessage(DrawContext context, TextRenderer renderer, int color)
        {
            int x = this.getX() + (this.getWidth() - this.icon.width()) / 2;
            int y = this.getY() + (this.getHeight() - this.icon.height()) / 2;
            context.setShaderColor(1F, 1F, 1F, this.alpha);
            context.drawTexture(this.icon.texture(), x, y, this.icon.u(), this.icon.v(),
                this.icon.width(), this.icon.height(), this.icon.textureWidth(), this.icon.textureHeight());
            context.setShaderColor(1F, 1F, 1F, 1F);
        }
    }
}
