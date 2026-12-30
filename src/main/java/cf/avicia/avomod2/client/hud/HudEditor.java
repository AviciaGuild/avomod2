package cf.avicia.avomod2.client.hud;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.client.configs.ConfigsGui;
import cf.avicia.avomod2.inventoryoverlay.gui.RegularButtonWidget;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Moves and restyles everything the mod shows on screen. Each {@link HudElement} is drawn with sample content exactly
 * like it looks in game: drag to move, scroll to resize, click to open its settings ({@link HudStylePanel}).
 */
public class HudEditor extends Screen {
    private static final int SELECTED = 0xFFFFFF55, HOVERED = 0xC0FFFFFF, GUIDE = 0xFFFF55FF, PART = 0xFF55FFFF;
    static final int TOOLTIP_W = 180;
    private static final int MAX_UNDO = 100;
    /** Scrolling and key presses closer together than this are undone together. */
    private static final long SAME_CHANGE_MS = 800;

    private final HudStore.Snapshot opened = HudStore.snapshot();
    private final Deque<HudStore.Snapshot> undo = new ArrayDeque<>();
    private String lastChange = "";
    private long lastChangeMs = 0;

    private final HudStylePanel panel = new HudStylePanel(this);
    private HudElement selected = null;
    /** The selected element is being dragged, with the mouse this far from its corner. */
    private boolean grabbed = false, dragging = false;
    private double grabX, grabY, pressX, pressY;
    private HudSnap snapX = null, snapY = null;

    public HudEditor() {
        super(Component.literal("AvoMod HUD editor"));
    }

    public static boolean isOpen() {
        return Minecraft.getInstance().gui.screen() instanceof HudEditor;
    }

    @Override
    public void init() {
        super.init();
        addRenderableWidget(new RegularButtonWidget(6, 6, 50, 20, Component.literal("Configs"),
                button -> AvoMod2Client.screenToRender = new ConfigsGui()));
        addRenderableWidget(new RegularButtonWidget(60, 6, 40, 20, Component.literal("Undo"),
                Component.literal("Ctrl+Z"), button -> undo()));
        addRenderableWidget(new RegularButtonWidget(104, 6, 60, 20, Component.literal("Reset all"),
                Component.literal("Every element back to its default place and style. Can be undone."), button -> {
            changing("reset all");
            for (HudElement hud : HudElements.ALL) HudStore.reset(hud.key);
            select(selected);
        }));
        select(selected);
    }

    /** No blur or dimming: the elements should look like they do in game. */
    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        boolean onPanel = panelShown() && panel.contains(mouseX, mouseY);
        HudElement hovered = dragging ? selected : onPanel ? null : elementAt(mouseX, mouseY);

        for (HudElement hud : HudElements.ALL) {
            HudBox box = hud.sample();
            box.paint(g);
            if (!hud.enabled()) drawTurnedOff(g, box);
        }
        if (dragging && snapX != null) g.verticalLine(guide(snapX, width), -1, height, GUIDE);
        if (dragging && snapY != null) g.horizontalLine(0, width, guide(snapY, height), GUIDE);
        if (hovered != null && hovered != selected) drawFrame(g, hovered, HOVERED);
        if (selected != null) drawFrame(g, selected, SELECTED);

        HudBox.Region part = hovered == null || dragging ? null : hovered.sample().regionAt(mouseX, mouseY);
        if (part != null) {
            drawPart(g, part);
            explain(g, hovered.option(part.optionId()), hovered.sample(), mouseX);
        } else if (onPanel && panel.optionAt(mouseX, mouseY) instanceof HudOption option) {
            for (HudBox.Region region : selected.sample().regions()) {
                if (region.optionId().equals(option.id())) drawPart(g, region);
            }
        }

        if (selected == null) {
            g.centeredText(font, Component.literal("Drag to move · Scroll to resize · Click any part to change it"),
                    width / 2, 32, 0xFFFFFFFF);
        }
        for (Renderable widget : renderables) widget.extractRenderState(g);
        if (panelShown()) {
            g.nextStratum();
            panel.draw(g, mouseX, mouseY);
        }
    }

    private static int guide(HudSnap snap, int screen) {
        return Math.min(Math.round(snap.guide()), screen - 1);
    }

    private static void drawPart(GuiGraphicsExtractor g, HudBox.Region part) {
        int x = (int) part.x() - 1, y = (int) part.y() - 1;
        int right = (int) Math.ceil(part.x() + part.width()) + 1, bottom = (int) Math.ceil(part.y() + part.height()) + 1;
        g.fill(x, y, right, bottom, 0x40FFFFFF);
        g.outline(x, y, right - x, bottom - y, PART);
    }

    /** What a part of an element is, for whoever wonders what that name or number means. */
    private void explain(GuiGraphicsExtractor g, HudOption option, HudBox box, int mouseX) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(Component.literal("§e" + option.label()).getVisualOrderText());
        if (!option.help().isEmpty()) lines.addAll(font.split(Component.literal(option.help()), TOOLTIP_W));
        lines.add(Component.literal("§8Click to change").getVisualOrderText());
        // Under the element, or above it (and its name) near the bottom of the screen, so it doesn't hide what it explains.
        // Vanilla draws the text 12 above the given place.
        int bottom = box.top + Math.round(box.screenHeight()), textHeight = lines.size() * 10;
        int y = bottom + 24 + textHeight < height ? bottom + 8 : box.top - 24 - textHeight;
        g.setTooltipForNextFrame(lines, mouseX, y + 12);
    }

    private void drawTurnedOff(GuiGraphicsExtractor g, HudBox box) {
        int right = box.left + Math.round(box.screenWidth()), bottom = box.top + Math.round(box.screenHeight());
        g.fill(box.left, box.top, right, bottom, 0xB0000000);
        g.centeredText(font, Component.literal("§cOff"), (box.left + right) / 2, (box.top + bottom) / 2 - 4, 0xFFFFFFFF);
    }

    private void drawFrame(GuiGraphicsExtractor g, HudElement hud, int color) {
        HudBox box = hud.sample();
        int boxWidth = Math.round(box.screenWidth()), boxHeight = Math.round(box.screenHeight());
        g.outline(box.left - 1, box.top - 1, boxWidth + 2, boxHeight + 2, color);
        String name = hud.title + " §7" + Math.round(hud.number("size") * 100) + "%";
        int nameWidth = font.width(name) + 4;
        int x = Math.clamp(box.left - 1, 0, Math.max(0, width - nameWidth));
        int y = box.top >= 13 ? box.top - 13 : box.top + boxHeight + 1;
        g.fill(x, y, x + nameWidth, y + 12, 0xD0000000);
        g.text(font, name, x + 2, y + 2, color | 0xFF000000, false);
    }

    /** The element under the mouse: the selected one first, otherwise the topmost. */
    private HudElement elementAt(double mouseX, double mouseY) {
        if (selected != null && isOver(selected, mouseX, mouseY)) return selected;
        for (HudElement hud : HudElements.ALL.reversed()) if (isOver(hud, mouseX, mouseY)) return hud;
        return null;
    }

    private static boolean isOver(HudElement hud, double mouseX, double mouseY) {
        HudBox box = hud.sample();
        // Thin or empty elements (a timer with everything turned off) can still be grabbed.
        double padX = Math.max(1, (8 - box.screenWidth()) / 2), padY = Math.max(1, (8 - box.screenHeight()) / 2);
        return mouseX >= box.left - padX && mouseX < box.left + box.screenWidth() + padX
                && mouseY >= box.top - padY && mouseY < box.top + box.screenHeight() + padY;
    }

    private boolean panelShown() {
        return selected != null && !dragging;
    }

    HudElement selected() {
        return selected;
    }

    void select(HudElement hud) {
        selected = hud;
        if (hud == null) return;
        HudBox box = hud.sample();
        panel.open(hud, box.left + box.screenWidth() / 2 < width / 2F);
    }

    void selectNext(int step) {
        int index = HudElements.ALL.indexOf(selected);
        if (selected == null && step < 0) index = 0;
        select(HudElements.ALL.get(Math.floorMod(index + step, HudElements.ALL.size())));
    }

    /**
     * Call before changing a placement or style, so it can be undone.
     *
     * @param change what is changing; quick repeats of the same change are one step
     */
    void changing(String change) {
        long now = System.currentTimeMillis();
        if (!change.equals(lastChange) || now - lastChangeMs > SAME_CHANGE_MS) {
            undo.push(HudStore.snapshot());
            if (undo.size() > MAX_UNDO) undo.removeLast();
        }
        lastChange = change;
        lastChangeMs = now;
    }

    /** The next change is its own undo step, even if it's of the same kind. */
    void changeFinished() {
        lastChange = "";
    }

    private void undo() {
        if (undo.isEmpty()) return;
        HudStore.restore(undo.pop());
        changeFinished();
        select(selected);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (panelShown() && panel.contains(click.x(), click.y())) {
            panel.mouseClicked(click, doubled);
            return true;
        }
        panel.unfocus();
        if (super.mouseClicked(click, doubled)) return true;
        select(elementAt(click.x(), click.y()));
        if (selected != null && click.isLeftMouse()) {
            HudBox box = selected.sample();
            HudBox.Region part = box.regionAt(click.x(), click.y());
            if (part != null) panel.find(part.optionId());
            grabbed = true;
            grabX = click.x() - box.left;
            grabY = click.y() - box.top;
            pressX = click.x();
            pressY = click.y();
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        if (panelShown() && panel.mouseDragged(click)) return true;
        if (!grabbed) return super.mouseDragged(click, offsetX, offsetY);
        if (!dragging) {
            // A click with a slightly shaky hand selects without moving.
            if (Math.hypot(click.x() - pressX, click.y() - pressY) < 2) return true;
            changeFinished();
            changing("drag");
            dragging = true;
        }
        HudBox box = selected.sample();
        float left = (float) (click.x() - grabX), top = (float) (click.y() - grabY);
        snapX = snapY = null;
        if (!click.hasShiftDown()) {
            List<HudSnap.Span> columns = new ArrayList<>(), rows = new ArrayList<>();
            for (HudElement hud : HudElements.ALL) {
                if (hud == selected || !hud.enabled()) continue;
                HudBox other = hud.sample();
                columns.add(new HudSnap.Span(other.left, other.left + other.screenWidth()));
                rows.add(new HudSnap.Span(other.top, other.top + other.screenHeight()));
            }
            snapX = HudSnap.find(left, box.screenWidth(), width, columns);
            snapY = HudSnap.find(top, box.screenHeight(), height, rows);
            if (snapX != null) left = snapX.position();
            if (snapY != null) top = snapY.position();
        }
        move(selected, left, top);
        return true;
    }

    private void move(HudElement hud, float left, float top) {
        HudBox box = hud.sample();
        hud.setPlacement(HudPlacement.at(left, top, box.screenWidth(), box.screenHeight(), width, height));
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        panel.mouseReleased();
        grabbed = false;
        if (dragging) {
            dragging = false;
            changeFinished();
            select(selected);
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (panelShown() && panel.contains(mouseX, mouseY)) {
            panel.scroll(verticalAmount);
            return true;
        }
        HudElement hud = elementAt(mouseX, mouseY);
        if (hud == null || dragging || verticalAmount == 0) return true;
        changing("size " + hud.key);
        HudOption.Slider size = (HudOption.Slider) hud.options.getFirst();
        hud.set(size, size.write(size.snap(hud.number("size") + (float) Math.signum(verticalAmount) * size.step())));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (panelShown() && !key.isEscape() && panel.keyPressed(key)) return true;
        if (key.hasControlDownWithQuirk() && key.shortcutKey() == 'z') {
            undo();
            return true;
        }
        if (key.isCycleFocus()) {
            selectNext(key.hasShiftDown() ? -1 : 1);
            return true;
        }
        int dx = key.isLeft() ? -1 : key.isRight() ? 1 : 0, dy = key.isUp() ? -1 : key.isDown() ? 1 : 0;
        if (selected != null && !dragging && (dx != 0 || dy != 0)) {
            int step = key.hasShiftDown() ? 10 : 1;
            changing("nudge " + selected.key);
            HudBox box = selected.sample();
            move(selected, box.left + dx * step, box.top + dy * step);
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public boolean charTyped(CharacterEvent character) {
        return panelShown() && panel.charTyped(character) || super.charTyped(character);
    }

    /** Also runs when another screen replaces this one. */
    @Override
    public void removed() {
        if (!HudStore.snapshot().equals(opened)) HudStore.save();
        super.removed();
    }
}
