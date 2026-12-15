package cf.avicia.avomod2.client.customevents;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.InteractionResult;

public interface ChatMouseClickedCallback {
    Event<ChatMouseClickedCallback> EVENT = EventFactory.createArrayBacked(ChatMouseClickedCallback.class,
            (listeners) -> (mouseX, mouseY) -> {
                for (ChatMouseClickedCallback listener : listeners) {
                    InteractionResult result = listener.mouseClicked(mouseX, mouseY);

                    if(result != InteractionResult.PASS) {
                        return result;
                    }
                }

                return InteractionResult.PASS;
            });

    InteractionResult mouseClicked(double mouseX, double mouseY);
}
