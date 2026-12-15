package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.utils.WynnChat;
import net.minecraft.network.chat.Component;

/** Recognises Wynncraft war chat messages. Kept free of game state so it can be unit tested. */
final class WarMessages {
    private WarMessages() {}

    /**
     * "The war battle will start in 25 seconds.", sent when the war room countdown starts. Since the 2026 chat redesign
     * the "[WAR]" tag is a badge in the chat/prefix font, which {@link WynnChat#clean} drops; older text had a literal "[WAR] ".
     */
    static boolean isWarCountdown(Component msg) {
        String message = WynnChat.clean(msg).trim();
        if (message.startsWith("[WAR] ")) message = message.substring("[WAR] ".length());
        return message.startsWith("The war battle will start in 25 seconds.");
    }
}
