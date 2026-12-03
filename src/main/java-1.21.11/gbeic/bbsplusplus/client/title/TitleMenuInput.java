package gbeic.bbsplusplus.client.title;

import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.math.ColorHelper;
import org.lwjgl.glfw.GLFW;

import java.util.function.BiConsumer;
import java.util.function.IntPredicate;

final class TitleMenuInput
{
    private TitleMenuInput()
    {}

    static void register(TitleScreen screen, BiConsumer<Double, Double> mouse, IntPredicate key, Runnable afterKey)
    {
        ScreenMouseEvents.beforeMouseClick(screen).register((current, click) -> mouse.accept(click.x(), click.y()));
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, input) -> key.test(input.key()));
        ScreenKeyboardEvents.afterKeyPress(screen).register((current, input) -> afterKey.run());
    }

    static void press(ButtonWidget button)
    {
        button.onPress(new KeyInput(GLFW.GLFW_KEY_ENTER, 0, 0));
    }

    static class IconButton extends ButtonWidget
    {
        private final TitleMenuButtons.TextureRegion icon;

        IconButton(int x, int y, int width, int height, net.minecraft.text.Text label, TitleMenuButtons.TextureRegion icon, PressAction action)
        {
            super(x, y, width, height, label, action, DEFAULT_NARRATION_SUPPLIER);
            this.icon = icon;
        }

        @Override
        protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta)
        {
            this.drawButton(context);
            int x = this.getX() + (this.getWidth() - this.icon.width()) / 2;
            int y = this.getY() + (this.getHeight() - this.icon.height()) / 2;
            context.drawTexture(RenderPipelines.GUI_TEXTURED, this.icon.texture(), x, y, this.icon.u(), this.icon.v(),
                this.icon.width(), this.icon.height(), this.icon.textureWidth(), this.icon.textureHeight(), ColorHelper.getWhite(this.alpha));
        }
    }
}
