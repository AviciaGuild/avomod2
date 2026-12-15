package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.utils.Utils;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

public class ShowRealName {
    public static Component onMessage(Component message) {
        if (!ConfigsHandler.getConfigBoolean("revealNicks")) return message;
        return addRealName(message);
    }

    /** Appends "(realname)" after every nickname that has a "real name is ..." hover. */
    static Component addRealName(Component message) {
        return addRealNameToMessage(message, message);
    }

    private static Component addRealNameToMessage(Component message, Component originalMessage) {
        // No need to do anything if a nickname can't be found in the message
        if (!messageHasNickHoverDeep(message)) {
            return message;
        }
        // Keep this component's own text, not only its children: e.g. the chat timestamp is the top-level text with the
        // message as its child, and starting from Text.empty() dropped the timestamp from every message with a nickname.
        MutableComponent finalMessage = message.plainCopy().withStyle(message.getStyle());
        if (!message.getSiblings().isEmpty()) {
            for (Component siblingMessage : message.getSiblings()) {
                // Don't mess with components without nicknames, to minimize potential errors
                if (messageHasNickHoverDeep(siblingMessage)) {
                    // Chat messages can be deeply nested, so we need to use recursion
                    Component realNameMessage = addRealNameToMessage(siblingMessage, originalMessage);
                    realNameMessage = tryToAddRealName(realNameMessage, originalMessage);
                    finalMessage.getSiblings().addAll(Utils.toFlatList(realNameMessage, message.getStyle()));
                } else {
                    finalMessage.getSiblings().addAll(Utils.toFlatList(siblingMessage, siblingMessage.getStyle()));
                }
            }
        } else {
            return message;
        }
        return finalMessage;
    }

    private static Component tryToAddRealName(Component message, Component originalMessage) {
        if (messageHasNickHover(message)) {
            HoverEvent hover = message.getStyle().getHoverEvent();
            if (hover == null) return message;
            if (hover instanceof HoverEvent.ShowText(Component value)) {
                String realName = value.getString().split(" ")[value.getString().split(" ").length - 1];
                if (originalMessage.getString().contains("§c(" + realName + ")§f")) {
                    // The real name has already been added (some sort of mod incompatibility)
                    return message;
                }
                Component fullMessage = Component.empty().withStyle(message.getStyle());
                // Retain the old style
                fullMessage.getSiblings().addAll(Utils.toFlatList(message, message.getStyle()));
                fullMessage.getSiblings().add(Component.nullToEmpty("§c(" + realName + ")§f"));
                return fullMessage;
            }
        }
        return message;
    }

    public static String getRealName(Component message) {
        if (messageHasNickHover(message)) {
            HoverEvent hover = message.getStyle().getHoverEvent();
            if (hover == null) return null;
            if (hover instanceof HoverEvent.ShowText(Component value)) {
                return value.getString().split(" ")[value.getString().split(" ").length - 1];
            }
        }
        if (!message.getSiblings().isEmpty()) {
            for (Component messageSibling : message.getSiblings()) {
                String realName = getRealName(messageSibling);
                if (realName != null) {
                    return realName;
                }
            }
        }
        return null;
    }

    public static boolean messageHasNickHoverDeep(Component message) {
        boolean hasNick = false;
        if (!message.getSiblings().isEmpty()) {
            for (Component messageSibling : message.getSiblings()) {
                hasNick = hasNick || messageHasNickHoverDeep(messageSibling);
            }
        } else {
            return messageHasNickHover(message);
        }
        return hasNick;
    }
    public static boolean messageHasNickHover(Component message) {
        HoverEvent hover = message.getStyle().getHoverEvent();
        if (hover instanceof HoverEvent.ShowText(Component value)) {
            return value.getString().contains("real username") || value.getString().contains("real name");
        }
        return false;
    }
}
