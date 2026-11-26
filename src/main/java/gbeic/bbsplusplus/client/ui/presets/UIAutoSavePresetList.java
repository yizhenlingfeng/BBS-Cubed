package gbeic.bbsplusplus.client.ui.presets;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Status;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class UIAutoSavePresetList extends UIStringList
{
    private static final LabelTooltip ACTIVE = tooltip("active");
    private static final LabelTooltip QUEUED = tooltip("queued");
    private static final LabelTooltip WRITING = tooltip("writing");
    private static final LabelTooltip FAILED = tooltip("failed");

    private final Function<String, Status> status;
    private LabelTooltip rowTooltip;

    public UIAutoSavePresetList(Consumer<List<String>> pick, Function<String, Status> status)
    {
        super(pick);
        this.status = status;
    }

    private static LabelTooltip tooltip(String status)
    {
        return new LabelTooltip(L10n.lang("bbspp.ui.preset.auto_save_" + status), Direction.BOTTOM);
    }

    @Override
    public void render(UIContext context)
    {
        this.rowTooltip = null;
        super.render(context);
    }

    @Override
    protected void renderElementPart(UIContext context, String name, int index, int x, int y, boolean hover, boolean selected)
    {
        Status state = this.status.apply(name);
        if (state == null)
        {
            super.renderElementPart(context, name, index, x, y, hover, selected);
            return;
        }

        Icon icon = state == Status.QUEUED || state == Status.WRITING ? Icons.REFRESH : Icons.SAVED;
        int color = switch (state)
        {
            case ACTIVE -> Colors.GREEN;
            case QUEUED, WRITING -> Colors.YELLOW;
            case FAILED -> Colors.RED;
        };
        int height = this.scroll.scrollItemSize;
        int scrollbarWidth = this.scroll.scrollbar && this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0;
        int iconRight = x + this.area.w - scrollbarWidth - 4;
        int iconLeft = iconRight - icon.w;
        context.batcher.icon(icon, Colors.A100 | color, iconLeft, y + height / 2F, 0F, 0.5F);

        FontRenderer font = context.batcher.getFont();
        int textX = x + this.rowContentX(name);
        int textY = y + (height - font.getHeight()) / 2;
        String label = font.limitToWidth(name, Math.max(0, iconLeft - textX - 4));
        context.batcher.textShadow(label, textX, textY, RowStyle.textColor(hover || selected));

        if (hover && context.mouseX() >= iconLeft && context.mouseX() < iconRight)
        {
            this.rowTooltip = switch (state)
            {
                case ACTIVE -> ACTIVE;
                case QUEUED -> QUEUED;
                case WRITING -> WRITING;
                case FAILED -> FAILED;
            };
            context.tooltip.set(context, this);
            context.tooltip.area.set(context.globalX(iconLeft), context.globalY(y), icon.w, height);
        }
    }

    @Override
    public void renderTooltip(UIContext context, Area area)
    {
        context.tooltip.render(this.rowTooltip, context);
    }
}
