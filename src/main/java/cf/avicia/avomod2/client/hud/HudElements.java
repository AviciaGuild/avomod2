package cf.avicia.avomod2.client.hud;

import cf.avicia.avomod2.client.eventhandlers.chatevents.AutoSkipDialogue;
import cf.avicia.avomod2.client.eventhandlers.hudevents.*;
import cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu.AttackTimerMenu;
import cf.avicia.avomod2.client.eventhandlers.hudevents.resourcetick.ResourceTickHud;
import cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.SpellCostHud;
import cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.SpellTimerHud;
import cf.avicia.avomod2.client.renderer.TerritoryOutlineRenderer;
import cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots;
import cf.avicia.avomod2.client.renderer.totem.TotemPreview;
import java.util.List;

/** Every HUD element the {@link HudEditor} can change. */
public class HudElements {
    public static final List<HudElement> ALL = List.of(
            AttackTimerMenu.HUD, WarDPS.HUD, WarTracker.HUD, AuraHandler.HUD, ResourceTickHud.HUD, TerritoryOutlineRenderer.HUD,
            SpellCostHud.HUD, SpellTimerHud.HUD,
            BombBellTracker.HUD, WorldInfoOnTab.HUD, TotemPreview.HUD, SpawnSpots.HUD, AutoSkipDialogue.HUD);
}
