package cf.avicia.avomod2.client.emotes;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.core.CustomFile;
import cf.avicia.avomod2.inventoryoverlay.gui.RegularButtonWidget;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.datafixers.util.Pair;
import com.mojang.blaze3d.platform.InputConstants;

import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class EmotesGui extends Screen {

    private final KeyMapping keyBinding;
    private final Button configButton;
    public final static int squareCount = 8;
    private final List<Pair<Integer, Integer>> squarePositions = new ArrayList<>();

    public static final int squareSize = 60; // size of each emote square
    public static final int radius = 100; // distance from center to square center
    private static final List<String> emotes = new ArrayList<>();


    protected EmotesGui(KeyMapping keyBinding) {
        super(Component.nullToEmpty("Emotes"));
        this.keyBinding = keyBinding;
        configButton =  new RegularButtonWidget(0, 0, 100, 20, Component.nullToEmpty("Configure"), button -> {
            Minecraft.getInstance().gui.setScreen(new EmotesConfigGui(this.keyBinding));
        });
        Screens.getWidgets(this).add(configButton);
    }

    public static void updateFromConfig() {
        CustomFile emotesFile = new CustomFile(ConfigsHandler.getConfigPath("emotes"));
        JsonObject savedEmotes = emotesFile.readJson();
        emotes.clear();

        if (!savedEmotes.has("favorites")) {
            emotes.addAll(Collections.nCopies(squareCount, ""));
            return;
        }

        JsonArray favorites = savedEmotes.get("favorites").getAsJsonArray();
        for (JsonElement favorite : favorites) {
            emotes.add(favorite.getAsString());
        }
        emotes.addAll(Collections.nCopies(squareCount - favorites.size(), ""));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        super.extractRenderState(context);

        final int middleX = width / 2;
        final int middleY = height / 2;

        // Create 8 positions around the center
        if (squarePositions.isEmpty()) {
            for (int i = 0; i < squareCount; i++) {
                double angle = Math.toRadians(i * ((double) 360 / squareCount)); // 8 directions, every 45 degrees
                int x = (int) (middleX + radius * Math.cos(angle));
                int y = (int) (middleY + radius * Math.sin(angle));
                squarePositions.add(new Pair<>(x, y));
            }
        }

        // Draw the emote squares
        for (int i = 0; i < squarePositions.size(); i++) {
            Pair<Integer, Integer> pos = squarePositions.get(i);
            int squareX = pos.getFirst() - squareSize / 2;
            int squareY = pos.getSecond() - squareSize / 2;

            context.fill(squareX, squareY, squareX + squareSize, squareY + squareSize, (getActiveEmoji(mouseX, mouseY, middleX, middleY)) == i ? Color.GRAY.getRGB() : Color.BLACK.getRGB());

            // Draw centered emote text
            context.centeredText(
                    font,
                    Component.nullToEmpty(emotes.get(i)),
                    pos.getFirst(),
                    pos.getSecond() - 4,
                    Color.WHITE.getRGB()
            );
            // Draw emote number
            context.centeredText(
                    font,
                    Component.nullToEmpty(Integer.toString(i + 1)),
                    pos.getFirst() - squareSize / 2 + 6,
                    pos.getSecond() - squareSize / 2 + 4,
                    Color.WHITE.getRGB()
            );
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (!configButton.isMouseOver(click.x(), click.y())) {
            int clickedEmoji = getActiveEmoji((int) click.x(), (int) click.y(), width / 2, height / 2);
            executeEmote(clickedEmoji);
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (input.input() >= InputConstants.KEY_1 && input.input() <= InputConstants.KEY_8) {
            executeEmote(input.input() - InputConstants.KEY_1);
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean keyReleased(KeyEvent input) {
        if (keyBinding.matches(input)) {
            this.onClose();
        }
        return super.keyReleased(input);
    }

    private static int getActiveEmoji(int mouseX, int mouseY, int centerX, int centerY) {
        double angle = Math.atan2(mouseY - centerY, mouseX - centerX); // Radians from -π to π

        // Normalize angle to [0, 2π)
        if (angle < 0) {
            angle += 2 * Math.PI;
        }

        // Divide circle into 8 equal sectors (each 45 degrees or π/4 radians)
        int index = (int) ((angle + Math.PI / squareCount) / (Math.PI / (squareCount / 2.))) % squareCount;

        return index; // Value from 0 to 7
    }

    private void executeEmote(int quadrant) {
        if (Minecraft.getInstance().getConnection() != null && emotes.size() > quadrant && !emotes.get(quadrant).isEmpty()) {
            this.onClose();
            Minecraft.getInstance().getConnection().sendCommand("emote " + emotes.get(quadrant));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
