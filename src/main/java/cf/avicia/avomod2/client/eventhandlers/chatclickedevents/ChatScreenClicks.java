package cf.avicia.avomod2.client.eventhandlers.chatclickedevents;

import cf.avicia.avomod2.client.customevents.ChatMessageClickedCallback;
import cf.avicia.avomod2.client.customevents.ChatMouseClickedCallback;
import cf.avicia.avomod2.utils.Utils;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

/**
 * Left clicks while chat is open: clickable HUD elements (attack timers, bomb bells) and chat messages.
 * Runs once per click. It used to run from the chat's render code while the button was held, so one click fired on
 * several frames (several beacon messages, several /switch commands), and once more per chat box being drawn.
 * Wynntils' chat tab screen extends ChatScreen, so it is covered too.
 */
public class ChatScreenClicks {
    public static void register(Screen screen) {
        if (!(screen instanceof ChatScreen)) return;
        ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
            if (!click.isLeftMouse()) return true;
            boolean consumed = false;
            try {
                Component clickedMessage = Utils.getChatMessageAt(click.x(), click.y());
                if (clickedMessage != null) {
                    consumed = ChatMessageClickedCallback.EVENT.invoker().messageClicked(clickedMessage) == InteractionResult.FAIL;
                }
                consumed |= ChatMouseClickedCallback.EVENT.invoker().mouseClicked(click.x(), click.y()) == InteractionResult.FAIL;
            } catch (Exception e) {
                e.printStackTrace();
            }
            return !consumed;
        });
    }
}
