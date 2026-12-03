package gbeic.bbsplusplus.client.title;

import gbeic.bbsplusplus.settings.CubedAddonState;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class TitleMenuButtons
{
    static final String IMPORT_KEY = "bbspp.title.asset_import";
    private static final String PLUGINS_KEY = "button.plugins-menu.title";
    private static final TextureRegion BBS_ICON = new TextureRegion(Identifier.tryParse("bbs:assets/textures/icon.png"), 16);
    private static final TextureRegion PLUGINS_ICON = new TextureRegion(Identifier.tryParse("plugins-menu:textures/gui/title_menu.png"), 12);
    private static final TextureRegion IMPORT_ICON = TextureRegion.fromAtlas(Icons.DOWNLOAD);
    private static final int GAP = 4;

    private TitleMenuButtons()
    {}

    public static void register()
    {
        boolean pluginsLoaded = FabricLoader.getInstance().isModLoaded("plugins-menu");
        Identifier layout = Identifier.tryParse("bbspp:title_menu_layout");
        ScreenEvents.AFTER_INIT.addPhaseOrdering(Event.DEFAULT_PHASE, layout);
        if (pluginsLoaded)
        {
            ScreenEvents.AFTER_INIT.addPhaseOrdering(Identifier.tryParse("plugins-menu:title_menu_layout"), layout);
        }
        ScreenEvents.AFTER_INIT.register(layout, (client, screen, width, height) ->
        {
            if (screen instanceof TitleScreen title)
            {
                install(client, title, pluginsLoaded);
            }
        });
    }

    private static void install(MinecraftClient client, TitleScreen title, boolean pluginsLoaded)
    {
        List<ClickableWidget> buttons = Screens.getButtons(title);
        for (ClickableWidget button : List.copyOf(buttons))
        {
            if (button instanceof Shortcut shortcut)
            {
                if (shortcut.owner != null)
                {
                    shortcut.owner.detach(buttons);
                }
                else
                {
                    if (title.getFocused() == shortcut) title.setFocused(null);
                    buttons.remove(shortcut);
                }
            }
        }
        ClickableWidget language = buttons.stream().filter(button -> hasKey(button, "narrator.button.language")
            || hasKey(button, "options.language")).findFirst().orElse(null);
        if (language == null)
        {
            return;
        }

        int menuX = language.getX() + language.getWidth() + GAP;
        int rowY = buttons.stream().filter(button -> button.visible && button.getX() == menuX
            && button.getWidth() > language.getWidth() && button.getY() + button.getHeight() <= language.getY())
            .mapToInt(ClickableWidget::getY).max().orElse(language.getY() - language.getHeight() - GAP);
        Bounds slot = new Bounds(language.getX(), rowY, language.getWidth(), language.getHeight());
        if (pluginsLoaded)
        {
            var matches = buttons.stream().filter(button -> button instanceof ButtonWidget && button.visible
                && hasKey(button, PLUGINS_KEY) && slot.equals(Bounds.of(button))).toList();
            if (matches.size() == 1)
            {
                new Group(client, title, buttons, (ButtonWidget) matches.get(0), slot);
                return;
            }
        }

        Bounds standalone = freeSlot(slot, title.width, buttons);
        if (standalone != null)
        {
            Shortcut entry = new Shortcut(standalone, Text.translatable(IMPORT_KEY), IMPORT_ICON,
                () -> TitleAssetImportMenu.open(title));
            buttons.add(entry);
            entry.available(CubedAddonState.isEnabled());
            ScreenEvents.beforeRender(title).register((screen, context, x, y, delta) ->
            {
                if (!CubedAddonState.isEnabled() && title.getFocused() == entry) title.setFocused(null);
                entry.available(CubedAddonState.isEnabled());
            });
        }
    }

    private static Bounds freeSlot(Bounds slot, int width, List<ClickableWidget> buttons)
    {
        for (Bounds candidate : List.of(slot, slot.shift(-slot.width() - GAP, 0), slot.shift(0, -slot.height() - GAP),
            slot.shift(slot.width() + GAP, -slot.height() - GAP)))
        {
            if (candidate.x() >= 0 && candidate.right() <= width && candidate.y() >= 0
                && buttons.stream().noneMatch(button -> button.visible && candidate.overlaps(Bounds.of(button))))
            {
                return candidate;
            }
        }
        return null;
    }

    private static boolean hasKey(ClickableWidget button, String key)
    {
        return button.getMessage().getContent() instanceof TranslatableTextContent text && text.getKey().equals(key);
    }

    record TextureRegion(Identifier texture, int u, int v, int width, int height, int textureWidth, int textureHeight)
    {
        TextureRegion(Identifier texture, int size)
        {
            this(texture, 0, 0, size, size, size, size);
        }

        static TextureRegion fromAtlas(Icon icon)
        {
            return new TextureRegion(Identifier.tryParse("bbs:assets/" + icon.texture.path),
                icon.x, icon.y, icon.w, icon.h, icon.textureW, icon.textureH);
        }
    }

    private record Bounds(int x, int y, int width, int height)
    {
        static Bounds of(ClickableWidget widget)
        {
            return new Bounds(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
        }

        int right() { return this.x + this.width; }
        int bottom() { return this.y + this.height; }

        Bounds shift(int dx, int dy)
        {
            return new Bounds(this.x + dx, this.y + dy, this.width, this.height);
        }

        boolean contains(double mouseX, double mouseY)
        {
            return mouseX >= this.x && mouseX < this.right() && mouseY >= this.y && mouseY < this.bottom();
        }

        boolean overlaps(Bounds other)
        {
            return this.x < other.right() && this.right() > other.x && this.y < other.bottom() && this.bottom() > other.y;
        }
    }

    private static final class Shortcut extends TitleMenuInput.IconButton
    {
        Group owner;

        Shortcut(Bounds bounds, net.minecraft.text.Text label, TextureRegion icon, Runnable action)
        {
            super(bounds.x(), bounds.y(), bounds.width(), bounds.height(), label, icon, button -> action.run());
            this.setTooltip(Tooltip.of(label));
        }

        void available(boolean available)
        {
            this.visible = available;
            this.active = available;
        }
    }

    private static final class Group
    {
        private final MinecraftClient client;
        private final TitleScreen title;
        private final ButtonWidget original;
        private final boolean originalActive;
        private final Shortcut primary;
        private final Shortcut plugins;
        private final Shortcut assets;
        private final Bounds region;
        private boolean expanded;
        private boolean dismissed;
        private double mouseX = -1;
        private double mouseY = -1;

        Group(MinecraftClient client, TitleScreen title, List<ClickableWidget> buttons, ButtonWidget original, Bounds slot)
        {
            this.client = client;
            this.title = title;
            this.original = original;
            this.originalActive = original.active;
            Text mainLabel = Text.literal("BBS");
            Text pluginsLabel = Text.translatable(PLUGINS_KEY);
            Text assetsLabel = Text.translatable(IMPORT_KEY);
            int step = slot.width() + GAP;
            boolean expandLeft = slot.x() >= 2 * step;
            int dx = expandLeft ? -step : 0;
            int dy = expandLeft ? 0 : -slot.height() - GAP;
            Bounds pluginsSlot = slot.shift(dx, dy);
            Bounds assetsSlot = pluginsSlot.shift(dx, dy);
            this.region = new Bounds(assetsSlot.x(), assetsSlot.y(), slot.right() - assetsSlot.x(),
                slot.bottom() - assetsSlot.y());
            this.primary = new Shortcut(slot, mainLabel, BBS_ICON, () ->
            {
                this.dismissed = false;
                this.showChildren(CubedAddonState.isEnabled());
            });
            this.primary.owner = this;
            TextureRegion pluginIcon = client.getResourceManager().getResource(PLUGINS_ICON.texture()).isPresent()
                ? PLUGINS_ICON : TextureRegion.fromAtlas(Icons.GEAR);
            this.plugins = new Shortcut(pluginsSlot, pluginsLabel, pluginIcon, () -> TitleMenuInput.press(original));
            this.assets = new Shortcut(assetsSlot, assetsLabel, IMPORT_ICON, () -> TitleAssetImportMenu.open(title));
            buttons.addAll(buttons.indexOf(original) + 1, List.of(this.primary, this.plugins, this.assets));
            this.update();
            ScreenEvents.beforeRender(title).register((screen, context, x, y, delta) ->
            {
                this.mouseX = x;
                this.mouseY = y;
                this.update();
            });
            TitleMenuInput.register(title, this::mouseClicked, this::allowKey, this::update);
        }

        void detach(List<ClickableWidget> buttons)
        {
            if (this.hasFocus()) this.title.setFocused(null);
            buttons.removeAll(List.of(this.primary, this.plugins, this.assets));
            this.original.visible = true;
            this.original.active = this.originalActive;
        }

        private boolean hasFocus()
        {
            var focus = this.title.getFocused();
            return focus == this.primary || focus == this.plugins || focus == this.assets;
        }

        private void update()
        {
            boolean enabled = CubedAddonState.isEnabled();
            this.original.visible = !enabled;
            this.original.active = !enabled && this.originalActive;
            if (enabled && this.title.getFocused() == this.original) this.title.setFocused(this.primary);
            if (!enabled && this.hasFocus()) this.title.setFocused(this.original);
            this.primary.available(enabled);
            boolean keyboard = this.hasFocus() && this.client.getNavigationType().isKeyboard();
            boolean inRegion = this.region.contains(this.mouseX, this.mouseY);
            if (!inRegion && !keyboard) this.dismissed = false;
            boolean hover = this.primary.isMouseOver(this.mouseX, this.mouseY) || this.expanded && inRegion;
            this.showChildren(enabled && !this.dismissed && (hover || keyboard));
        }

        private void mouseClicked(double x, double y)
        {
            if (this.expanded && !this.region.contains(x, y))
            {
                if (this.hasFocus()) this.title.setFocused(null);
                this.dismissed = true;
                this.showChildren(false);
            }
        }

        private boolean allowKey(int key)
        {
            if (key != GLFW.GLFW_KEY_ESCAPE || !this.expanded)
            {
                return true;
            }
            if (this.hasFocus()) this.title.setFocused(this.primary);
            this.dismissed = true;
            this.showChildren(false);
            return false;
        }

        private void showChildren(boolean show)
        {
            this.expanded = show;
            this.plugins.available(show);
            this.assets.available(show);
        }
    }
}
