package cf.avicia.avomod2.client.customevents;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.InteractionResult;

public interface OnMouseScrollCallback {
    Event<OnMouseScrollCallback> EVENT = EventFactory.createArrayBacked(OnMouseScrollCallback.class,
            (listeners) -> (mouseX, mouseY, verticalAmount) -> {
                for (OnMouseScrollCallback listener : listeners) {
                    InteractionResult result = listener.onMouseScroll(mouseX, mouseY, verticalAmount);
                    if (result != InteractionResult.PASS) {
                        return result;
                    }
                }
                return InteractionResult.PASS;
            });

    InteractionResult onMouseScroll(double mouseX, double mouseY, double verticalAmount);
}
