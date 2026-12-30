package cf.avicia.avomod2.itemtally;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A centered panel with a scrolling list, in the style of the item info panel. */
abstract class TallyListScreen extends Screen {
    static final int LABEL = 0xFF8A8A9A, TEXT = 0xFFE0E0E0, LINK = 0xFF55FFFF, WARNING = 0xFFFFE066, GOOD = 0xFF7BE07B;
    private static final int PANEL_WIDTH = 350, PADDING = 8, HEADER_HEIGHT = 36, FOOTER_HEIGHT = 14, ROW_HEIGHT = 24, LABEL_HEIGHT = 16;
    private static final int BACKGROUND = 0xF0100A14, BORDER = 0xFF4A4A5A;

    /**
     * @param count what to draw on the icon, or null
     * @param item  the saved item to show the tooltip of, or null
     */
    record Row(@Nullable ItemStack icon, @Nullable String count, Component text, @Nullable Component detail, @Nullable String link, @Nullable Runnable action, @Nullable TallyItem item) {
        static Row label(String text) {
            return new Row(null, null, Component.literal(text.toUpperCase(java.util.Locale.ROOT)).withColor(LABEL), null, null, null, null);
        }

        static Row text(Component text, Component detail) {
            return new Row(null, null, text, detail, null, null, null);
        }

        int height() {
            return detail == null && icon == null ? LABEL_HEIGHT : ROW_HEIGHT;
        }
    }

    private record Hitbox(int x1, int y1, int x2, int y2, Runnable action) {}

    protected final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private final List<Hitbox> hitboxes = new ArrayList<>();
    private int panelX, panelY, panelHeight, contentTop, contentBottom, scroll = 0;
    private TallyView shown;
    protected int tooltipPage = 0;

    TallyListScreen(Screen parent, Component title) {
        super(title);
        this.parent = parent;
    }

    /** The rows for the current state of the tally. */
    abstract List<Row> rows(TallyView view);

    abstract Component heading();

    abstract Component subheading();

    abstract ItemStack headingIcon();

    /** The line at the bottom. */
    abstract Component hint(@Nullable TallyItem hovered);

    @Override
    public void init() {
        super.init();
        shown = ItemTally.view();
        rows.clear();
        rows.addAll(rows(shown));
        int content = rows.stream().mapToInt(Row::height).sum();
        panelHeight = Math.min(HEADER_HEIGHT + content + PADDING * 2 + FOOTER_HEIGHT, height - 20);
        panelX = (width - PANEL_WIDTH) / 2;
        panelY = (height - panelHeight) / 2;
        contentTop = panelY + HEADER_HEIGHT + PADDING / 2;
        contentBottom = panelY + panelHeight - PADDING / 2 - FOOTER_HEIGHT;
        scroll = Math.clamp(scroll, 0, maxScroll());
    }

    @Override
    public void tick() {
        if (ItemTally.view() != shown) rebuildWidgets();
    }

    private int maxScroll() {
        return Math.max(0, rows.stream().mapToInt(Row::height).sum() - (contentBottom - contentTop));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        super.extractBackground(context);
        context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + panelHeight, BACKGROUND);
        context.outline(panelX, panelY, PANEL_WIDTH, panelHeight, BORDER);
        context.horizontalLine(panelX + PADDING, panelX + PANEL_WIDTH - PADDING - 1, panelY + HEADER_HEIGHT, 0x40FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        super.extractRenderState(context);
        int mouseX = context.mouseX(), mouseY = context.mouseY();
        hitboxes.clear();
        int right = panelX + PANEL_WIDTH - PADDING;
        context.item(headingIcon(), panelX + PADDING, panelY + PADDING + 2);
        int textX = panelX + PADDING + 22;
        int headingRight = link(context, "×", this::onClose, right, panelY + PADDING, mouseX, mouseY) - 8;
        context.text(font, fitted(heading(), headingRight - textX), textX, panelY + PADDING, 0xFFFFFFFF);
        context.text(font, fitted(subheading(), right - textX), textX, panelY + PADDING + 12, LABEL);

        TallyItem hovered = null;
        context.enableScissor(panelX, contentTop, panelX + PANEL_WIDTH, contentBottom);
        int y = contentTop - scroll;
        for (Row row : rows) {
            int rowHeight = row.height();
            if (y + rowHeight > contentTop && y < contentBottom) {
                boolean mouseOver = mouseX >= panelX && mouseX < panelX + PANEL_WIDTH && mouseY >= Math.max(y, contentTop) && mouseY < Math.min(y + rowHeight, contentBottom);
                if (mouseOver && row.item() != null) {
                    context.fill(panelX + 2, y, panelX + PANEL_WIDTH - 4, y + rowHeight, 0x18FFFFFF);
                    hovered = row.item();
                }
                int x = panelX + PADDING;
                if (row.icon() != null) {
                    context.item(row.icon(), x, y + 3);
                    if (row.count() != null) context.itemDecorations(font, row.icon(), x, y + 3, row.count());
                    x += 24;
                }
                int textRight = right;
                if (row.link() != null) textRight = link(context, row.link(), row.action(), right, y + 8, mouseX, mouseY) - 8;
                context.text(font, fitted(row.text(), textRight - x), x, y + (rowHeight == LABEL_HEIGHT ? 5 : 2), TEXT);
                if (row.detail() != null) context.text(font, fitted(row.detail(), textRight - x), x, y + 12, LABEL);
            }
            y += rowHeight;
        }
        context.disableScissor();
        if (maxScroll() > 0) {
            int track = contentBottom - contentTop, thumb = Math.max(10, track * track / (track + maxScroll()));
            int thumbY = contentTop + (track - thumb) * scroll / maxScroll();
            context.fill(panelX + PANEL_WIDTH - 3, thumbY, panelX + PANEL_WIDTH - 1, thumbY + thumb, 0x80FFFFFF);
        }
        context.text(font, fitted(hint(hovered), PANEL_WIDTH - 2 * PADDING), panelX + PADDING, panelY + panelHeight - FOOTER_HEIGHT + 1, LABEL);
        if (hovered != null && hovered.data() != null && hovered.data().hasTooltip()) {
            int page = hovered.data().paged ? tooltipPage : 0;
            ItemStack stack = hovered.data().hasPage(page) ? ItemTally.stack(hovered.data(), page) : null;
            if (stack != null) context.setTooltipForNextFrame(font, stack, mouseX, mouseY);
        }
    }

    /** Draws a link right-aligned, returns its left edge. */
    private int link(GuiGraphicsExtractor context, String label, Runnable action, int right, int y, int mouseX, int mouseY) {
        int x = right - font.width(label);
        boolean inContent = y > panelY + HEADER_HEIGHT;
        int top = inContent ? Math.max(y - 2, contentTop) : y - 2, bottom = inContent ? Math.min(y + 10, contentBottom) : y + 10;
        boolean hovered = mouseX >= x - 2 && mouseX <= right + 2 && mouseY >= top && mouseY <= bottom;
        context.text(font, hovered ? Component.literal(label).withStyle(ChatFormatting.UNDERLINE) : Component.literal(label), x, y, hovered ? 0xFFFFFFFF : LINK);
        if (bottom > top) hitboxes.add(new Hitbox(x - 2, top, right + 2, bottom, action));
        return x;
    }

    private FormattedCharSequence fitted(Component text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text.getVisualOrderText();
        FormattedText trimmed = font.substrByWidth(text, maxWidth - font.width("…"));
        return Language.getInstance().getVisualOrder(FormattedText.composite(trimmed, Component.literal("…")));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (Hitbox h : List.copyOf(hitboxes)) {
                if (click.x() >= h.x1() && click.x() <= h.x2() && click.y() >= h.y1() && click.y() <= h.y2()) {
                    h.action().run();
                    return true;
                }
            }
            if (click.x() < panelX || click.x() > panelX + PANEL_WIDTH || click.y() < panelY || click.y() > panelY + panelHeight) {
                onClose();
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.clamp(scroll - Math.round(verticalAmount * ROW_HEIGHT * 1.5), 0, maxScroll());
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
