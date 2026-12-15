package cf.avicia.avomod2.client.customevents;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

public interface ChatMessageClickedCallback {
    Event<ChatMessageClickedCallback> EVENT = EventFactory.createArrayBacked(ChatMessageClickedCallback.class,
            (listeners) -> (message) -> {
                for (ChatMessageClickedCallback listener : listeners) {
                    InteractionResult result = listener.messageClicked(message);

                    if (result != InteractionResult.PASS) {
                        return result;
                    }
                }

                return InteractionResult.PASS;
            });

    InteractionResult messageClicked(Component message);
}
