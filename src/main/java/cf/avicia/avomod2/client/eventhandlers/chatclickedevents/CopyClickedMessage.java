package cf.avicia.avomod2.client.eventhandlers.chatclickedevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

public class CopyClickedMessage {


    public static InteractionResult messageClicked(Component message) {
        if (ConfigsHandler.getConfigBoolean("copyChatMessages") && Utils.isCtrlDown()) {
            Minecraft.getInstance().keyboardHandler.setClipboard(Utils.getChatMessageWithOnlyMessage(message));
            return InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS;
    }

    public static void render(GuiGraphicsExtractor context, int currentTick, int mouseX, int mouseY, boolean focused) {
        if (ConfigsHandler.getConfigBoolean("copyChatMessages") && Utils.isCtrlDown()) {
            Component hoveredMessage = Utils.getChatMessageAt(mouseX, mouseY);
            if (hoveredMessage != null) {
                context.setTooltipForNextFrame(Minecraft.getInstance().font, Component.nullToEmpty(Minecraft.getInstance().keyboardHandler.getClipboard().equals(Utils.getChatMessageWithOnlyMessage(hoveredMessage)) ? "Copied to clipboard!" : "Click to copy message"), mouseX, mouseY);
            }
        }
    }
}
