package cf.avicia.avomod2.client.eventhandlers.hudevents.attacktimermenu;

import cf.avicia.avomod2.utils.*;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import org.jetbrains.annotations.NotNull;
import oshi.util.tuples.Pair;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Scoreboard;
import java.util.List;

public class AttackTimerMenu {
    public static final HudElement HUD = new HudElement("attacksMenu", "Attack timers", "attacksMenu", "1,0.1,false", 1F,
            0x64646464, AttackTimerMenu::sample,
            HudOption.part("territory", "Territory", 0xFFAA00, "The territory being attacked. Click it with chat open to get a beacon there."),
            HudOption.color("current", "Territory you're in", 0xFF55FF, "The territory's name turns this colour when you stand in it."),
            HudOption.part("time", "Time until war", 0x55FFFF, "Minutes and seconds until the war starts."),
            HudOption.choice("timePlace", "Time goes", "Last", "First"),
            HudOption.plainPart("defense", "Defense now", "How well defended the territory is according to the game's territory list."),
            HudOption.plainPart("chatDefense", "Defense from guild chat",
                    "How well defended it was when a guild member attacked it, from their \"defense is ...\" message in guild chat."),
            HudOption.choice("defenseText", "Defense written", "In full", "Short"),
            HudOption.color("low", "Low defense", 0x55FF55, "Very Low and Low."),
            HudOption.color("medium", "Medium defense", 0xFFFF55, ""),
            HudOption.color("high", "High defense", 0xFF5555, "High and Very High, and unknown."),
            HudOption.part("announcer", "Who wrote the defense", 0xFFFFFF, "The guild member whose message in guild chat had the defense; usually whoever started the attack."),
            HudOption.part("announcedAge", "How long ago", 0xAAAAAA, "When they wrote it."));

    private static final HashMap<String, ScreenCoordinates> attackCoordinates = new HashMap<>();
    public static final HashMap<String, Pair<String, Long>> savedDefenses = new HashMap<>();
    public static final HashMap<String, ChatDefenseInfo> chatDefenses = new HashMap<>();

    public static void render(GuiGraphicsExtractor drawContext) {
        if (!ConfigsHandler.getConfigBoolean("attacksMenu")) return;
        attackCoordinates.clear();
        List<Component> rows = new ArrayList<>();
        List<String> territories = new ArrayList<>();
        addRows(getUpcomingAttacks(), rows, territories);
        HudBox box = HudBox.rows(HUD, rows);
        for (int i = 0; i < rows.size(); i++) attackCoordinates.put(territories.get(i), box.rowBounds(rows.get(i), i));
        box.draw(drawContext);
    }

    private static HudBox sample() {
        long now = System.currentTimeMillis();
        return HudBox.rows(HUD, List.of(
                getAttackString(new Pair<>("05:23", "Detlas"), "Low", "Detlas", null),
                getAttackString(new Pair<>("09:52", "Guild Hall"), "Medium", "Detlas", null),
                getAttackString(new Pair<>("13:47", "Otherwordly Monolith"), "High", "Detlas",
                        new ChatDefenseInfo("Player", "Otherwordly Monolith", "Very High", now - 60_000))));
    }

    /** One row per attack, soonest first, and the territory each is about. Also points the beacon at the soonest one. */
    private static void addRows(List<String> upcomingAttacks, List<Component> rows, List<String> territories) {
        if (Minecraft.getInstance().player == null || Minecraft.getInstance().level == null) return;

        if (upcomingAttacks.isEmpty()) {
            BeaconManager.soonestTerritory = null;
            BeaconManager.soonestTerritoryLocation = null;
            BeaconManager.compassTerritory = null;
            BeaconManager.compassLocation = null;

            return;
        }

        List<Pair<String, String>> upcomingAttacksSplit = new ArrayList<>();
        List<String> upcomingAttackTerritories = new ArrayList<>();

        for (String upcomingAttack : upcomingAttacks) {
            String[] words = upcomingAttack.split(" ");
            if (words.length < 2) return;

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

        for (String terrToRemove : terrsToRemove) {
            savedDefenses.remove(terrToRemove);

            if (terrToRemove.equals(BeaconManager.compassTerritory)) {
                BeaconManager.compassTerritory = null;
                BeaconManager.compassLocation = null;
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

        if (!upcomingAttacksSplit.getFirst().getB().equals(BeaconManager.soonestTerritory) || BeaconManager.soonestTerritoryLocation == null) {
            BeaconManager.soonestTerritory = upcomingAttacksSplit.getFirst().getB();
            BeaconManager.soonestTerritoryLocation = TerritoryData.getMiddleOfTerritory(upcomingAttacksSplit.getFirst().getB());
        }

        int xPos = Minecraft.getInstance().player.blockPosition().getX();
        int zPos = Minecraft.getInstance().player.blockPosition().getZ();
        String currentTerritory = TerritoryData.territoryAtCoordinates(new Pair<>(xPos, zPos));

        for (Pair<String, String> attack : upcomingAttacksSplit) {
            try {
                Pair<String, Long> savedDefense = savedDefenses.get(attack.getB());
                int minutes = Integer.parseInt(attack.getA().split(":")[0]);
                int seconds = Integer.parseInt(attack.getA().split(":")[1]);
                Long warTimestamp = (minutes * 60000L + seconds * 1000L) + System.currentTimeMillis();

                if (savedDefense == null || savedDefense.getA().equals("Unknown") || Math.abs(savedDefense.getB() - warTimestamp) > 10000) {
                    savedDefense = TerritoryData.getTerritoryDefense(attack.getB(), warTimestamp);
                    savedDefenses.put(attack.getB(), savedDefense);
                }

                rows.add(getAttackString(attack, savedDefense.getA(), currentTerritory, chatDefenses.get(attack.getB())));
                territories.add(attack.getB());
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private static @NotNull Component getAttackString(Pair<String, String> attack, String terrDefense, String currentTerritory, ChatDefenseInfo chatDefenseInfo) {
        boolean announced = chatDefenseInfo != null && chatDefenseInfo.isRecent();
        MutableComponent message = Component.empty();
        if (HUD.choice("timePlace").equals("First")) message.append(HUD.part("time", attack.getA() + " "));

        if (announced) {
            String age = Utils.getReadableTimeFromMillis((int) (System.currentTimeMillis() - chatDefenseInfo.timestamp()));
            if (HUD.on("announcer")) message.append(HUD.part("announcer", chatDefenseInfo.username() + " "));
            if (HUD.on("announcedAge")) message.append(HUD.part("announcedAge", age + " ago "));
            if (HUD.on("announcer") || HUD.on("announcedAge")) message.append("- ");
        }

        boolean here = attack.getB().equals(currentTerritory);
        MutableComponent territory = HUD.part("territory", attack.getB() + " ", here ? "current" : "territory");
        message.append(here ? territory.withStyle(ChatFormatting.BOLD) : territory);

        boolean now = HUD.on("defense"), fromChat = announced && HUD.on("chatDefense");
        if (now || fromChat) {
            message.append(HUD.text("(", "territory"));
            if (now) message.append(defense("defense", terrDefense));
            if (now && fromChat) message.append("/");
            if (fromChat) message.append(defense("chatDefense", chatDefenseInfo.defense()));
            message.append(HUD.text(") ", "territory"));
        }
        if (HUD.choice("timePlace").equals("Last")) message.append(HUD.part("time", attack.getA()));
        return message;
    }

    private static Component defense(String part, String defense) {
        String color = switch (defense) {
            case "Low", "Very Low" -> "low";
            case "Medium" -> "medium";
            default -> "high";
        };
        if (HUD.choice("defenseText").equals("Short")) {
            defense = switch (defense) {
                case "Very Low" -> "VL";
                case "Low" -> "L";
                case "Medium" -> "M";
                case "High" -> "H";
                case "Very High" -> "VH";
                default -> "?";
            };
        }
        return HUD.part(part, defense, color);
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
