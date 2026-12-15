package cf.avicia.avomod2.client.configs;

import java.awt.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public class ConfigsCategory extends Button {
    public String title;
    public boolean enabled;
    public boolean hasSearchItem;
    private final int x;
    private final int y;
    private final ConfigsGui configsGui;

    public ConfigsCategory(int x, int y, String title, ConfigsGui configsGui) {
        super(x, y, 100, 20, net.minecraft.network.chat.Component.nullToEmpty(title), (widget) -> {}, DEFAULT_NARRATION);
        this.title = title;
        this.x = x;
        this.y = y;
        this.enabled = false;

        this.configsGui = configsGui;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        configsGui.setCategory(title);
    }


    @Override
    protected void extractContents(GuiGraphicsExtractor drawContext) {
        int mouseX = drawContext.mouseX();
        int mouseY = drawContext.mouseY();
        float delta = drawContext.partialTicks();
        int color = 0xBBBBBB;

        if (hasSearchItem) {
            int width = Minecraft.getInstance().font.width(title);
            drawContext.horizontalLine(x + 48 - width / 2, x + 52 + width / 2, y + 16, Color.WHITE.getRGB());

            color = 0xFFFFFF;
        }

        if (enabled) {
            drawContext.fill(x, y, x + 100, y + 1, 0xFFFFFFFF);
            drawContext.fill(x + 99, y, x + 100, y + 20, 0xFFFFFFFF);
            drawContext.fill(x, y, x + 1, y + 20, 0xFFFFFFFF);
            drawContext.fill(x, y + 19, x + 100, y + 20, 0xFFFFFFFF);

            color = 0xFFFFFF;
        }

        MutableComponent text = net.minecraft.network.chat.Component.literal(title);
        text.setStyle(Style.EMPTY.withColor(color));
        this.extractScrollingStringOverContents(drawContext.textRenderer(), text, 0);
    }
}