package cf.avicia.avomod2.client.eventhandlers.screenevents;

import com.mojang.blaze3d.platform.InputConstants;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class TradeMarketMiddleClickSearch {

    private static boolean executing = false;

    public static InteractionResult mouseClicked(double mouseX, double mouseY, int button, Slot clickedSlot, AbstractContainerMenu screenHandler) {
        if (!ConfigsHandler.getConfigBoolean("tradeMarketMiddleClickSearch")) return InteractionResult.SUCCESS;
        if (Minecraft.getInstance().player == null || Minecraft.getInstance().gui.screen() == null ||
                !Minecraft.getInstance().gui.screen().getTitle().getString().equals("\uDAFF\uDFE8\uE011") ||
                Minecraft.getInstance().getConnection() == null ||
                button != InputConstants.MOUSE_BUTTON_MIDDLE || clickedSlot == null) {
            return InteractionResult.SUCCESS;
        }
        String name = Utils.getUnformattedString(clickedSlot.getItem().getHoverName().getString());
        if (name.equals("Air")) return InteractionResult.SUCCESS;

        ItemStack searchItem = screenHandler.slots.get(47).getItem();

        if (!searchItem.getHoverName().getString().contains("Search and Filter") || executing) return InteractionResult.SUCCESS;
        executing = true;

        new Thread(() -> {
            Utils.sendClickPacket(
                    screenHandler,
                    (short) 47,
                    (byte) 0,
                    ContainerInput.PICKUP,
                    searchItem
            );

            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }

            Minecraft.getInstance().getConnection().sendChat(name.replaceAll(" \\[.*]|[^A-Za-z0-9 \\-']", ""));

            executing = false;
        }).start();

        // Cancels the regular middle click
        return InteractionResult.FAIL;
    }
}
