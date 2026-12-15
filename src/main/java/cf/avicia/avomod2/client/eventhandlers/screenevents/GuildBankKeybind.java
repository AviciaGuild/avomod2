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

public class GuildBankKeybind {
    private static boolean openingBank;
    private static KeyMapping keyBinding;

    private static long lastKeybindPress = System.currentTimeMillis();

    public static void init() {
        keyBinding = new KeyMapping("Keybind to open guild bank", InputConstants.KEY_Y, AvoMod2Client.avomodCategory);
        KeyMappingHelper.registerKeyMapping(keyBinding);
    }

    public static void onTick() {
        if (Minecraft.getInstance().player == null) return;
        // Stop trying to open the bank after 2 seconds
        if (openingBank && System.currentTimeMillis() - lastKeybindPress > 2000) {
            openingBank = false;
        }
        // wasPressed fires once per key press; isPressed is true every tick while held and sent the command repeatedly.
        while (keyBinding.consumeClick()) {
            lastKeybindPress = System.currentTimeMillis();
            if (Minecraft.getInstance().getConnection() != null) {
                Minecraft.getInstance().getConnection().sendCommand("gu manage");
                openingBank = true;
            }
        }
    }

    public static void afterRender(Minecraft client, Screen screen, Screen screen1) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || client.player == null || screen == null) return;
        if (!(screen1 instanceof ContainerScreen) || !openingBank || !screen1.getTitle().getString().contains(": Manage"))
            return;
        AbstractContainerMenu screenHandler = client.player.containerMenu;
        ItemStack guildBankItem = screenHandler.slots.get(15).getItem();
        if (!guildBankItem.getHoverName().getString().contains("Bank")) return;
        Utils.sendClickPacket(
                screenHandler,
                (short) 15,
                (byte) 0,
                ContainerInput.PICKUP,
                guildBankItem
        );
        openingBank = false;
    }
}
