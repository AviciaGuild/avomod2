package cf.avicia.avomod2.client.eventhandlers.screenevents;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.utils.WynnChat;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keybind that switches Wynncraft's ghost limit between "all" and "none" with /toggle ghosts. The current setting is
 * read from Wynncraft's reply ("Your ghost limit was set to all."), so it stays right when the command is typed by hand.
 */
public class GhostsKeybind {
    private static final Pattern GHOST_LIMIT = Pattern.compile("Your ghost limit was set to (\\w+)\\.");
    private static KeyMapping keyBinding;
    /** Last known ghost limit as Wynncraft reported it (e.g. "all", "none", "medium"), or null if unknown. */
    private static String ghostLimit = null;

    public static void init() {
        keyBinding = new KeyMapping("Toggle ghosts (all/none)", InputConstants.UNKNOWN.getValue(), AvoMod2Client.avomodCategory);
        KeyBindingRegistryImpl.registerKeyBinding(keyBinding);
    }

    public static void onTick() {
        if (Minecraft.getInstance().getConnection() == null) return;
        while (keyBinding.consumeClick()) {
            // Anything other than "none" counts as showing ghosts, so the first press hides them.
            String next = "none".equals(ghostLimit) ? "all" : "none";
            Minecraft.getInstance().getConnection().sendCommand("toggle ghosts " + next);
        }
    }

    public static void onMessage(Component message) {
        String limit = parseGhostLimit(WynnChat.clean(message));
        if (limit != null) ghostLimit = limit;
    }

    /** The ghost limit from Wynncraft's confirmation message, lower case, or null if it isn't one. */
    static String parseGhostLimit(String cleanMessage) {
        Matcher m = GHOST_LIMIT.matcher(cleanMessage);
        return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : null;
    }
}
