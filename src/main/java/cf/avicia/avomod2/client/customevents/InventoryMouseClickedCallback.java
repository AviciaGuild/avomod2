package cf.avicia.avomod2.client.customevents;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public interface InventoryMouseClickedCallback {
    Event<InventoryMouseClickedCallback> EVENT = EventFactory.createArrayBacked(InventoryMouseClickedCallback.class,
            (listeners) -> (mouseX, mouseY, button, clickedSlot, screenHandler) -> {
                for (InventoryMouseClickedCallback listener : listeners) {
                    InteractionResult result = listener.mouseClicked(mouseX, mouseY, button, clickedSlot, screenHandler);

                    if(result != InteractionResult.PASS) {
                        return result;
                    }
                }

                return InteractionResult.PASS;
            });

    InteractionResult mouseClicked(double mouseX, double mouseY, int button, Slot clickedSlot, AbstractContainerMenu screenHandler);
}
