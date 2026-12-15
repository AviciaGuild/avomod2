package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.MessageType;
import cf.avicia.avomod2.utils.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;

/**
 * Replaces a message identical to the previous one with "message (n)".
 *
 * Deciding happens once per message (onMessage, from the main chat). Removing the previous copy happens in every chat
 * box the "(n)" message is added to (removePreviousCopy, from ChatMixin): with Wynntils chat tabs each tab is its own
 * chat box, and they all need their old copy removed, not only the focused one.
 */
public class StackDuplicateMessages {

    private static int duplicateCount = 1;
    private static MessageType lastMessageType = null;
    private static String lastMessage = null;
    // The "(n)" message last produced, and the text of the copy it replaces. Matched by identity in removePreviousCopy.
    private static Component stackedMessage = null;
    private static String replacedMessage = null;

    public static Component onMessage(Component message) {
        if (!ConfigsHandler.getConfigBoolean("stackDuplicateMessages")) {
            lastMessage = null;
            return message;
        }
        try {
            MessageType messageType = Utils.getMessageType(message);
            String newMessage = Utils.getChatMessageWithOnlyMessage(message);
            // Nothing to stack onto after the chat was cleared
            boolean chatEmpty = Minecraft.getInstance().gui.hud.getChat().allMessages.isEmpty();
            boolean duplicate = !chatEmpty && messageType == lastMessageType && newMessage.equals(lastMessage);
            lastMessageType = messageType;
            lastMessage = newMessage;
            if (!duplicate) {
                duplicateCount = 1;
                return message;
            }
            duplicateCount++;
            // Appears as the previous message getting a number added to it, since they have the same text
            Component tmpMessage = Component.nullToEmpty("");
            tmpMessage.getSiblings().add(message);
            tmpMessage.getSiblings().add(Component.nullToEmpty((message.getString().endsWith(" ") ? "" : " ") + String.format("§7(%s)", duplicateCount)));
            stackedMessage = tmpMessage;
            replacedMessage = newMessage;
            return tmpMessage;
        } catch (Exception e) {
            e.printStackTrace();
        }
        return message;
    }

    /** Called for every chat box a message is added to: removes that box's copy of the message a "(n)" one replaces. */
    public static void removePreviousCopy(ChatComponent chat, Component message) {
        if (message != stackedMessage || chat.allMessages.isEmpty()) return;
        if (!Utils.getChatMessageWithOnlyMessage(chat.allMessages.getFirst().content()).equals(replacedMessage)) return;
        for (int i : Utils.getVisibleMessagesByMessageIndex(chat, 0)) {
            chat.trimmedMessages.remove(i);
        }
        chat.allMessages.removeFirst();
    }
}
