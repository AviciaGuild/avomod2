package cf.avicia.avomod2.inventoryoverlay.gui;

import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.itemtally.OwnedItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** An item the player has, in the "My items" tab, with how many there are. Click it to see where they are. */
public class OwnedItemWidget extends Button {
    private final String itemName;
    private final ItemStack icon;
    private final int background;

    public OwnedItemWidget(int x, int y, int size, String itemName) {
        super(x, y, size, size, Component.literal(itemName), button -> {}, DEFAULT_NARRATION);
        this.itemName = itemName;
        this.icon = OwnedItems.icon(itemName);
        WynnItem wynnItem = OwnedItems.wynnItem(itemName);
        this.background = wynnItem == null ? 0x303040 : wynnItem.getBackgroundColor() & 0xFFFFFF;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor context) {
        int x = getX(), y = getY();
        context.fill(x, y, x + width, y + height, (isHovered() ? 0x6B000000 : 0x88000000) | background);
        context.outline(x, y, width + 1, height + 1, isHovered() ? 0xFFC6C6C6 : 0xFFFFFFFF);
        context.item(icon, x + 2, y + 2);
        context.itemDecorations(Minecraft.getInstance().font, icon, x + 2, y + 2, shortNumber(OwnedItems.amount(itemName)));
        if (!isHovered()) return;
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(OwnedItems.title(itemName, icon));
        tooltip.addAll(OwnedItems.tooltipLines(itemName));
        tooltip.add(Component.empty());
        tooltip.add(Component.nullToEmpty("§7Click to see each one"));
        context.setComponentTooltipForNextFrame(Minecraft.getInstance().font, tooltip, context.mouseX(), context.mouseY());
    }

    /** Fits in an item slot: 950, 1.2k, 45k, 8k, 3.4m. Nothing for a single item. */
    static String shortNumber(long n) {
        if (n <= 1) return "";
        if (n < 1000) return String.valueOf(n);
        double value = n < 1_000_000 ? n / 1000.0 : n / 1_000_000.0;
        String unit = n < 1_000_000 ? "k" : "m";
        return value < 10 && (long) (value * 10) % 10 != 0 ? Math.floor(value * 10) / 10 + unit : (long) value + unit;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        OwnedItems.openDetails(itemName, Minecraft.getInstance().gui.screen());
    }
}
