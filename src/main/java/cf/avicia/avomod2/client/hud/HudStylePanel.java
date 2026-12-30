package cf.avicia.avomod2.client.hud;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** The settings of the element selected in the {@link HudEditor}: one row per option, changed right in the row. */
class HudStylePanel {
    static final int WIDTH = 190;
    private static final int DEFAULT_TOP = 32, MARGIN = 6, HEADER_H = 18, ROW_H = 15, FOOTER_H = 26;
    /** The colour picker under an opened colour row: saturation/value square, hue strip, opacity strip, hex field. */
    private static final int PICKER_H = 78, SQUARE_W = 100, SQUARE_H = 54, STRIP_W = 10, PICKER_X = 8;
    private static final int HUE_X = PICKER_X + SQUARE_W + 6, ALPHA_X = HUE_X + STRIP_W + 6;
    /** The part of a row, from the right, that opens the colour picker of a part that can also be turned off. */
    private static final int SWATCH_CLICK_W = 36;
    private static final int FOUND_MS = 900;
    private static final int LABEL = 0xFFDDDDDD, CHANGED = 0xFFFFFFFF, VALUE = 0xFFFFFF55;

    private enum Drag { NONE, PANEL, SLIDER, SQUARE, HUE, OPACITY }

    /** A row of the panel; the option is null for on/off and the reset button. */
    private record Row(RowKind kind, HudOption option, int y, int height) {}

    private enum RowKind { ENABLED, OPTION, RESET }

    private final HudEditor editor;
    private final Font font = Minecraft.getInstance().font;
    private final EditBox hex = new EditBox(font, 0, 0, 74, 14, Component.literal("Colour"));
    private HudElement hud;
    private int x, top = DEFAULT_TOP, scroll = 0;
    /** Dragged there by its header; it then stays there instead of moving out of the way by itself. */
    private boolean placed = false;
    private double grabX, grabY;
    /** The option just clicked in the preview; its row lights up for a moment. */
    private String found = null;
    private long foundAtMs = 0;
    private Drag drag = Drag.NONE;
    private HudOption.Slider draggedSlider;

    /** The colour being edited. Hue and saturation are kept here because black and grey don't have them. */
    private HudOption.Paint openColor = null;
    private float hue, saturation, value;
    private int opacity;
    private boolean writingHex = false;

    HudStylePanel(HudEditor editor) {
        this.editor = editor;
        hex.setMaxLength(9);
        hex.setResponder(this::onHexTyped);
    }

    /** @param onRight which side of the screen, so it doesn't cover the element */
    void open(HudElement element, boolean onRight) {
        if (!placed) x = onRight ? editor.width - WIDTH - MARGIN : MARGIN;
        if (element != hud) {
            hud = element;
            scroll = 0;
            openColor = null;
            unfocus();
        } else if (openColor != null) {
            openColor(openColor);
        }
        scroll(0);
        keepOnScreen();
    }

    private void keepOnScreen() {
        x = Math.clamp(x, 0, Math.max(0, editor.width - WIDTH));
        top = Math.clamp(top, 0, Math.max(0, editor.height - HEADER_H - viewHeight() - FOOTER_H));
    }

    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        int y = 0;
        rows.add(new Row(RowKind.ENABLED, null, y, ROW_H));
        y += ROW_H;
        for (HudOption option : hud.options) {
            int rowHeight = openColor != null && colorOf(option) == openColor ? ROW_H + PICKER_H : ROW_H;
            rows.add(new Row(RowKind.OPTION, option, y, rowHeight));
            y += rowHeight;
        }
        rows.add(new Row(RowKind.RESET, null, y, ROW_H));
        return rows;
    }

    /** The colour of the option that the picker can change, or null. */
    private static HudOption.Paint colorOf(HudOption option) {
        return option instanceof HudOption.Paint paint ? paint : option instanceof HudOption.Part part ? part.color() : null;
    }

    private int contentHeight() {
        Row last = rows().getLast();
        return last.y + last.height;
    }

    private int viewHeight() {
        return Math.min(contentHeight(), editor.height - DEFAULT_TOP - MARGIN - HEADER_H - FOOTER_H);
    }

    private int viewTop() {
        return top + HEADER_H;
    }

    private int bottom() {
        return viewTop() + viewHeight() + FOOTER_H;
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + WIDTH && mouseY >= top && mouseY < bottom();
    }

    void scroll(double amount) {
        scroll = Math.clamp(scroll - Math.round(amount * ROW_H), 0, Math.max(0, contentHeight() - viewHeight()));
    }

    /** Scrolls to an option's row and lights it up. */
    void find(String optionId) {
        found = optionId;
        foundAtMs = System.currentTimeMillis();
        for (Row row : rows()) {
            if (row.option == null || !row.option.id().equals(optionId)) continue;
            if (row.y < scroll) scroll = row.y;
            else if (row.y + ROW_H > scroll + viewHeight()) scroll = row.y + ROW_H - viewHeight();
        }
        scroll(0);
    }

    /** The option whose row is under the mouse, or null. */
    HudOption optionAt(double mouseX, double mouseY) {
        if (drag != Drag.NONE || !contains(mouseX, mouseY) || mouseY < viewTop() || mouseY >= viewTop() + viewHeight()) return null;
        for (Row row : rows()) {
            int y = viewTop() + row.y - scroll;
            if (mouseY >= y && mouseY < y + ROW_H) return row.option;
        }
        return null;
    }

    /** Next to the panel, so the tooltip doesn't cover the rows. */
    private void drawHelp(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        HudOption option = optionAt(mouseX, mouseY);
        if (option == null || option.help().isEmpty()) return;
        List<FormattedCharSequence> lines = font.split(Component.literal(option.help()), HudEditor.TOOLTIP_W);
        int width = lines.stream().mapToInt(font::width).max().orElse(0);
        // Vanilla draws it 12 to the right of the given place.
        boolean fitsRight = x + WIDTH + width + 12 < editor.width;
        g.setTooltipForNextFrame(lines, fitsRight ? x + WIDTH - 4 : x - width - 20, mouseY);
    }

    // --- drawing ---

    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int viewTop = viewTop(), viewBottom = viewTop + viewHeight();
        g.fill(x, top, x + WIDTH, bottom(), 0xFF101018);
        g.outline(x - 1, top - 1, WIDTH + 2, bottom() - top + 2, 0xFF55556A);
        g.fill(x, top, x + WIDTH, viewTop, 0xFF26263A);
        g.centeredText(font, hud.title, x + WIDTH / 2, top + 5, 0xFFFFFFFF);
        g.text(font, "◀", x + 5, top + 5, overArrow(mouseX, mouseY) < 0 ? VALUE : LABEL);
        g.text(font, "▶", x + WIDTH - 5 - font.width("▶"), top + 5, overArrow(mouseX, mouseY) > 0 ? VALUE : LABEL);

        g.enableScissor(x, viewTop, x + WIDTH, viewBottom);
        boolean inView = drag == Drag.NONE && contains(mouseX, mouseY) && mouseY >= viewTop && mouseY < viewBottom;
        for (Row row : rows()) {
            int y = viewTop + row.y - scroll;
            boolean hovered = inView && mouseY >= y && mouseY < y + ROW_H;
            if (hovered) g.fill(x, y, x + WIDTH, y + ROW_H, 0x30FFFFFF);
            long sinceFound = System.currentTimeMillis() - foundAtMs;
            if (row.option != null && row.option.id().equals(found) && sinceFound < FOUND_MS) {
                g.fill(x, y, x + WIDTH, y + ROW_H, (int) (0xA0 * (1 - sinceFound / (float) FOUND_MS)) << 24 | 0xFFFF55);
            }
            switch (row.kind) {
                case ENABLED -> drawRow(g, "Shown", hud.enabled() ? "§aOn" : "§cOff", y, true);
                case RESET -> g.centeredText(font, "Reset this element", x + WIDTH / 2, y + 4, hovered ? VALUE : 0xFFFF8888);
                case OPTION -> drawOption(g, row.option, y);
            }
        }
        g.disableScissor();

        int contentHeight = contentHeight(), viewHeight = viewHeight();
        if (contentHeight > viewHeight) {
            int barHeight = Math.max(8, viewHeight * viewHeight / contentHeight);
            int barY = viewTop + (viewHeight - barHeight) * scroll / (contentHeight - viewHeight);
            g.fill(x + WIDTH - 2, barY, x + WIDTH, barY + barHeight, 0xFF8888A0);
        }
        drawHelp(g, mouseX, mouseY);
        g.centeredText(font, "§8Right-click a row: default", x + WIDTH / 2, viewBottom + 4, 0xFFFFFFFF);
        g.centeredText(font, "§8Arrow keys: move by 1 pixel", x + WIDTH / 2, viewBottom + 14, 0xFFFFFFFF);
    }

    private void drawRow(GuiGraphicsExtractor g, String label, String value, int y, boolean changed) {
        g.text(font, label, x + 6, y + 4, changed ? CHANGED : LABEL);
        g.text(font, value, x + WIDTH - 6 - font.width(value), y + 4, VALUE);
    }

    private void drawOption(GuiGraphicsExtractor g, HudOption option, int y) {
        boolean changed = HudStore.style(hud.key, option.id()) != null
                || option instanceof HudOption.Part part && HudStore.style(hud.key, part.shown().id()) != null;
        switch (option) {
            case HudOption.Toggle toggle -> drawRow(g, toggle.label(), hud.on(toggle.id()) ? "§aOn" : "§cOff", y, changed);
            case HudOption.Choice choice -> drawRow(g, choice.label(), hud.choice(choice.id()), y, changed);
            case HudOption.Slider slider -> {
                float current = hud.number(slider.id());
                float fraction = (current - slider.min()) / (slider.max() - slider.min());
                g.fill(x + 3, y + 1, x + WIDTH - 3, y + ROW_H - 1, 0x40000000);
                g.fill(x + 3, y + 1, x + 3 + Math.round((WIDTH - 6) * fraction), y + ROW_H - 1, 0x806070C0);
                drawRow(g, slider.label(), slider.step() >= 1 ? slider.write(current) : Math.round(current * 100) + "%", y, changed);
            }
            case HudOption.Paint paint -> {
                g.text(font, paint.label(), x + 6, y + 4, changed ? CHANGED : LABEL);
                drawSwatch(g, paint, y);
            }
            case HudOption.Part part -> {
                boolean on = hud.on(part.id());
                g.text(font, part.label(), x + 6, y + 4, !on ? 0xFF777777 : changed ? CHANGED : LABEL);
                String value = on ? "§aOn" : "§cOff";
                int right = x + WIDTH - (part.color() == null ? 6 : SWATCH_CLICK_W);
                g.text(font, value, right - font.width(value), y + 4, VALUE);
                if (part.color() != null) drawSwatch(g, part.color(), y);
            }
        }
    }

    private void drawSwatch(GuiGraphicsExtractor g, HudOption.Paint paint, int y) {
        int right = x + WIDTH - 6;
        checkerboard(g, right - 24, y + 3, 24, 9);
        g.fill(right - 24, y + 3, right, y + 12, hud.color(paint.id()));
        g.outline(right - 25, y + 2, 26, 11, paint == openColor ? VALUE : 0xFF8888A0);
        if (paint == openColor) drawPicker(g, y + ROW_H);
    }

    private void drawPicker(GuiGraphicsExtractor g, int y) {
        int squareX = x + PICKER_X, pickerTop = y + 2;
        for (int i = 0; i < SQUARE_W; i++) {
            int bright = Color.HSBtoRGB(hue, i / (float) (SQUARE_W - 1), 1);
            g.fillGradient(squareX + i, pickerTop, squareX + i + 1, pickerTop + SQUARE_H, bright, 0xFF000000);
        }
        int dotX = squareX + Math.round(saturation * (SQUARE_W - 1)), dotY = pickerTop + Math.round((1 - value) * (SQUARE_H - 1));
        g.outline(dotX - 2, dotY - 2, 5, 5, 0xFF000000);
        g.outline(dotX - 1, dotY - 1, 3, 3, 0xFFFFFFFF);

        for (int i = 0; i < SQUARE_H; i++) {
            g.fill(x + HUE_X, pickerTop + i, x + HUE_X + STRIP_W, pickerTop + i + 1, Color.HSBtoRGB(i / (float) SQUARE_H, 1, 1));
        }
        marker(g, x + HUE_X, pickerTop + Math.round(hue * (SQUARE_H - 1)));

        if (openColor.transparency()) {
            int rgb = Color.HSBtoRGB(hue, saturation, value) & 0xFFFFFF;
            checkerboard(g, x + ALPHA_X, pickerTop, STRIP_W, SQUARE_H);
            g.fillGradient(x + ALPHA_X, pickerTop, x + ALPHA_X + STRIP_W, pickerTop + SQUARE_H, 0xFF000000 | rgb, rgb);
            marker(g, x + ALPHA_X, pickerTop + Math.round((1 - opacity / 255F) * (SQUARE_H - 1)));
            g.text(font, Math.round(opacity / 2.55F) + "%", x + ALPHA_X + STRIP_W + 5, pickerTop + SQUARE_H / 2 - 4, LABEL);
        }
        hex.setX(squareX);
        hex.setY(pickerTop + SQUARE_H + 4);
        hex.setTextColor(openColor.parse(hex.getValue()) == null ? 0xFFFF5555 : 0xFFFFFFFF);
        hex.extractRenderState(g);
    }

    private static void marker(GuiGraphicsExtractor g, int stripX, int y) {
        g.outline(stripX - 1, y - 1, STRIP_W + 2, 3, 0xFFFFFFFF);
    }

    /** Shows how see-through a colour on top of it is. */
    private static void checkerboard(GuiGraphicsExtractor g, int left, int top, int width, int height) {
        g.fill(left, top, left + width, top + height, 0xFFAAAAAA);
        for (int i = 0; i < width; i += 3) {
            for (int j = i / 3 % 2 * 3; j < height; j += 6) {
                g.fill(left + i, top + j, Math.min(left + i + 3, left + width), Math.min(top + j + 3, top + height), 0xFF666666);
            }
        }
    }

    // --- input ---

    /** -1 or 1 over the header's previous/next arrow, otherwise 0. */
    private int overArrow(double mouseX, double mouseY) {
        if (mouseY < top || mouseY >= viewTop() || mouseX < x || mouseX >= x + WIDTH) return 0;
        return mouseX < x + 18 ? -1 : mouseX >= x + WIDTH - 18 ? 1 : 0;
    }

    void mouseClicked(MouseButtonEvent click, boolean doubled) {
        int viewTop = viewTop();
        int arrow = overArrow(click.x(), click.y());
        if (arrow != 0) {
            editor.selectNext(arrow);
        } else if (click.y() < viewTop) {
            drag = Drag.PANEL;
            grabX = click.x() - x;
            grabY = click.y() - top;
        }
        if (click.y() < viewTop || click.y() >= viewTop + viewHeight()) {
            unfocus();
            return;
        }
        for (Row row : rows()) {
            int y = viewTop + row.y - scroll;
            if (click.y() < y || click.y() >= y + row.height) continue;
            boolean onPicker = click.y() >= y + ROW_H;
            if (!onPicker || !hex.isMouseOver(click.x(), click.y())) unfocus();
            if (onPicker) {
                clickPicker(click, doubled, y + ROW_H);
            } else if (row.kind == RowKind.ENABLED) {
                if (click.isLeftMouse()) hud.setEnabled(!hud.enabled());
            } else if (row.kind == RowKind.RESET) {
                editor.changeFinished();
                editor.changing("reset");
                HudStore.reset(hud.key);
                editor.select(hud);
            } else if (click.isRightMouse()) {
                editor.changeFinished();
                editor.changing("default");
                HudStore.clearStyle(hud.key, row.option.id());
                if (row.option instanceof HudOption.Part part) HudStore.clearStyle(hud.key, part.shown().id());
                if (openColor != null && colorOf(row.option) == openColor) openColor(openColor);
            } else {
                clickOption(row.option, click);
            }
            scroll(0);
            keepOnScreen();
            return;
        }
    }

    private void clickOption(HudOption option, MouseButtonEvent click) {
        HudOption.Paint paint = colorOf(option);
        if (paint != null && (option == paint || click.x() >= x + WIDTH - SWATCH_CLICK_W)) {
            if (paint == openColor) openColor = null;
            else openColor(paint);
            return;
        }
        editor.changeFinished();
        editor.changing(option.id());
        switch (option) {
            case HudOption.Toggle toggle -> hud.set(toggle, Boolean.toString(!hud.on(toggle.id())));
            case HudOption.Choice choice -> hud.set(choice, choice.next(hud.choice(choice.id())));
            case HudOption.Slider slider -> {
                drag = Drag.SLIDER;
                draggedSlider = slider;
                dragTo(click);
            }
            case HudOption.Part part -> hud.set(part.shown(), Boolean.toString(!hud.on(part.id())));
            case HudOption.Paint ignored -> {}
        }
    }

    private void openColor(HudOption.Paint paint) {
        openColor = paint;
        int color = hud.color(paint.id());
        readColor(color);
        writeHex(color);
    }

    private void readColor(int color) {
        float[] hsv = Color.RGBtoHSB(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, null);
        if (hsv[1] > 0 && hsv[2] > 0) hue = hsv[0];
        saturation = hsv[1];
        value = hsv[2];
        opacity = color >>> 24;
    }

    private void writeHex(int color) {
        writingHex = true;
        hex.setValue(openColor.write(color));
        writingHex = false;
    }

    private void onHexTyped(String text) {
        if (writingHex || openColor == null) return;
        Integer color = openColor.parse(text);
        if (color == null) return;
        editor.changing("hex " + openColor.id());
        readColor(color);
        hud.set(openColor, openColor.write(color));
    }

    private void clickPicker(MouseButtonEvent click, boolean doubled, int y) {
        if (hex.isMouseOver(click.x(), click.y())) {
            hex.setFocused(true);
            hex.mouseClicked(click, doubled);
            return;
        }
        double column = click.x() - x;
        if (click.y() >= y + 2 + SQUARE_H) return;
        if (column >= PICKER_X && column < PICKER_X + SQUARE_W) drag = Drag.SQUARE;
        else if (column >= HUE_X && column < HUE_X + STRIP_W) drag = Drag.HUE;
        else if (openColor.transparency() && column >= ALPHA_X && column < ALPHA_X + STRIP_W) drag = Drag.OPACITY;
        else return;
        editor.changeFinished();
        editor.changing(openColor.id());
        dragTo(click);
    }

    boolean mouseDragged(MouseButtonEvent click) {
        if (drag == Drag.NONE) return false;
        dragTo(click);
        return true;
    }

    private void dragTo(MouseButtonEvent click) {
        if (drag == Drag.PANEL) {
            placed = true;
            x = (int) (click.x() - grabX);
            top = (int) (click.y() - grabY);
            keepOnScreen();
            return;
        }
        if (drag == Drag.SLIDER) {
            float fraction = Math.clamp((float) (click.x() - x - 3) / (WIDTH - 6), 0, 1);
            float value = draggedSlider.min() + fraction * (draggedSlider.max() - draggedSlider.min());
            hud.set(draggedSlider, draggedSlider.write(draggedSlider.snap(value)));
            return;
        }
        int pickerY = 0;
        for (Row row : rows()) if (row.option != null && colorOf(row.option) == openColor) pickerY = viewTop() + row.y - scroll + ROW_H;
        float down = Math.clamp((float) (click.y() - pickerY - 2) / (SQUARE_H - 1), 0, 1);
        switch (drag) {
            case SQUARE -> {
                saturation = Math.clamp((float) (click.x() - x - PICKER_X) / (SQUARE_W - 1), 0, 1);
                value = 1 - down;
            }
            case HUE -> hue = down;
            case OPACITY -> opacity = Math.round((1 - down) * 255);
            default -> {}
        }
        // Picking a colour for something invisible would seem to do nothing.
        if (opacity == 0 && drag != Drag.OPACITY) opacity = 0x90;
        int color = opacity << 24 | Color.HSBtoRGB(hue, saturation, value) & 0xFFFFFF;
        hud.set(openColor, openColor.write(color));
        writeHex(color);
    }

    void mouseReleased() {
        if (drag != Drag.NONE && drag != Drag.PANEL) editor.changeFinished();
        drag = Drag.NONE;
    }

    void unfocus() {
        hex.setFocused(false);
    }

    /** While typing a colour every key goes to the text field, so arrows and Ctrl+Z edit the text. */
    boolean keyPressed(KeyEvent key) {
        if (openColor == null || !hex.isFocused()) return false;
        if (key.isConfirmation()) unfocus();
        else hex.keyPressed(key);
        return true;
    }

    boolean charTyped(CharacterEvent character) {
        return openColor != null && hex.isFocused() && hex.charTyped(character);
    }
}
