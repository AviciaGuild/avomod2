package cf.avicia.avomod2.client.eventhandlers.chatclickedevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu.AttackTimerMenu;
import cf.avicia.avomod2.client.eventhandlers.hudevents.BombBellTracker;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.InteractionResult;

public class TriggerChatMouseClickedEvents {
    public static InteractionResult mouseClicked(double mouseX, double mouseY) {
        if (ConfigsHandler.getConfigBoolean("disableAll")) return InteractionResult.SUCCESS;

        List<InteractionResult> actionResults = new ArrayList<>();
        actionResults.add(AttackTimerMenu.mouseClicked(mouseX, mouseY));
        actionResults.add(BombBellTracker.mouseClicked(mouseX, mouseY));
        if (actionResults.contains(InteractionResult.FAIL)) {
            return InteractionResult.FAIL;
        } else {
            return InteractionResult.SUCCESS;
        }
    }
}
