package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import com.mojang.blaze3d.platform.Window;
import java.awt.*;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class AuraHandler {
    public static final HudElement HUD = new HudElement("auraTimer", "Aura timer", "auraPing", AuraHandler::defaultPlacement,
            6F, 0x00000000, () -> box("2.4"),
            HudOption.part("text", "Seconds", 0x00FFFF, "Time until the tower's aura hits."),
            HudOption.toggle("flash", "Flash the screen", true, "Tints the whole screen when an aura starts. Its colour is in the configs."));

    private static final int auraProcTime = 3200;
    private static final int[] potentialAuraTimes = new int[]{24, 18, 12};

    private static int auraTimer = 0;
    private static long firstAura = 0;
    private static long lastAura = 0;

    private static void auraPinged() {
        long currentTime = System.currentTimeMillis();

        if (currentTime - lastAura > auraProcTime) {
            if (firstAura != 0 && auraTimer == 0) {
                auraTimer = (int) (System.currentTimeMillis() - firstAura) / 1000;

                int[] differences = Arrays.stream(potentialAuraTimes).map(e -> e - auraTimer).toArray();
                int lowestValue = 99999;
                int lowestIndex = 0;
                for (int i = 0; i < differences.length; i++) {
                    if (differences[i] < lowestValue) {
                        lowestIndex = i;
                        lowestValue = differences[i];
                    }
                }

                auraTimer = potentialAuraTimes[lowestIndex];
            }

            firstAura = currentTime;
        }

        lastAura = currentTime;
    }

    public static void render(GuiGraphicsExtractor drawContext) {
        if (!ConfigsHandler.getConfigBoolean("auraPing")) return;

        onRenderTick();
        long currentTime = System.currentTimeMillis();

        if (currentTime - firstAura < auraProcTime) {
            long timeRemaining = (auraProcTime - (currentTime - firstAura));
            String remainingTimer = Double.toString(Math.floor(timeRemaining / 100.0) / 10.0);

            box(remainingTimer).draw(drawContext);

            if (HUD.on("flash") && currentTime - firstAura < 400) {
                Color color;
                try {
                    color = Color.decode("#" + ConfigsHandler.getConfig("auraPingColor"));
                } catch (Exception e) {
                    color = new Color(255, 111, 0);
                }
                Window window = Minecraft.getInstance().getWindow();
                drawContext.fill(0, 0, window.getGuiScaledWidth(), window.getGuiScaledHeight(), new Color(color.getRed(), color.getGreen(), color.getBlue(), 50).getRGB());
            }
        }
    }

    private static HudBox box(String seconds) {
        return HudBox.rows(HUD, List.of(HUD.part("text", seconds)));
    }

    /** Centred, with the text starting 60 pixels above the middle of the screen. */
    private static String defaultPlacement() {
        float height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return "0.5," + (height / 2 - 72) / height + ",center";
    }

    public static void resetAura() {
        firstAura = 0;
        auraTimer = 0;
    }

    private static void onRenderTick() {
        try {
            Component subtitle = Minecraft.getInstance().gui.hud.subtitle; // access-widened
            if (subtitle != null && subtitle.getString().contains("Aura")) {
                auraPinged();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
