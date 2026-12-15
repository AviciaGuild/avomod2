package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import cf.avicia.avomod2.utils.WynnChat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;

/**
 * Turns on streamer mode whenever the player enters the world without it.
 *
 * Main trigger: the "Welcome to Wynncraft!" banner, which the server sends in the same tick as the character finishes
 * loading (after joining, /class or switching worlds). Fallback: any boss bar other than the streamer mode one, which
 * is how this used to work; on its own it waited for an unrelated bar (e.g. the area bar), around 2-3 seconds later.
 *
 * /stream toggles, so it is never sent while the "Streamer mode enabled" bar is (or was just) on screen.
 */
public class AutoStream {
    /** Short wait after the banner, so the hotbar (for the hunted check) and boss bars are up to date. */
    private static final long WELCOME_DELAY_MILLIS = 250;
    /** Streamer mode counts as on for this long after its bar was last drawn. */
    private static final long STREAMER_BAR_GRACE_MILLIS = 1500;
    /** Minimum time between two /stream commands, so the response has time to arrive before trying again. */
    private static final long RESEND_COOLDOWN_MILLIS = 1500;

    private static long lastObservedStreamerMode = 0;
    private static long lastSent = 0;
    private static long sendAfterWelcomeAt = 0;

    public static void onMessage(Component message) {
        if (ConfigsHandler.getConfigBoolean("autoStream") && WynnChat.clean(message).startsWith("Welcome to Wynncraft!")) {
            sendAfterWelcomeAt = System.currentTimeMillis() + WELCOME_DELAY_MILLIS;
        }
    }

    public static void onTick() {
        if (sendAfterWelcomeAt != 0 && System.currentTimeMillis() >= sendAfterWelcomeAt) {
            sendAfterWelcomeAt = 0;
            tryEnable();
        }
    }

    public static InteractionResult onRenderBossBar(GuiGraphicsExtractor drawContext, int x, int y, BossEvent bossBar) {
        String bossBarText = bossBar.getName().getString();
        if (bossBarText.contains("Streamer mode enabled")) {
            lastObservedStreamerMode = System.currentTimeMillis();
        } else {
            tryEnable();
        }
        return InteractionResult.SUCCESS;
    }

    private static void tryEnable() {
        Minecraft client = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (!ConfigsHandler.getConfigBoolean("autoStream") || client.getConnection() == null || Utils.inHuntedMode()) return;
        if (now - lastObservedStreamerMode <= STREAMER_BAR_GRACE_MILLIS || now - lastSent <= RESEND_COOLDOWN_MILLIS) return;
        lastSent = now;
        client.getConnection().sendCommand("stream");
    }
}
