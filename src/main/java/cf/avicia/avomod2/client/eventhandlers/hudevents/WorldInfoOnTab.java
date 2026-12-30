package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import cf.avicia.avomod2.webrequests.aviciaapi.UpTimes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class WorldInfoOnTab {
    public static final HudElement HUD = new HudElement("worldInfoOnTab", "World info", "worldInfoOnTab", "1,0.7,false",
            1F, 0x640000FF, WorldInfoOnTab::sample,
            HudOption.choice("when", "Show", "Holding tab", "Always"),
            HudOption.part("newest", "Newest world", 0xFFFFFF, "The world that started most recently."),
            HudOption.part("yours", "Your world", 0xFFFFFF, "The world you are on."),
            HudOption.color("world", "World name", 0x55FFFF),
            HudOption.part("age", "Age", 0xFFFFFF, "How long ago the world started."));

    private static UpTimes upTimes = null;

    public static void updateUpTimes() {
        Thread thread = new Thread(() -> {
            try {
                upTimes = new UpTimes();
                // Re-runs the update function every 5 minutes, to keep up with new worlds being started.
                // The current world's age is based on a timestamp, so we don't need to update for its sake
                Thread.sleep(60 * 5 * 1000);
                updateUpTimes();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        });
        // Daemon: since 26.x the client waits for non-daemon threads on exit and a watchdog crashes the game after 15 s.
        thread.setDaemon(true);
        if (!thread.isAlive()) {
            thread.start();
        }
    }

    public static void render(GuiGraphicsExtractor drawContext) {
        if (!ConfigsHandler.getConfigBoolean("worldInfoOnTab") || ConfigsHandler.getConfigBoolean("disableAll")) return;
        if (upTimes == null) return;
        if (!HUD.choice("when").equals("Always") && !Minecraft.getInstance().options.keyPlayerList.isDown()) return;
        String newest = upTimes.getNewestWorld(), yours = Utils.getCurrentWorld();
        HudBox.rows(HUD, rows(newest, newest == null ? 0 : upTimes.getAge(newest),
                yours, yours == null ? 0 : upTimes.getAge(yours))).draw(drawContext);
    }

    private static HudBox sample() {
        return HudBox.rows(HUD, rows("EU1", 12, "EU5", 194));
    }

    private static List<Component> rows(String newest, int newestAge, String yours, int yourAge) {
        List<Component> rows = new ArrayList<>();
        if (newest != null && HUD.on("newest")) rows.add(row("newest", "Newest world ", newest, newestAge));
        if (yours != null && HUD.on("yours")) rows.add(row("yours", "Your world ", yours, yourAge));
        return rows;
    }

    private static Component row(String part, String label, String world, int age) {
        return HUD.part(part, label).append(HUD.text(world, "world")).append(HUD.part("age", ": " + Utils.getReadableTime(age)));
    }
}
