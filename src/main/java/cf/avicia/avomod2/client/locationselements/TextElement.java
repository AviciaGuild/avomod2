package cf.avicia.avomod2.client.locationselements;

import java.awt.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class TextElement extends Element {
    protected String text;

    public TextElement(String text, float x, float y, float scale, Color color) {
        super(x, y, scale, color);
        this.text = text;
    }

    public TextElement(String text, float x, float y, Color color) {
        this(text, x, y, 1F, color);
    }

    public void draw(GuiGraphicsExtractor drawContext) {
        drawContext.pose().pushMatrix();
        drawContext.pose().scale(scale, scale, drawContext.pose());
        drawContext.text(Minecraft.getInstance().font, Component.nullToEmpty(text), (int) x, (int) y, color.getRGB());
        drawContext.pose().popMatrix();
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
