package cf.avicia.avomod2.client.emotes;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.core.CustomFile;
import cf.avicia.avomod2.inventoryoverlay.gui.DropdownWidget;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.datafixers.util.Pair;

import static cf.avicia.avomod2.client.emotes.EmotesGui.*;

public class EmotesConfigGui extends Screen {
    private boolean initialized = false;
    private final KeyMapping keyBinding;
    private final List<String> emotes = new ArrayList<>();

    private final List<DropdownWidget> dropdownWidgetList = new ArrayList<>();
    protected EmotesConfigGui(KeyMapping keyBinding) {
        super(Component.nullToEmpty("Emotes Config"));
        this.keyBinding = keyBinding;
    }

    private void initialize() {
        if (initialized) return;
        initialized = true;

        CustomFile customFile = new CustomFile(ConfigsHandler.getConfigPath("emotes"));
        JsonObject savedEmotes = customFile.readJson();
        List<String> availableEmotes = new ArrayList<>();
        availableEmotes.add("");

        emotes.clear();
        if (savedEmotes.has("favorites")) {
            JsonArray favorites = savedEmotes.get("favorites").getAsJsonArray();

            for (JsonElement favorite : favorites) {
                emotes.add(favorite.getAsString());
            }
            emotes.addAll(Collections.nCopies(squareCount - favorites.size(), ""));
        } else {
            emotes.addAll(Collections.nCopies(squareCount, ""));
        }
        if (savedEmotes.has("unlocked")) {
            JsonArray unlocked = savedEmotes.get("unlocked").getAsJsonArray();

            for (JsonElement emote : unlocked) {
                availableEmotes.add(emote.getAsString());
            }
        }

        for (int i = 0; i < squareCount; i++) {
            int finalI = i;
            dropdownWidgetList.add(new DropdownWidget(Minecraft.getInstance().font, 0, 0, squareSize, Component.literal(emotes.get(finalI)), "Emote " + (finalI + 1), availableEmotes, (v) -> {
                emotes.set(finalI, v);
            }, true));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        super.extractRenderState(context);
        initialize();
        final int middleX = width / 2;
        final int middleY = height / 2;
        context.pose().pushMatrix();
        context.pose().scale(2f, 2f, context.pose());
        context.centeredText(font, Component.nullToEmpty("Configure emotes"), middleX / 2, (middleY - radius - squareSize) / 2, Color.BLUE.getRGB());
        context.pose().popMatrix();

        final List<Pair<Integer, Integer>> squarePositions = new ArrayList<>();
        for (int i = 0; i < squareCount; i++) {
            double angle = Math.toRadians(i * ((double) 360 / squareCount)); // 8 directions, every 45 degrees
            int x = (int) (middleX + radius * Math.cos(angle));
            int y = (int) (middleY + radius * Math.sin(angle));
            squarePositions.add(new Pair<>(x, y));
        }

        for (int i = 0; i < squarePositions.size(); i++) {
            Pair<Integer, Integer> pos = squarePositions.get(i);
            int squareX = pos.getFirst() - squareSize / 2;
            int squareY = pos.getSecond() - squareSize / 2;

            context.fill(squareX, squareY, squareX + squareSize, squareY + squareSize, Color.BLACK.getRGB());

        dropdownWidgetList.get(i).setX(pos.getFirst() - squareSize / 2);
        dropdownWidgetList.get(i).setY(pos.getSecond() - 5);
            context.centeredText(
                    font,
                    Component.nullToEmpty(Integer.toString(i + 1)),
                    pos.getFirst() - squareSize / 2 + 6,
                    pos.getSecond() - squareSize / 2 + 4,
                    Color.WHITE.getRGB()
            );
        }

        for (DropdownWidget dropdownWidget : dropdownWidgetList) {
            dropdownWidget.renderMain(context, mouseX, mouseY, delta);
            dropdownWidget.renderDropdown(context, mouseX, mouseY, delta);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        super.mouseClicked(click, doubled);

        for (DropdownWidget dropdownWidget : dropdownWidgetList) {
            if (dropdownWidget.willClick(click.x(), click.y())) {
                dropdownWidget.mouseClicked(click, doubled);
                return false;
            }
            dropdownWidget.mouseClicked(click, doubled);
        }

        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent input) {
        super.charTyped(input);
        dropdownWidgetList.forEach(dropdownWidget -> dropdownWidget.charTyped(input));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        super.keyPressed(input);
        dropdownWidgetList.forEach(dropdownWidget -> dropdownWidget.keyPressed(input));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        dropdownWidgetList.forEach(dropdownWidget -> dropdownWidget.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        saveSettings();
        EmotesGui.updateFromConfig();
        Minecraft.getInstance().gui.setScreen(new EmotesGui(keyBinding));
    }

    private void saveSettings() {
        CustomFile customFile = new CustomFile(ConfigsHandler.getConfigPath("emotes"));
        JsonObject savedEmotes = customFile.readJson();

        if (!savedEmotes.has("favorites")) {
            savedEmotes.add("favorites", new JsonArray());
        }

        JsonArray newFavorites = new JsonArray();

        for (String emote : emotes) {
            newFavorites.add(emote);
        }

        savedEmotes.add("favorites", newFavorites);
        customFile.writeJson(savedEmotes);
    }
}
