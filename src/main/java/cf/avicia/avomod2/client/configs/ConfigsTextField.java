package cf.avicia.avomod2.client.configs;

import java.awt.*;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class ConfigsTextField extends EditBox {
    public ConfigsSection configsSection;
    public String allowedInputs, finalValidation;
    public Color borderColor;

    public ConfigsTextField(String allowedInputs, String finalValidation, Font textRenderer, int x, int y, int par5Width, int par6Height) {
        super(textRenderer, x + 4, y + 4, par5Width, par6Height, Component.nullToEmpty(""));
        this.allowedInputs = allowedInputs;
        this.finalValidation = finalValidation;

        this.setBordered(false);
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor drawContext) {
        int mouseX = drawContext.mouseX();
        int mouseY = drawContext.mouseY();
        float delta = drawContext.partialTicks();
        if (Pattern.matches(this.finalValidation, this.getValue())) {
            borderColor = new Color(0, 255, 0, 200);
        } else {
            borderColor = new Color(255, 0, 0, 200);
        }

        int modifiedX = this.getX() - 4;
        int modifiedY = this.getY() - 4;
        drawContext.fill(modifiedX - 1, modifiedY - 1, modifiedX + this.width + 1, modifiedY + this.height + 1, borderColor.getRGB());
        drawContext.fill(modifiedX, modifiedY, modifiedX + this.width, modifiedY + this.height, -16777216);

        super.extractWidgetRenderState(drawContext);
    }

    @Override
    public void insertText(String text) {
        if (text.length() == 0 || Pattern.matches(this.allowedInputs, text)) {
            super.insertText(text);
        }
    }

    public void setConfigsSection(ConfigsSection configsSection) {
        this.configsSection = configsSection;
    }
}
