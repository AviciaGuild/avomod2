package cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu;

import cf.avicia.avomod2.utils.*;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.configs.locations.LocationsHandler;
import cf.avicia.avomod2.client.locationselements.Element;
import cf.avicia.avomod2.client.locationselements.ElementGroup;
import cf.avicia.avomod2.client.locationselements.RectangleElement;
import cf.avicia.avomod2.client.locationselements.TextElement;
import org.jetbrains.annotations.NotNull;
import oshi.util.tuples.Pair;

import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Scoreboard;
import java.util.List;

public class AttackTimerMenu {

    private static final HashMap<String, ScreenCoordinates> attackCoordinates = new HashMap<>();
    public static final HashMap<String, Pair<String, Long>> savedDefenses = new HashMap<>();
    public static final HashMap<String, ChatDefenseInfo> chatDefenses = new HashMap<>();

    public static void render(GuiGraphicsExtractor drawContext) {
        if (!ConfigsHandler.getConfigBoolean("attacksMenu")) return;
        ElementGroup elementsToDraw = getElementsToDraw(getUpcomingAttacks(), false);
        if (elementsToDraw != null) {
            elementsToDraw.draw(drawContext);
        }
    }

    public static ElementGroup getElementsToDraw(List<String> upcomingAttacks, boolean sample) {
        if (Minecraft.getInstance().player == null || Minecraft.getInstance().level == null) return null;
        List<Element> elementsList = new ArrayList<>();
        Font textRenderer = Minecraft.getInstance().font;
//        upcomingAttacks.addAll(Arrays.asList("13:47 Otherwordly Monolith", "5:23 Detlas", "9:52 Guild Hall"));

        if (upcomingAttacks.isEmpty()) {
            BeaconManager.soonestTerritory = null;
            BeaconManager.soonestTerritoryLocation = null;
            BeaconManager.compassTerritory = null;
            BeaconManager.compassLocation = null;

            return null;
        }

        List<Pair<String, String>> upcomingAttacksSplit = new ArrayList<>();
        List<String> upcomingAttackTerritories = new ArrayList<>();

        for (String upcomingAttack : upcomingAttacks) {
            String[] words = upcomingAttack.split(" ");
            if (words.length < 2) return null;

            String time = words[0];
            String territory = String.join(" ", Arrays.copyOfRange(words, 1, words.length));

            upcomingAttacksSplit.add(new Pair<>(time, territory));
            upcomingAttackTerritories.add(territory);
        }

        List<String> terrsToRemove = new ArrayList<>();
        for (Map.Entry<String, Pair<String, Long>> savedDefense : savedDefenses.entrySet()) {
            if (!upcomingAttackTerritories.contains(savedDefense.getKey())) {
                terrsToRemove.add(savedDefense.getKey());
            }
        }

        if (!sample) {
            for (String terrToRemove : terrsToRemove) {
                savedDefenses.remove(terrToRemove);
                attackCoordinates.remove(terrToRemove);

                if (terrToRemove.equals(BeaconManager.compassTerritory)) {
                    BeaconManager.compassTerritory = null;
                    BeaconManager.compassLocation = null;
                }
            }
        }

        upcomingAttacksSplit.sort((o1, o2) -> {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("HH:mm");
                Date d1 = sdf.parse(o1.getA());
                Date d2 = sdf.parse(o2.getA());
                return (int) (d1.getTime() - d2.getTime());
            } catch (Exception e) {
                e.printStackTrace();
                return 0;
            }
        });

        if (!sample) {
            if (!upcomingAttacksSplit.getFirst().getB().equals(BeaconManager.soonestTerritory) || BeaconManager.soonestTerritoryLocation == null) {
                BeaconManager.soonestTerritory = upcomingAttacksSplit.getFirst().getB();
                BeaconManager.soonestTerritoryLocation = TerritoryData.getMiddleOfTerritory(upcomingAttacksSplit.getFirst().getB());
            }
        }

        int xPos = Minecraft.getInstance().player.blockPosition().getX();
        int zPos = Minecraft.getInstance().player.blockPosition().getZ();
        String currentTerritory = TerritoryData.territoryAtCoordinates(new Pair<>(xPos, zPos));

        final int rectangleHeight = 12;
        final float scale = 1F;

        float startY = LocationsHandler.getStartY("attacksMenu", scale);

        for (Pair<String, String> attack : upcomingAttacksSplit) {
            try {
                Pair<String, Long> savedDefense = savedDefenses.get(attack.getB());
                int minutes = Integer.parseInt(attack.getA().split(":")[0]);
                int seconds = Integer.parseInt(attack.getA().split(":")[1]);
                Long warTimestamp = (minutes * 60000L + seconds * 1000L) + System.currentTimeMillis();

                if (sample) {
                    savedDefense = new Pair<>("Retrieving...", warTimestamp);
                } else if (savedDefense == null || savedDefense.getA().equals("Unknown") || Math.abs(savedDefense.getB() - warTimestamp) > 10000) {
                    savedDefense = TerritoryData.getTerritoryDefense(attack.getB(), warTimestamp);
                    savedDefenses.put(attack.getB(), savedDefense);
                }

                String message = getAttackString(attack, savedDefense.getA(), currentTerritory, chatDefenses.get(attack.getB()));

                int rectangleWidth = textRenderer.width(message) + 4;
                float startX = LocationsHandler.getStartX("attacksMenu", rectangleWidth, scale);

                elementsList.add(new RectangleElement(startX, startY, rectangleWidth, rectangleHeight, new Color(100, 100, 100, 100)));
                elementsList.add(new TextElement(message, startX + 2, startY + 2, new Color(255, 170, 0)));
                if (!sample) {
                    attackCoordinates.put(attack.getB(), new ScreenCoordinates(startX, startY, startX + rectangleWidth, startY + rectangleHeight));
                }
                startY += rectangleHeight;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        return new ElementGroup("attacksMenu", 1F, elementsList);

    }

    private static @NotNull String getAttackString(Pair<String, String> attack, String terrDefense, String currentTerritory, ChatDefenseInfo chatDefenseInfo) {
        terrDefense = getFormattedDifficulty(terrDefense);
        if (chatDefenseInfo != null && chatDefenseInfo.isRecent()) {
            terrDefense = terrDefense + "§f/" + getFormattedDifficulty(chatDefenseInfo.defense());
        }
        String message = "§6" + attack.getB() + " (" + terrDefense + "§6) §b" + attack.getA();
        if (attack.getB().equals(currentTerritory)) {
            message = "§d§l" + attack.getB() + "§6 (" + terrDefense + "§6) §b" + attack.getA();
        }
        if (chatDefenseInfo != null && chatDefenseInfo.isRecent()) {
            String timePassed = Utils.getReadableTimeFromMillis((int) (((System.currentTimeMillis() - chatDefenseInfo.timestamp()))));
            message = "§f" + chatDefenseInfo.username() + " §7" + timePassed + " ago§f - " + message;
        }
        return message;
    }

    private static @NotNull String getFormattedDifficulty(String terrDefense) {
        if (terrDefense.equals("Low") || terrDefense.equals("Very Low")) {
            terrDefense = "§a" + terrDefense;
        } else if (terrDefense.equals("Medium")) {
            terrDefense = "§e" + terrDefense;
        } else {
            terrDefense = "§c" + terrDefense;
        }
        return terrDefense;
    }

    public static InteractionResult mouseClicked(double mouseX, double mouseY) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("attacksMenu"))
            return null;
        for (Map.Entry<String, ScreenCoordinates> attackCoordinate : attackCoordinates.entrySet()) {
            if (attackCoordinate.getValue().mouseIn((int) mouseX, (int) mouseY)) {
                Coordinates territoryLocation = TerritoryData.getMiddleOfTerritory(attackCoordinate.getKey());
                BeaconManager.compassLocation = territoryLocation;

                if (BeaconManager.compassLocation != null) {
                    Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Utils.makeMessageThatRunsCommand("A blue beacon beam has been created in " + attackCoordinate.getKey() + " at (§3§n" + territoryLocation.x() + ", " + territoryLocation.z() + "§f)", String.format("/compass %s %s", territoryLocation.x(), territoryLocation.z())));
                    BeaconManager.compassTerritory = attackCoordinate.getKey();
                } else {
                    Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.nullToEmpty("Not a correct territory name (probably too long for the scoreboard)"));
                }
            }
        }

        return InteractionResult.SUCCESS;
    }

    private static List<String> getUpcomingAttacks() {
        if (Minecraft.getInstance().player == null || Minecraft.getInstance().level == null)
            return new ArrayList<>();

        Scoreboard scoreboard = Minecraft.getInstance().level.getScoreboard();
        Pattern attackTimerPattern = Pattern.compile("§b- \\d\\d:\\d\\d §3.*", Pattern.CASE_INSENSITIVE);

        List<String> upcomingAttacks = new ArrayList<>();
        for (Objective score : scoreboard.getObjectives()) {
            for (PlayerScoreEntry allPlayerScore : scoreboard.listPlayerScores(score)) {
                if (attackTimerPattern.matcher(allPlayerScore.ownerName().getString()).find()) {
                    upcomingAttacks.add(Utils.getUnformattedString(allPlayerScore.ownerName().getString()).substring(2));
                }
            }
            break;
        }
        List<String> duplicateTerritories = new ArrayList<>();

        return upcomingAttacks.stream().filter(e -> {
            if (!duplicateTerritories.contains(e)) {
                duplicateTerritories.add(e);
                return true;
            }
            return false;
        }).collect(Collectors.toList());
    }
}
