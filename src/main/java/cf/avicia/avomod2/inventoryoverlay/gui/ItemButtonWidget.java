package cf.avicia.avomod2.inventoryoverlay.gui;

import com.mojang.blaze3d.platform.InputConstants;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import cf.avicia.avomod2.itemtally.OwnedItems;
import cf.avicia.avomod2.utils.Utils;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;

public class ItemButtonWidget extends Button {
    ItemStack item;
    WynnItem wynnItem;

    public ItemButtonWidget(int x, int y, int slotSize, ItemStack item, WynnItem wynnItem) {
        super(x, y, slotSize, slotSize, net.minecraft.network.chat.Component.empty(), (widget) -> {}, DEFAULT_NARRATION);
        this.item = item;
        this.wynnItem = wynnItem;
    }


    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (this.active && this.visible && this.isMouseOver(click.x(), click.y())) {
            this.playDownSound(Minecraft.getInstance().getSoundManager());
            Screen currentScreen = Minecraft.getInstance().gui.screen();
            if (currentScreen == null) {
                return false; // This should never happen
            }
            if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                InventoryOverlayUtils.openWikiURL(wynnItem, currentScreen);
            } else if (click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                if (!(currentScreen instanceof ObtainingInfoScreen)) {
                    // Don't allow opening info screens inside of info screens
                    Minecraft.getInstance().gui.setScreen(new ObtainingInfoScreen(currentScreen, wynnItem, item));
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float deltaTicks = context.partialTicks();
        try {
            int minX = getX();
            int minY = getY();
            int maxX = minX + width;
            int maxY = minY + height;

            boolean hovered = (mouseX >= minX) && (mouseX <= maxX) && (mouseY >= minY) && (mouseY <= maxY);

            int outlineColor = hovered ? 0xFFC6C6C6 : 0xFFFFFFFF;
            int fillOpacity = hovered ? 0x6B000000 : 0x88000000;
            context.pose().pushMatrix();
    //        context.getMatrices().translate(0.0, 0.0, 160F);
            context.fill(minX, minY, maxX, maxY, fillOpacity | wynnItem.getBackgroundColor());
            context.horizontalLine(minX, maxX, minY, outlineColor);
            context.horizontalLine(minX, maxX, maxY, outlineColor);
            context.verticalLine(minX, minY, maxY, outlineColor);
            context.verticalLine(maxX, minY, maxY, outlineColor);

            context.item(item, minX + 2, minY + 2);
            context.pose().popMatrix();
            if (isHovered() && Minecraft.getInstance().gui.screen() != null) {
                Stream<net.minecraft.network.chat.Component> infoTooltip = Utils.isShiftDown() ? Stream.of(net.minecraft.network.chat.Component.empty(), net.minecraft.network.chat.Component.nullToEmpty("§7Left-click for Drop Info"), net.minecraft.network.chat.Component.nullToEmpty("§7Right-click to Open Wiki")) : Stream.of(net.minecraft.network.chat.Component.empty(), net.minecraft.network.chat.Component.nullToEmpty("§7Hold SHIFT for Hints"));
                List<net.minecraft.network.chat.Component> tooltip = Stream.concat(Stream.concat(Stream.of(net.minecraft.network.chat.Component.translationArg(item.getHoverName())), Stream.concat(wynnItem.getLore().stream(), OwnedItems.tooltipLines(wynnItem.name).stream())), infoTooltip).toList();
                context.setComponentTooltipForNextFrame(Minecraft.getInstance().font, tooltip, mouseX, mouseY);
            }
        } catch (Exception e) {
            // If they decide to change something unexpectedly...
            e.printStackTrace();
        }
    }

    @Override
    public void onPress(InputWithModifiers input) {
    }
}