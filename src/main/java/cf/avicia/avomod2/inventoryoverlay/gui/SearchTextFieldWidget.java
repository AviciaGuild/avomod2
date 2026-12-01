package cf.avicia.avomod2.inventoryoverlay.gui;

import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.awt.*;
import java.text.DecimalFormat;

public class SearchTextFieldWidget extends TextFieldWidget {
    private boolean lastClickToggled = false;
    public SearchTextFieldWidget(TextRenderer textRenderer, int x, int y, int width, int height, Text text) {
        super(textRenderer, x, y, width, height, null, text);
    }

    @Override
    public void onClick(Click click, boolean doubled) {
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
            return df.format(InventoryOverlayUtils.eval(getText()));
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderWidget(context, mouseX, mouseY, delta);
        String evaluatedExpression = evaluateExpression();
        if (evaluatedExpression != null) {
//            context.drawText(textRenderer, Text.of("=" + evaluatedExpression), getCharacterX(getText().length() - 1) + 10, getY() + 6, 0x00ff00, false);
            MutableText text = Text.literal("=" + evaluatedExpression);
            text.setStyle(Style.EMPTY.withColor(0x00ff00));
            context.getTextConsumer().text(getCharacterX(getText().length() - 1) + 10, getY() + 6, text);
        }
        if (InventoryOverlay.highlightSearchedString) {
            context.fill(getX(), getY(), getX() + width, getY() + height, new Color(255, 255, 0, 50).getRGB());
        }
    }
}
