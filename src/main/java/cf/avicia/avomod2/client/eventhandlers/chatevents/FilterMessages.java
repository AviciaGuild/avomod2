package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.MessageType;
import cf.avicia.avomod2.utils.Utils;
import cf.avicia.avomod2.utils.WynnChat;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;

public class FilterMessages {
    public static Component onMessage(Component message) {
        List<Component> actionResults = new ArrayList<>();

        actionResults.add(filterWelcomeMessage(message));
        actionResults.add(filterGuildBankMessage(message));
        actionResults.add(filterResourceMessage(message));

        if (actionResults.contains(null)) {
            return null;
        } else {
            return message;
        }
    }

    private static Component filterWelcomeMessage(Component message) {
        if (ConfigsHandler.getConfigBoolean("filterWelcomeMessage")) {
            // Current format (2026): a centered banner in the default font, starting "Welcome to Wynncraft!".
            // The § check is the pre-2024 format, kept in case it comes back.
            if (WynnChat.clean(message).startsWith("Welcome to Wynncraft!") ||
                    message.getString().contains("  §6§lWelcome to Wynncraft!") ||
                    Utils.textWithoutTimeStamp(message).getString().equals("Your class has automatically been selected. Use /class to change your class, or /toggle autojoin to turn this feature off.")) {
                return null;
            }
        }
        return message;
    }

    private static Component filterGuildBankMessage(Component message) {
        if (ConfigsHandler.getConfigBoolean("filterBankMessages") && isGuildBankMessage(message)) {
            return null;
        }
        return message;
    }

    // Current format (2026), in the guild channel: "<name> withdrew 1x Vaward from the Guild Bank (Everyone)".
    // No colon after the name, so a player typing "deposited ... to the Guild Bank" in guild chat doesn't match.
    private static final Pattern GUILD_BANK_PATTERN = Pattern.compile("^[^\\s:]+ (withdrew|deposited) .+ (from|to) the Guild Bank( \\(.+\\))?$");

    public static boolean isGuildBankMessage(Component message) {
        if (Utils.getMessageType(message) == MessageType.GUILD && GUILD_BANK_PATTERN.matcher(WynnChat.clean(message)).matches()) {
            return true;
        }
        // Pre-2024 format.
        return Utils.textWithoutTimeStamp(message).getString().startsWith("§3[INFO§3]") && message.getString().contains("Guild Bank");
    }
    private static Component filterResourceMessage(Component message) {
        if (ConfigsHandler.getConfigBoolean("filterResourceMessages")) {
            if (Utils.textWithoutTimeStamp(message).getString().startsWith("§3[INFO§3]") && message.getString().contains("resources")) {
                return null;
            }
        }
        return message;
    }

}
