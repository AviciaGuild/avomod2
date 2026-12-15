package cf.avicia.avomod2.client.emotes;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.inventoryoverlay.gui.RegularButtonWidget;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class EmotesMenuButton {
    public static void addEmotesButton(Screen screen, int scaledWidth, int scaledHeight) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("emotesButton") || !screen.getTitle().getString().equals("\uDAFF\uDFF8\uE033\uDAFF\uDF80\uF016")) return;
        final int slots = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.containerMenu.slots.size() : 0;
        final int rows = slots / 9;
        final int rowHeight = 18;
        final double rowHeightAdjustment = Math.floor(((rows - 3) * -0.5) * rowHeight);
        int topLeftY = (int) ((scaledHeight / 2) - rowHeightAdjustment - (rows - 1) * rowHeight - 12);
        Screens.getWidgets(screen).add(new RegularButtonWidget((scaledWidth / 2) - 90 - 40, topLeftY, 40, 20, Component.nullToEmpty("Config"), button -> {
            Minecraft.getInstance().gui.setScreen(new EmotesConfigGui(EmotesKeybind.keyBinding));
        }));
    }
}
