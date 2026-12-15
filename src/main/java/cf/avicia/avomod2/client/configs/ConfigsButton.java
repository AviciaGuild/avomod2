package cf.avicia.avomod2.client.configs;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.client.configs.locations.LocationsGui;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public class ConfigsButton extends Button {
    public String[] choices;
    private ConfigsSection configsSection;
    private int currentIndex;

    public ConfigsButton(int x, int y, int width, String[] choices, String defaultValue) {
        super(x, y, width, 20, net.minecraft.network.chat.Component.nullToEmpty(defaultValue), (input) -> {}, DEFAULT_NARRATION);
        // A saved value that is no longer a choice (renamed or removed) falls back to the first one.
        this.currentIndex = Math.max(0, Arrays.asList(choices).indexOf(defaultValue));
        this.choices = choices;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (this.getMessage().getString().equals("Edit")) {
            AvoMod2Client.screenToRender = new LocationsGui();
            return;
        }
        this.currentIndex++;
        if (this.currentIndex == choices.length) {
            this.currentIndex = 0;
        }
        this.setMessage(net.minecraft.network.chat.Component.nullToEmpty(this.choices[this.currentIndex]));

        if (this.configsSection != null) {
            this.configsSection.updateConfigs(this.getMessage().getString());
        }
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor drawContext) {
        int mouseX = drawContext.mouseX();
        int mouseY = drawContext.mouseY();
        float deltaTicks = drawContext.partialTicks();
        drawContext.fill(getX(), getY(), getX() + width, getY() + 1, 0xFFFFFFFF);
        drawContext.fill(getX() + width - 1, getY(), getX() + width, getY() + 20, 0xFFFFFFFF);
        drawContext.fill(getX(), getY(), getX() + 1, getY() + 20, 0xFFFFFFFF);
        drawContext.fill(getX(), getY() + 19, getX() + width, getY() + 20, 0xFFFFFFFF);
        int color = choices[currentIndex].equals("Disabled") ? 0xFF8888 : 0x88CCFF; // other choices (styles) get a neutral blue
        if (choices[currentIndex].equals("Enabled")) color = 0x88FF88;
        if (choices[currentIndex].equals("Edit")) color = 0xFFFF00;

        MutableComponent text = net.minecraft.network.chat.Component.literal(choices[currentIndex]);
        text.setStyle(Style.EMPTY.withColor(color));
        this.extractScrollingStringOverContents(drawContext.textRenderer(), text, 0);
    }

    public void setConfigsSection(ConfigsSection configsSection) {
        this.configsSection = configsSection;
    }
}
