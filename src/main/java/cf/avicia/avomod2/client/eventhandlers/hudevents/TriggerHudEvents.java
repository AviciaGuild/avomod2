package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.eventhandlers.chatevents.AutoSkipDialogue;
import cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu.AttackTimerMenu;
import cf.avicia.avomod2.client.renderer.TerritoryOutlineRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;

public class TriggerHudEvents {
    public static void onRender(GuiGraphicsExtractor drawContext) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || Minecraft.getInstance().gui.hud.isHidden()) return;
        WorldInfoOnTab.render(drawContext);
        AttackTimerMenu.render(drawContext);
        WarTracker.render(drawContext);
        BombBellTracker.render(drawContext);
        AuraHandler.render(drawContext);
        WarDPS.render(drawContext);
        TerritoryOutlineRenderer.renderText(drawContext);
        AutoSkipDialogue.render(drawContext);
        cf.avicia.avomod2.client.renderer.totem.TotemPreview.renderHud(drawContext);
        cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.renderHud(drawContext);
        cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.SpellCostHud.render(drawContext);
        cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick.ResourceTickHud.render(drawContext);
    }

    public static InteractionResult onBossBarRender(GuiGraphicsExtractor drawContext, int x, int y, BossEvent bossBar) {
        if (ConfigsHandler.getConfigBoolean("disableAll")) return InteractionResult.SUCCESS;
        List<InteractionResult> actionResults = new ArrayList<>();

        actionResults.add(AutoStream.onRenderBossBar(drawContext, x, y, bossBar));
        actionResults.add(ReadableMobHealth.onRenderBossBar(drawContext, x, y, bossBar));
        actionResults.add(WarDPS.onRenderBossBar(drawContext, x, y, bossBar));
        actionResults.add(WarTracker.onRenderBossBar(bossBar));

        if (actionResults.contains(InteractionResult.FAIL)) {
            return InteractionResult.FAIL;
        } else {
            return InteractionResult.SUCCESS;
        }
    }
}
