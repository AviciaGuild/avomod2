package cf.avicia.avomod2.client.eventhandlers.screenevents;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

public class TerritoryMenuKeybind {
    private static boolean openingTerritoryMenu;
    private static KeyMapping keyBinding;

    private static long lastKeybindPress = System.currentTimeMillis();

    public static void init() {
        keyBinding = new KeyMapping("Keybind to open territory menu", InputConstants.KEY_I, AvoMod2Client.avomodCategory);
        KeyMappingHelper.registerKeyMapping(keyBinding);
    }

    public static void onTick() {
        if (Minecraft.getInstance().player == null) return;
        // Stop trying to open the territory menu after 2 seconds
        if (openingTerritoryMenu && System.currentTimeMillis() - lastKeybindPress > 2000) {
            openingTerritoryMenu = false;
        }
        // wasPressed fires once per key press; isPressed is true every tick while held and sent the command repeatedly.
        while (keyBinding.consumeClick()) {
            lastKeybindPress = System.currentTimeMillis();
            if (Minecraft.getInstance().getConnection() != null) {
                Minecraft.getInstance().getConnection().sendCommand("gu manage");
                openingTerritoryMenu = true;
            }
        }
    }

    public static void afterRender(Minecraft client, Screen screen, Screen screen1) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || client.player == null || screen == null) return;
        if (!(screen1 instanceof ContainerScreen) || !openingTerritoryMenu || !screen1.getTitle().getString().contains(": Manage"))
            return;
        AbstractContainerMenu screenHandler = client.player.containerMenu;
        ItemStack territoryMenuItem = screenHandler.slots.get(14).getItem();
        if (!territoryMenuItem.getHoverName().getString().contains("Territories")) return;
        Utils.sendClickPacket(
                screenHandler,
                (short) 14,
                (byte) 0,
                ContainerInput.PICKUP,
                territoryMenuItem
        );
        openingTerritoryMenu = false;
    }
}
