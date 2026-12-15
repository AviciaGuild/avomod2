package cf.avicia.avomod2.inventoryoverlay.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;

public class RegularButtonWidget extends Button {
    private float elevation = 360f;
    private OnPress onRightClickPress = null;
    public RegularButtonWidget(int x, int y, int width, int height, net.minecraft.network.chat.Component text, OnPress onPress) {
        super(x, y, width, height, text, onPress, DEFAULT_NARRATION);
    }
    public RegularButtonWidget(int x, int y, int width, int height, net.minecraft.network.chat.Component text, net.minecraft.network.chat.Component tooltip, OnPress onPress) {
        super(x, y, width, height, text, onPress, DEFAULT_NARRATION);
        this.setTooltip(Tooltip.create(tooltip));
    }
    public RegularButtonWidget(int x, int y, int width, int height, net.minecraft.network.chat.Component text, net.minecraft.network.chat.Component tooltip, OnPress onPress, OnPress onRightClickPress) {
        super(x, y, width, height, text, onPress, DEFAULT_NARRATION);
        this.setTooltip(Tooltip.create(tooltip));
        this.onRightClickPress = onRightClickPress;
    }
    public RegularButtonWidget(int x, int y, int width, int height, net.minecraft.network.chat.Component text, net.minecraft.network.chat.Component tooltip, OnPress onPress, float elevation) {
        super(x, y, width, height, text, onPress, DEFAULT_NARRATION);
        this.elevation = elevation;
        this.setTooltip(Tooltip.create(tooltip));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (this.active && this.visible && onRightClickPress != null && click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            playButtonClickSound(Minecraft.getInstance().getSoundManager());
            onRightClickPress.onPress(this);
        }
        return super.mouseClicked(click, doubled);
    }


    @Override
    protected void extractContents(GuiGraphicsExtractor drawContext) {
        int mouseX = drawContext.mouseX();
        int mouseY = drawContext.mouseY();
        float delta = drawContext.partialTicks();
        drawContext.fill(getX(), getY(), getX() + width, getY() + 1, 0xFFFFFFFF);
        drawContext.fill(getX() + width - 1, getY(), getX() + width, getY() + 20, 0xFFFFFFFF);
        drawContext.fill(getX(), getY(), getX() + 1, getY() + 20, 0xFFFFFFFF);
        drawContext.fill(getX(), getY() + 19, getX() + width, getY() + 20, 0xFFFFFFFF);

        this.extractScrollingStringOverContents(drawContext.textRenderer(), this.getMessage(), 0);
    }
}
