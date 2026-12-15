package cf.avicia.avomod2.inventoryoverlay.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
        if (this.active && this.visible && onRightClickPress != null && click.button() == 1) {
            playButtonClickSound(Minecraft.getInstance().getSoundManager());
            onRightClickPress.onPress(this);
        }
        return super.mouseClicked(click, doubled);
    }


    @Override
    protected void renderContents(GuiGraphics drawContext, int mouseX, int mouseY, float delta) {
        drawContext.fill(getX(), getY(), getX() + width, getY() + 1, 0xFFFFFFFF);
        drawContext.fill(getX() + width - 1, getY(), getX() + width, getY() + 20, 0xFFFFFFFF);
        drawContext.fill(getX(), getY(), getX() + 1, getY() + 20, 0xFFFFFFFF);
        drawContext.fill(getX(), getY() + 19, getX() + width, getY() + 20, 0xFFFFFFFF);

        this.renderScrollingStringOverContents(drawContext.textRenderer(), this.getMessage(), 0);
    }
}
