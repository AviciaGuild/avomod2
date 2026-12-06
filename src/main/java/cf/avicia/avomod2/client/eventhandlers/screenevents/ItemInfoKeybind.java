package cf.avicia.avomod2.client.eventhandlers.screenevents;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.inventoryoverlay.gui.ObtainingInfoScreen;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import cf.avicia.avomod2.utils.Utils;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Map;

/**
 * Hover an item in any inventory (bank, chest, your own inventory) and press the key (default N) to open the item info
 * panel for it, the same one as left-clicking an item in the inventory overlay.
 */
public class ItemInfoKeybind {
    private static KeyBinding keyBinding;

    public static void init() {
        keyBinding = new KeyBinding("Item info for the hovered item", InputUtil.GLFW_KEY_N, AvoMod2Client.avomodCategory);
        KeyBindingRegistryImpl.registerKeyBinding(keyBinding);
        // Key bindings don't fire while a screen is open, so listen inside inventory screens. Before the screen handles
        // the key, so other mods' screens can't swallow it; ignored while typing in a text field.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof HandledScreen<?> handled)) return;
            ScreenKeyboardEvents.beforeKeyPress(screen).register((s, key) -> {
                if (s.getFocused() instanceof TextFieldWidget || !keyBinding.matchesKey(key)) return;
                Slot slot = handled.focusedSlot;
                if (slot != null && slot.hasStack()) open(handled, slot.getStack());
            });
        });
    }

    private static void open(HandledScreen<?> screen, ItemStack stack) {
        MinecraftClient client = MinecraftClient.getInstance();
        Map<String, WynnItem> items = ItemsDataHandler.items;
        String name = itemName(stack);
        WynnItem wynnItem = items == null ? null : items.get(name);
        if (wynnItem == null) {
            if (client.player != null) {
                client.player.sendMessage(Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA)
                        .append(Text.literal("No item info for \"" + name + "\"").formatted(Formatting.GRAY)), false);
            }
            return;
        }
        client.setScreen(new ObtainingInfoScreen(screen, wynnItem, stack));
    }

    /** The plain item name as the item database knows it: no glyphs, colours, "Shiny"/"Unidentified" or tier stars. */
    static String itemName(ItemStack stack) {
        return cleanName(stack.getName().getString());
    }

    static String cleanName(String displayName) {
        String name = Utils.removePrivateUseChars(Utils.getUnformattedString(displayName));
        name = name.replaceAll("[^A-Za-z0-9'. -]", " ").replaceAll("\\s+", " ").trim();
        if (name.startsWith("Shiny ")) name = name.substring(6);
        if (name.startsWith("Unidentified ")) name = name.substring(13);
        return name.trim();
    }
}
