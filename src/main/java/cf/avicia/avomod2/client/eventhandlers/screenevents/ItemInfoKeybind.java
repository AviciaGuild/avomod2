package cf.avicia.avomod2.client.eventhandlers.screenevents;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.inventoryoverlay.gui.ObtainingInfoScreen;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import cf.avicia.avomod2.itemtally.OwnedItems;
import cf.avicia.avomod2.utils.Utils;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.Map;

/**
 * Hover an item in any inventory (bank, chest, your own inventory) and press the key (default N) to open the item info
 * panel for it, the same one as left-clicking an item in the inventory overlay.
 */
public class ItemInfoKeybind {
    private static KeyMapping keyBinding;

    public static void init() {
        keyBinding = new KeyMapping("Item info for the hovered item", InputConstants.KEY_N, AvoMod2Client.avomodCategory);
        KeyMappingHelper.registerKeyMapping(keyBinding);
        // Key bindings don't fire while a screen is open, so listen inside inventory screens. Before the screen handles
        // the key, so other mods' screens can't swallow it; ignored while typing in a text field.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> handled)) return;
            ScreenKeyboardEvents.beforeKeyPress(screen).register((s, key) -> {
                if (s.getFocused() instanceof EditBox || !keyBinding.matches(key)) return;
                var hovered = handled.getHoveredSlot();
                Slot slot = hovered == null ? null : hovered.slot();
                if (slot != null && slot.hasItem()) open(handled, slot.getItem());
            });
        });
    }

    private static void open(AbstractContainerScreen<?> screen, ItemStack stack) {
        Minecraft client = Minecraft.getInstance();
        Map<String, WynnItem> items = ItemsDataHandler.items;
        String name = itemName(stack);
        WynnItem wynnItem = items == null ? null : items.get(name);
        if (wynnItem == null && OwnedItems.owns(stack.getHoverName().getString())) {
            OwnedItems.openDetails(stack.getHoverName().getString(), screen);
            return;
        }
        if (wynnItem == null) {
            if (client.player != null) {
                client.player.sendSystemMessage(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                        .append(Component.literal("No item info for \"" + name + "\"").withStyle(ChatFormatting.GRAY)));
            }
            return;
        }
        client.gui.setScreen(new ObtainingInfoScreen(screen, wynnItem, stack));
    }

    /** The plain item name as the item database knows it: no glyphs, colours, "Shiny"/"Unidentified" or tier stars (but a tome's ֎ is part of its name). */
    static String itemName(ItemStack stack) {
        String full = withoutFormatting(stack.getHoverName().getString());
        return ItemsDataHandler.items != null && ItemsDataHandler.items.containsKey(full) ? full : cleanName(full); // some are really called "Shiny ..."
    }

    static String cleanName(String displayName) {
        String name = withoutFormatting(displayName);
        if (name.startsWith("Shiny ")) name = name.substring(6);
        if (name.startsWith("Unidentified ")) name = name.substring(13);
        return name.trim();
    }

    private static String withoutFormatting(String displayName) {
        String name = Utils.removePrivateUseChars(Utils.getUnformattedString(displayName));
        return name.replaceAll("[^A-Za-z0-9'. ֎-]", " ").replaceAll("\\s+", " ").trim();
    }
}
