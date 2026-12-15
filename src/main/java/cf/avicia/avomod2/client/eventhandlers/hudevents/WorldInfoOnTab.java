package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import cf.avicia.avomod2.client.configs.locations.LocationsHandler;
import cf.avicia.avomod2.client.locationselements.Element;
import cf.avicia.avomod2.client.locationselements.ElementGroup;
import cf.avicia.avomod2.client.locationselements.RectangleElement;
import cf.avicia.avomod2.client.locationselements.TextElement;
import cf.avicia.avomod2.webrequests.aviciaapi.UpTimes;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class WorldInfoOnTab {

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
        if (upTimes != null && Minecraft.getInstance().options.keyPlayerList.isDown()) {
            getElementsToDraw().draw(drawContext);
        }
    }

    public static ElementGroup getElementsToDraw() {
        List<Element> elementsList = new ArrayList<>();
        Font textRenderer = Minecraft.getInstance().font;
        int rectangleHeight = 12;
        float scale = 1F;
        float startY = LocationsHandler.getStartY("worldInfoOnTab", scale);
        if (Utils.getCurrentWorld() != null) {
            String yourWorldText = "Your world §b" + Utils.getCurrentWorld() + "§f: " + Utils.getReadableTime(upTimes.getAge(Utils.getCurrentWorld()));
            int rectangleWidth = textRenderer.width(yourWorldText) + 4;
            float yourWorldStartX = LocationsHandler.getStartX("worldInfoOnTab", rectangleWidth, scale);
            elementsList.add(new RectangleElement(yourWorldStartX, startY + rectangleHeight, rectangleWidth, rectangleHeight, scale, new Color(0, 0, 255, 100)));
            elementsList.add(new TextElement(yourWorldText, yourWorldStartX + 2, startY + 2 + rectangleHeight, scale, Color.WHITE));
        }
        String newestWorld = upTimes.getNewestWorld();
        if (newestWorld != null) {
            String newestWorldText = "Newest world §b" + newestWorld + "§f: " + Utils.getReadableTime(upTimes.getAge(newestWorld));
            int rectangleWidth = textRenderer.width(newestWorldText) + 4;
            float newestWorldStartX = LocationsHandler.getStartX("worldInfoOnTab", rectangleWidth, scale);
            elementsList.add(new RectangleElement(newestWorldStartX, startY, rectangleWidth, rectangleHeight, scale, new Color(0, 0, 255, 100)));
            elementsList.add(new TextElement(newestWorldText, newestWorldStartX + 2, startY + 2, scale, Color.WHITE));
        }
        return new ElementGroup("worldInfoOnTab", scale, elementsList);
    }
}
