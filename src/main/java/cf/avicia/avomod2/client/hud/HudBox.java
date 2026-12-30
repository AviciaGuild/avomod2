package cf.avicia.avomod2.client.hud;

import cf.avicia.avomod2.utils.ScreenCoordinates;
import cf.avicia.avomod2.utils.Utils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * A HUD element with its content for this frame, at its place on the screen. The content is drawn in its own
 * coordinates, from 0,0 to width,height; the place and size come from the element.
 */
public class HudBox {
    public static final int ROW_HEIGHT = 12;

    public interface Painter {
        /** @param align which side the element is aligned to, so narrower lines can follow it */
        void paint(GuiGraphicsExtractor g, HudPlacement.Align align);
    }

    /** Where on the element an option can be seen, in the element's own coordinates. */
    public record Region(String optionId, float x, float y, float width, float height) {}

    public interface Regions {
        void add(List<Region> regions, HudPlacement.Align align);
    }

    private final HudElement hud;
    private final Painter painter;
    /** Only needed in the editor, so worked out on demand. */
    private final Regions regions;
    private final HudPlacement.Align align;
    private final float scale;
    public final int width, height;
    /** On the screen, in GUI pixels. */
    final int left, top;

    public HudBox(HudElement hud, int width, int height, Painter painter, Regions regions) {
        this.hud = hud;
        this.width = width;
        this.height = height;
        this.painter = painter;
        this.regions = regions;
        this.scale = hud.number("size");
        HudPlacement placement = hud.placement();
        this.align = placement.align();
        this.left = placement.left(width * scale, HudElement.screenWidth());
        this.top = placement.top(HudElement.screenHeight());
    }

    /** Lines of text, each on its own background. */
    public static HudBox rows(HudElement hud, List<Component> rows) {
        return rows(hud, rows, 0);
    }

    /** @param minWidth how wide the lines are at least; the widest line's width makes them all equal */
    public static HudBox rows(HudElement hud, List<Component> rows, int minWidth) {
        int width = 0;
        for (Component row : rows) width = Math.max(width, rowWidth(row, minWidth));
        int boxWidth = width;
        return new HudBox(hud, width, rows.size() * ROW_HEIGHT, (g, align) -> {
            Font font = Minecraft.getInstance().font;
            int background = hud.color("background");
            boolean shadow = hud.on("shadow");
            for (int i = 0; i < rows.size(); i++) {
                Component row = rows.get(i);
                int rowWidth = rowWidth(row, minWidth), y = i * ROW_HEIGHT;
                int x = align.offset(rowWidth, boxWidth);
                if (row.getString().isEmpty()) continue; // every part of it is turned off
                g.fill(x, y, x + rowWidth, y + ROW_HEIGHT, background);
                g.text(font, row, x + align.offset(textWidth(row), rowWidth) + 2, y + 2, 0xFFFFFFFF, shadow);
            }
        }, (regions, align) -> {
            for (int i = 0; i < rows.size(); i++) {
                Component row = rows.get(i);
                int rowWidth = rowWidth(row, minWidth);
                addText(regions, row, align.offset(rowWidth, boxWidth) + align.offset(textWidth(row), rowWidth) + 2,
                        i * ROW_HEIGHT + 1, 1);
            }
        });
    }

    /** The regions of a line of text whose pieces come from {@link HudElement#text} and {@link HudElement#part}. */
    public static void addText(List<Region> regions, Component text, float x, float y, float scale) {
        Region last = null;
        for (Component piece : Utils.toFlatList(text, Style.EMPTY)) {
            String optionId = piece.getStyle().getInsertion();
            float width = Minecraft.getInstance().font.width(piece) * scale;
            if (optionId != null && last != null && last.optionId.equals(optionId)) {
                regions.removeLast();
                last = new Region(optionId, last.x, y, last.width + width, last.height);
            } else {
                last = optionId == null ? null : new Region(optionId, x, y, width, 10 * scale);
            }
            if (last != null) regions.add(last);
            x += width;
        }
    }

    /** Where the options can be seen, in GUI pixels on the screen. */
    List<Region> regions() {
        List<Region> local = new ArrayList<>();
        regions.add(local, align);
        return local.stream().map(r -> new Region(r.optionId, left + r.x * scale, top + r.y * scale, r.width * scale,
                r.height * scale)).toList();
    }

    /** What is at this place on the screen, or null. */
    Region regionAt(double x, double y) {
        for (Region r : regions()) {
            if (x >= r.x && x < r.x + r.width && y >= r.y && y < r.y + r.height) return r;
        }
        return null;
    }

    /** The width a line takes up in {@link #rows}. */
    public static int textWidth(Component row) {
        return Minecraft.getInstance().font.width(row) + 4;
    }

    private static int rowWidth(Component row, int minWidth) {
        return Math.max(minWidth, textWidth(row));
    }

    /** Where one of the {@link #rows} is on the screen. */
    public ScreenCoordinates rowBounds(Component row, int index) {
        int rowWidth = textWidth(row);
        float x = left + align.offset(rowWidth, width) * scale, y = top + index * ROW_HEIGHT * scale;
        return new ScreenCoordinates(x, y, x + rowWidth * scale, y + ROW_HEIGHT * scale);
    }

    /** Draws it as part of the HUD. The editor draws samples instead. */
    public void draw(GuiGraphicsExtractor g) {
        if (hud.enabled() && !HudEditor.isOpen()) paint(g);
    }

    void paint(GuiGraphicsExtractor g) {
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        painter.paint(g, align);
        g.pose().popMatrix();
    }

    float screenWidth() {
        return width * scale;
    }

    float screenHeight() {
        return height * scale;
    }

    /** The placement that puts something of the same alignment right under this box. */
    public String placementBelow(int gap) {
        HudPlacement placement = hud.placement();
        float y = (top + screenHeight() + gap) / HudElement.screenHeight();
        return new HudPlacement(placement.x(), y, placement.align()).toString();
    }
}
