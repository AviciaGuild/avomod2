package cf.avicia.avomod2.client.eventhandlers.screenevents;

import cf.avicia.avomod2.client.emotes.EmotesMenuButton;
import cf.avicia.avomod2.client.emotes.UnlockedEmotesDetector;
import cf.avicia.avomod2.client.eventhandlers.hudevents.ProfessionHighlighter;
import cf.avicia.avomod2.inventoryoverlay.gui.InventoryRenderer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

import cf.avicia.avomod2.client.eventhandlers.chatclickedevents.ChatScreenClicks;

public class TriggerScreenEvents {

    public static void afterInit(Minecraft client, Screen screen, int scaledWidth, int scaledHeight) {
        if (screen instanceof ContainerScreen) {
            ProfessionHighlighter.addProfessionButton(screen, scaledWidth, scaledHeight);
            EmotesMenuButton.addEmotesButton(screen, scaledWidth, scaledHeight);
        }
        if (screen instanceof AbstractContainerScreen<?>) {
            InventoryRenderer.init(screen, scaledWidth, scaledHeight);
        }
        ChatScreenClicks.register(screen);
        ScreenEvents.beforeExtract(screen).register((screen1, drawContext) -> TriggerScreenEvents.beforeRender(client, screen, scaledWidth, scaledHeight, screen1, drawContext, drawContext.mouseX(), drawContext.mouseY()));
        ScreenEvents.afterExtract(screen).register((screen1, drawContext) -> TriggerScreenEvents.afterRender(client, screen, scaledWidth, scaledHeight, screen1, drawContext, drawContext.mouseX(), drawContext.mouseY()));
    }

    public static void beforeRender(Minecraft client, Screen screen, int scaledWidth, int scaledHeight, Screen screen1, GuiGraphicsExtractor drawContext, int mouseX, int mouseY) {
        AttackedTerritoryDifficulty.beforeRender(client, screen, scaledWidth, scaledHeight, screen1, drawContext, mouseX, mouseY);
    }
    public static void afterRender(Minecraft client, Screen screen, int scaledWidth, int scaledHeight, Screen screen1, GuiGraphicsExtractor drawContext, int mouseX, int mouseY) {
        GuildBankKeybind.afterRender(client, screen, screen1);
        TerritoryMenuKeybind.afterRender(client, screen, screen1);
        UnlockedEmotesDetector.afterRender(client, screen, screen1);
        // InventoryRenderer and ProfessionHighlighter draw from InventoryOverlayRenderMixin so they stay under tooltips
    }
}
