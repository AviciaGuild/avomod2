package cf.avicia.avomod2.inventoryoverlay.gui;

import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import cf.avicia.avomod2.inventoryoverlay.util.WynnCurrency;
import java.awt.*;
import java.text.DecimalFormat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public class SearchTextFieldWidget extends EditBox {
    private boolean lastClickToggled = false;
    /** The "Search Lore" checkbox is placed directly right of this field (see InventoryOverlay). */
    private static final int SEARCH_LORE_CHECKBOX_WIDTH = 20;
    public SearchTextFieldWidget(Font textRenderer, int x, int y, int width, int height, Component text) {
        super(textRenderer, x, y, width, height, null, text);
    }

    @Override
    public void onClick(MouseButtonEvent click, boolean doubled) {
        super.onClick(click, doubled);
        this.setFocused(true);
        InventoryOverlay.isInteractedWith = true;
        // Use Minecraft's own double-click detection (same window as the rest of the game) instead of a stricter
        // custom 200ms timer, and ignore the third click of a triple click so it doesn't toggle straight back.
        if (doubled && !lastClickToggled) {
            InventoryOverlay.highlightSearchedString = !InventoryOverlay.highlightSearchedString;
            lastClickToggled = true;
        } else {
            lastClickToggled = false;
        }
    }

    private String evaluateExpression() {
        try {
            DecimalFormat df = new DecimalFormat("#.##");
            String text = getValue();
            double value = InventoryOverlayUtils.eval(WynnCurrency.expand(text));
            String result = df.format(value);
            // With currency units (eb, le, stx), also show the result the way Wynncraft writes prices.
            if (WynnCurrency.usesUnits(text) && value >= 0) {
                result += " (" + WynnCurrency.format(Math.round(value)) + ")";
            }
            return result;
        } catch (Exception e) {
            return null;
        }
    }

    // Example searches shown in the empty, unfocused search bar. They match the current mode so they never suggest
    // something that wouldn't work right now, and change slowly so they don't draw attention. Each list also shows
    // the built-in calculator, which works in every mode.
    private static final String[] NAME_EXAMPLES = {"warp|spring", "cosmic", "2le+32eb"};
    private static final String[] LORE_EXAMPLES = {"walk speed", "walk speed|mana steal", "(1200+350)*1.3"};
    private static final String[] ROLL_EXAMPLES = {"walk speed>80%", "walk speed=max", "raw health regen=max", "walk speed>200,exploding>50%", "64*9"};
    private static final long EXAMPLE_INTERVAL_MS = 8000;

    private void updatePlaceholder() {
        String[] examples = !InventoryOverlay.searchLore ? NAME_EXAMPLES
                : InventoryOverlay.highlightSearchedString ? ROLL_EXAMPLES : LORE_EXAMPLES;
        String example = examples[(int) ((System.currentTimeMillis() / EXAMPLE_INTERVAL_MS) % examples.length)];
        setHint(Component.literal("e.g. " + example).setStyle(DEFAULT_HINT_STYLE));
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        updatePlaceholder();
        super.extractWidgetRenderState(context);
        String evaluatedExpression = evaluateExpression();
        if (evaluatedExpression != null) {
//            context.drawText(textRenderer, Text.of("=" + evaluatedExpression), getCharacterX(getText().length() - 1) + 10, getY() + 6, 0x00ff00, false);
            MutableComponent text = Component.literal("=" + evaluatedExpression);
            text.setStyle(Style.EMPTY.withColor(0x00ff00));
            int textWidth = font.width(text);
            int fieldRight = getX() + width;
            // Right after the visible text if it fits inside the field (long equations scroll inside the field).
            int x = Math.min(getScreenX(getValue().length()), fieldRight) + 6;
            int y = getY() + 6;
            if (x + textWidth > fieldRight - 4) {
                // Otherwise to the right of the "Search Lore" checkbox, which sits right after the field...
                x = fieldRight + SEARCH_LORE_CHECKBOX_WIDTH + 4;
                if (x + textWidth > context.guiWidth() - 2) {
                    // ...or, if there is no room there, just above the field, right-aligned to it.
                    x = fieldRight - textWidth;
                    y = getY() - 10;
                }
            }
            context.textRenderer().accept(x, y, text);
        }
        if (InventoryOverlay.highlightSearchedString) {
            context.fill(getX(), getY(), getX() + width, getY() + height, new Color(255, 255, 0, 50).getRGB());
        }
    }
}
