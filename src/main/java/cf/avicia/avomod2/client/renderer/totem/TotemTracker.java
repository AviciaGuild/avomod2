package cf.avicia.avomod2.client.renderer.totem;

import cf.avicia.avomod2.utils.WynnChat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mob Totems placed in the world, from what Wynncraft shows (recorded 2026-12-06):
 * <ul>
 *   <li>Chat when placed: "Albin has placed a mob totem in Nomads' Refuge at -352, 67, -1765! Get your own ...".</li>
 *   <li>A floating label one block above the totem block: "Albin's Mob Totem" / "4m 59s", counting down every second.
 *       It is removed when the area unloads and sent again (with its position) when the player comes back.</li>
 * </ul>
 * A totem lasts 5 minutes. Expiry is tracked by time, so a totem isn't forgotten just because its area unloaded.
 */
public final class TotemTracker {
    /** A known totem: owner, totem block position and when it runs out. */
    public record Placed(String owner, int x, int y, int z, long expiresAtMillis) {
        boolean active(long now) {
            return now < expiresAtMillis;
        }
    }

    private static final long DURATION_MILLIS = 5 * 60 * 1000;
    private static final Pattern PLACED = Pattern.compile("(\\S+) has placed a mob totem in .+? at (-?\\d+),\\s*(-?\\d+),\\s*(-?\\d+)!", Pattern.DOTALL);
    private static final Pattern LABEL = Pattern.compile("(\\S+?)'s? Mob Totem\\s+(?:(\\d+)m\\s*)?(\\d+)s");

    private static final List<Placed> totems = new ArrayList<>();
    private static int tickCounter = 0;

    private TotemTracker() {}

    /** Active totems (expired ones are dropped). */
    public static List<Placed> active() {
        long now = System.currentTimeMillis();
        totems.removeIf(t -> !t.active(now));
        return List.copyOf(totems);
    }

    public static void onMessage(Text message) {
        Placed placed = parsePlacedMessage(WynnChat.clean(message), System.currentTimeMillis());
        if (placed != null) remember(placed);
    }

    /** Reads countdown labels near the player once a second, to correct the expiry time (and find totems we missed). */
    public static void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || ++tickCounter % 20 != 0) return;
        long now = System.currentTimeMillis();
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof DisplayEntity.TextDisplayEntity display)) continue;
            Placed placed = parseLabel(display.getText().getString(), entity.getX(), entity.getY(), entity.getZ(), now);
            if (placed != null) remember(placed);
        }
    }

    /** "X has placed a mob totem in <area> at x, y, z!" -> a totem expiring in 5 minutes, or null. */
    static Placed parsePlacedMessage(String cleanMessage, long now) {
        Matcher m = PLACED.matcher(cleanMessage);
        if (!m.find()) return null;
        return new Placed(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)), now + DURATION_MILLIS);
    }

    /** "X's Mob Totem\n 4m 59s" at the label's position (one block above the totem) -> the totem, or null. */
    static Placed parseLabel(String text, double x, double y, double z, long now) {
        Matcher m = LABEL.matcher(text.replaceAll("§.", ""));
        if (!m.find()) return null;
        int minutes = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        int seconds = Integer.parseInt(m.group(3));
        return new Placed(m.group(1), (int) Math.floor(x), (int) Math.floor(y) - 1, (int) Math.floor(z), now + (minutes * 60L + seconds) * 1000);
    }

    /** Adds a totem, or updates the one already known at (about) the same spot. */
    private static void remember(Placed placed) {
        for (int i = 0; i < totems.size(); i++) {
            Placed t = totems.get(i);
            if (t.owner().toLowerCase(Locale.ROOT).equals(placed.owner().toLowerCase(Locale.ROOT))
                    && Math.abs(t.x() - placed.x()) <= 2 && Math.abs(t.z() - placed.z()) <= 2) {
                // Keep the block position from chat (exact), take the newer expiry from the label.
                totems.set(i, new Placed(t.owner(), t.x(), t.y(), t.z(), placed.expiresAtMillis()));
                return;
            }
        }
        totems.add(placed);
    }
}
