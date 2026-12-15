package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import com.mojang.blaze3d.platform.Window;
import java.awt.*;
import java.lang.reflect.Field;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public class AuraHandler {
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

    public static void render(GuiGraphics drawContext) {
        if (!ConfigsHandler.getConfigBoolean("auraPing")) return;

        onRenderTick();
        long currentTime = System.currentTimeMillis();

        if (currentTime - firstAura < auraProcTime) {
            long timeRemaining = (auraProcTime - (currentTime - firstAura));
            String remainingTimer = Double.toString(Math.floor(timeRemaining / 100.0) / 10.0);

            drawContext.pose().pushMatrix();
            drawContext.pose().scale(6.0F, 6.0F, drawContext.pose());
            Window window = Minecraft.getInstance().getWindow();
            drawContext.drawString(Minecraft.getInstance().font, Component.nullToEmpty(remainingTimer), window.getGuiScaledWidth() / 12 - Minecraft.getInstance().font.width(remainingTimer) / 3, window.getGuiScaledHeight() / 12 - 10, Color.CYAN.getRGB());
            drawContext.pose().popMatrix();

            if (currentTime - firstAura < 400) {
                Color color;
                try {
                    color = Color.decode("#" + ConfigsHandler.getConfig("auraPingColor"));
                } catch (Exception e) {
                    color = new Color(255, 111, 0);
                }
                drawContext.fill(0, 0, window.getGuiScaledWidth(), window.getGuiScaledHeight(), new Color(color.getRed(), color.getGreen(), color.getBlue(), 50).getRGB());
            }
        }
    }

    public static void resetAura() {
        firstAura = 0;
        auraTimer = 0;
    }

    private static void onRenderTick() {
        try {
            Gui inGameHud = Minecraft.getInstance().gui;
            Field subtitleField = null;
            for (Field declaredField : inGameHud.getClass().getDeclaredFields()) {
                if (declaredField.getName().equals("subtitle") || declaredField.getName().equals("field_2039")) {
                    subtitleField = declaredField;
                }
            }
            if (subtitleField != null) {
                subtitleField.setAccessible(true);
                Component subtitle = (Component) subtitleField.get(inGameHud);
                if (subtitle == null) return;
                if (subtitle.getString().contains("Aura")) {
                    auraPinged();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
