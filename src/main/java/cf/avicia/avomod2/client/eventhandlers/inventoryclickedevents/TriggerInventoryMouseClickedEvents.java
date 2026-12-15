package cf.avicia.avomod2.client.eventhandlers.inventoryclickedevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.eventhandlers.screenevents.TradeMarketMiddleClickSearch;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public class TriggerInventoryMouseClickedEvents {
    public static InteractionResult mouseClicked(double mouseX, double mouseY, int button, Slot clickedSlot, AbstractContainerMenu screenHandler) {
        if (ConfigsHandler.getConfigBoolean("disableAll")) return InteractionResult.SUCCESS;

        List<InteractionResult> actionResults = new ArrayList<>();
        actionResults.add(TradeMarketMiddleClickSearch.mouseClicked(mouseX, mouseY, button, clickedSlot, screenHandler));
        if (actionResults.contains(InteractionResult.FAIL)) {
            return InteractionResult.FAIL;
        } else {
            return InteractionResult.SUCCESS;
        }
    }
}
