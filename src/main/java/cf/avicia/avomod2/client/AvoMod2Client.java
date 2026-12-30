package cf.avicia.avomod2.client;

import cf.avicia.avomod2.client.commands.CommandInitializer;
import cf.avicia.avomod2.client.renderer.totem.TotemHighlight;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.hud.HudStore;
import cf.avicia.avomod2.client.customevents.*;
import cf.avicia.avomod2.client.emotes.EmotesGui;
import cf.avicia.avomod2.client.emotes.EmotesKeybind;
import cf.avicia.avomod2.client.eventhandlers.chatclickedevents.CopyClickedMessage;
import cf.avicia.avomod2.client.eventhandlers.chatclickedevents.TriggerChatMouseClickedEvents;
import cf.avicia.avomod2.client.eventhandlers.chatevents.AutoSkipDialogue;
import cf.avicia.avomod2.client.eventhandlers.chatevents.TriggerChatEvents;
import cf.avicia.avomod2.client.eventhandlers.hudevents.TriggerHudEvents;
import cf.avicia.avomod2.client.eventhandlers.hudevents.WarTracker;
import cf.avicia.avomod2.client.eventhandlers.hudevents.WorldInfoOnTab;
import cf.avicia.avomod2.client.eventhandlers.inventoryclickedevents.TriggerInventoryMouseClickedEvents;
import cf.avicia.avomod2.client.eventhandlers.screenevents.GuildBankKeybind;
import cf.avicia.avomod2.client.eventhandlers.screenevents.GhostsKeybind;
import cf.avicia.avomod2.client.eventhandlers.screenevents.ItemInfoKeybind;
import cf.avicia.avomod2.client.eventhandlers.screenevents.TerritoryMenuKeybind;
import cf.avicia.avomod2.client.eventhandlers.screenevents.TriggerScreenEvents;
import cf.avicia.avomod2.client.renderer.TerritoryOutlineRenderer;
import cf.avicia.avomod2.customitemtextures.CustomItemTextures;
import cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay;
import cf.avicia.avomod2.inventoryoverlay.gui.InventoryRenderer;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import cf.avicia.avomod2.itemtally.ItemFinder;
import cf.avicia.avomod2.itemtally.ItemTally;
import cf.avicia.avomod2.utils.BeaconManager;
import cf.avicia.avomod2.utils.TerritoryData;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;


@Environment(EnvType.CLIENT)
public class AvoMod2Client implements ClientModInitializer {

    public static Screen screenToRender = null;
    public static boolean cancelContainerClose = false;
    public static KeyMapping.Category avomodCategory = KeyMapping.Category.register(Identifier.parse("avomod"));

    @Override
    public void onInitializeClient() {
        ConfigsHandler.initializeConfigs();
        HudStore.load();
        WorldInfoOnTab.updateUpTimes();
        CommandInitializer.initializeCommands();
        GuildBankKeybind.init();
        GhostsKeybind.init();
        ItemInfoKeybind.init();
        cf.avicia.avomod2.client.renderer.totem.TotemPreview.initKeybind();
        TerritoryMenuKeybind.init();
        EmotesKeybind.init();
        EmotesGui.updateFromConfig();
        TerritoryOutlineRenderer.initKeybind();
        AutoSkipDialogue.initKeybind();
        ItemsDataHandler.updateItemsFromAPI();

        ChatMessageCallback.EVENT.register(TriggerChatEvents::onMessage);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("avomod2", "hud"), TriggerHudEvents::onRender);
        RenderBossBarCallback.EVENT.register(TriggerHudEvents::onBossBarRender);
        ChatMouseClickedCallback.EVENT.register(TriggerChatMouseClickedEvents::mouseClicked);
        ChatMessageClickedCallback.EVENT.register(CopyClickedMessage::messageClicked);
        ChatRenderCallback.EVENT.register(CopyClickedMessage::render);
        InventoryMouseClickedCallback.EVENT.register(TriggerInventoryMouseClickedEvents::mouseClicked);
        OnMouseScrollCallback.EVENT.register(InventoryRenderer::onMouseScroll);
        RenderItemCallback.EVENT.register(CustomItemTextures::applyCustomTexture);

        // Beacon beams go through the render command queue, which is drawn together with the entities: submitting
        // them AFTER_ENTITIES is too late (they were never drawn).
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            BeaconManager.onWorldRender(context);
            TotemHighlight.renderLabel(context);
            cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.renderBeamsAndLabels(context);
            cf.avicia.avomod2.client.renderer.totem.TotemPreview.renderLabels(context);
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            WarTracker.afterEntityRender();
            TerritoryOutlineRenderer.renderOutline(context);
            TotemHighlight.render(context);
            cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.render(context);
            cf.avicia.avomod2.client.renderer.totem.TotemPreview.render(context);
        });

        ScreenEvents.AFTER_INIT.register(TriggerScreenEvents::afterInit);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            TerritoryData.stopHTTPServer();
            cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.SpellCostHud.onClientStopping();
            ItemTally.onClientStopping();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            TerritoryData.onTick();
            cf.avicia.avomod2.inventoryoverlay.util.ItemStackBuilder.onTick();
            BeaconManager.onTick();
            cf.avicia.avomod2.client.renderer.totem.TotemTracker.onTick();
            cf.avicia.avomod2.client.renderer.totem.TotemPreview.onTick();
            TotemHighlight.onTick();
            cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.onTick();
            GuildBankKeybind.onTick();
            GhostsKeybind.onTick();
            cf.avicia.avomod2.client.eventhandlers.hudevents.AutoStream.onTick();
            TerritoryMenuKeybind.onTick();
            EmotesKeybind.onTick();
            TerritoryOutlineRenderer.onTick();
            WarTracker.onTick();
            cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick.ResourceTickHud.onTick();
            AutoSkipDialogue.onTick();
            ItemTally.onTick();
            ItemFinder.onTick();

            if (Minecraft.getInstance().gui.screen() == null && InventoryOverlay.isInteractedWith) {
                // Hide the overlay if inventories are exited
                InventoryOverlay.isInteractedWith = false;
            }

            if (screenToRender != null) {
                client.gui.setScreen(screenToRender);
                screenToRender = null;
            }
        });

    }
}
