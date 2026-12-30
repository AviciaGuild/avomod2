package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import cf.avicia.avomod2.utils.Utils;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import java.util.List;

public class WarDPS {
    public static final HudElement HUD = new HudElement("warDPS", "War info", "dpsInWars", "0,0.2,true", 1F, 0x64000000,
            () -> box(224, 12523563, 24400, 36000, 215000, 198000, 187000, 67),
            HudOption.part("title", "Title", 0x55FFFF, ""),
            HudOption.part("time", "Time in war", 0xFFFFFF, "How long ago the war started."),
            HudOption.part("ehp", "Tower EHP", 0x55FFFF, "The tower's effective health: its health including its defense."),
            HudOption.part("towerDps", "Tower DPS", 0x55FFFF, "The least and most damage the tower does per second."),
            HudOption.part("dps1", "Team DPS, 1 second", 0xFF5555, "Damage your team did to the tower in the last second."),
            HudOption.part("dps5", "Team DPS, 5 seconds", 0xFF5555, "The average over the last 5 seconds."),
            HudOption.part("dpsTotal", "Team DPS, whole war", 0xFFFF55, "The average since the first damage."),
            HudOption.part("remaining", "Estimated time left", 0x55FF55, "How long the tower lasts at your average DPS."),
            HudOption.color("text", "Labels", 0xFFFFFF, "The text in front of the numbers."));

    public static long warStartTime = -1;
    public static long firstDamageTime = -1;
    public static String previousTerritoryName = "";
    public static long lastTimeInWar = 0;
    private static long previousTime = 0;
    private static double previousEhp = 0;
    private static double dps = 0;
    private static List<Double> previousFiveEhp = new ArrayList<>();
    private static double dpsFiveSec = 0;
    private static double maxEhp = 0;
    private static double dpsSinceStart = 0;
    private static double timeRemaining = 0;
    private static String initialStats = "";
    private static String latestStats = "";
    private static double ehpDisplay = 0;
    private static double lowerDpsDisplay = 0;
    private static double higherDpsDisplay = 0;
    private static long timeDisplay = 0;
    private static final String newWarMessagePrefix = "󏿼󏿿󏿾";
    private static final String repeatedWarMessagePrefix = "󏿼󐀆";

    public static void execute(String[] bossBarWords) {
        try {
            if (System.currentTimeMillis() - lastTimeInWar > 119 * 1000) {
                // If the last war happened more than 2 minutes ago, reset the previous territory name,
                // in case you war the same territory twice in a row
                previousTerritoryName = "";
            }

            lastTimeInWar = System.currentTimeMillis();
            int startIndex1 = Arrays.asList(bossBarWords).indexOf("-");
            int startIndex2 = Arrays.asList(bossBarWords).lastIndexOf("-");
            StringBuilder territoryName = new StringBuilder();
            for (int i = 1; i < startIndex1 - 1; i++) {
                territoryName.append(Utils.getUnformattedString(bossBarWords[i])).append(" ");
            }

            if (!territoryName.toString().equals(previousTerritoryName)) {
                newWar();
                previousTerritoryName = territoryName.toString();
                warStartTime = System.currentTimeMillis();
                initialStats = String.join(" ", bossBarWords);
            }
            latestStats = String.join(" ", bossBarWords);

            String health = Objects.requireNonNull(Utils.getUnformattedString(bossBarWords[startIndex1 + 2]));
            String defense = Objects.requireNonNull(Utils.getUnformattedString(bossBarWords[startIndex1 + 3]))
                    .replace("(", "").split("\\)")[0].replace("%", "");
            String damage = Objects.requireNonNull(Utils.getUnformattedString(bossBarWords[startIndex2 + 2]));
            String attacks = Objects.requireNonNull(Utils.getUnformattedString(bossBarWords[startIndex2 + 3]))
                    .replace("(", "").split("\\)")[0].replace("x", "");

            ehpDisplay = Math.round(Double.parseDouble(health) / (1.0 - (Double.parseDouble(defense) / 100.0)));
            lowerDpsDisplay = Double.parseDouble(damage.split("-")[0]) * Double.parseDouble(attacks);
            higherDpsDisplay = Double.parseDouble(damage.split("-")[1]) * Double.parseDouble(attacks);

            if (maxEhp == 0) {
                maxEhp = ehpDisplay;
                previousEhp = ehpDisplay;
                previousFiveEhp.add(ehpDisplay);
            }

            timeDisplay = (System.currentTimeMillis() - warStartTime) / 1000;
            if (timeDisplay != previousTime) {
                dps = previousEhp - ehpDisplay;
                previousEhp = ehpDisplay;

                if (firstDamageTime == -1 && dps > 0) {
                    firstDamageTime = System.currentTimeMillis();
                }

                if (previousFiveEhp.size() == 5) {
                    previousFiveEhp.remove(0);
                }

                previousFiveEhp.add(ehpDisplay);
                dpsFiveSec = Math.floor((previousFiveEhp.get(0) - ehpDisplay) / 5);

                if (firstDamageTime != -1 && System.currentTimeMillis() - firstDamageTime > 0) {
                    dpsSinceStart = (maxEhp - previousEhp) / ((System.currentTimeMillis() - firstDamageTime) / 1000.0);
                    timeRemaining = Math.floor(previousEhp / dpsSinceStart);
                }
            }

            previousTime = timeDisplay;
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void render(GuiGraphicsExtractor drawContext) {
        if (System.currentTimeMillis() - lastTimeInWar < 2000) {
            box(timeDisplay, ehpDisplay, lowerDpsDisplay, higherDpsDisplay, dps, dpsFiveSec, dpsSinceStart, timeRemaining)
                    .draw(drawContext);
        }
    }

    public static void warEnded(boolean warWon) {
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.nullToEmpty("§dTime in War: §b" +
                ((System.currentTimeMillis() - warStartTime) / 1000) + "s"));
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.nullToEmpty("§dAverage DPS: §b" +
                String.format("%,.0f", (warWon ? maxEhp : maxEhp - previousEhp) / ((System.currentTimeMillis() - firstDamageTime) / 1000f)).replace(" ", ",")));
        String[] statsSplit = initialStats.split(" - ");
        if (statsSplit.length >= 2) {
            Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.nullToEmpty("§dInitial Tower Stats: " +
                    String.join(" - ", Arrays.copyOfRange(statsSplit, 1, statsSplit.length))));
        }

        if (!warWon) {
            String[] latestStatsSplit = latestStats.split(" - ");
            if (latestStatsSplit.length >= 2) {
                Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.nullToEmpty("§dFinal Tower Stats: " +
                        String.join(" - ", Arrays.copyOfRange(latestStatsSplit, 1, latestStatsSplit.length))));
            }
        }

        newWar();
    }

    private static void newWar() {
        warStartTime = -1;
        firstDamageTime = -1;
        previousTime = 0;
        previousEhp = 0;
        previousFiveEhp = new ArrayList<>();
        dps = 0;
        dpsFiveSec = 0;
        dpsSinceStart = 0;
        maxEhp = 0;
        timeRemaining = 0;
        previousTerritoryName = "";
        initialStats = "";
        latestStats = "";

        AuraHandler.resetAura();
    }

    private static HudBox box(long time, double towerEhp, double lowerTowerDps, double upperTowerDps, double dps,
                              double dpsFiveSec, double dpsSinceStart, double timeRemaining) {
        List<Component> stats = new ArrayList<>();
        if (HUD.on("time")) stats.add(HUD.part("time", time + " Seconds"));
        addStat(stats, "ehp", "Tower EHP: ", Utils.getReadableNumber(towerEhp, 2));
        addStat(stats, "towerDps", "Tower DPS: ",
                Utils.getReadableNumber(lowerTowerDps, 2) + "-" + Utils.getReadableNumber(upperTowerDps, 2));
        addStat(stats, "dps1", "Team DPS/1s: ", Utils.getReadableNumber(dps, 2));
        addStat(stats, "dps5", "Team DPS/5s: ", Utils.getReadableNumber(dpsFiveSec, 2));
        addStat(stats, "dpsTotal", "Team DPS (total): ", Utils.getReadableNumber(dpsSinceStart, 2));
        addStat(stats, "remaining", "Estimated Time Remaining: ", dpsSinceStart == 0 ? "Unknown" : (int) timeRemaining + "s");

        Font font = Minecraft.getInstance().font;
        Component title = HUD.on("title") ? HUD.part("title", "War Info") : null;
        int textWidth = title == null ? 0 : font.width(title);
        for (Component stat : stats) textWidth = Math.max(textWidth, font.width(stat));
        int statsY = title == null ? 4 : 15;
        int width = textWidth + 10, height = statsY + 3 + 10 * stats.size();
        return new HudBox(HUD, width, height, (g, align) -> {
            if (title == null && stats.isEmpty()) return;
            boolean shadow = HUD.on("shadow");
            g.fill(0, 0, width, height, HUD.color("background"));
            if (title != null) g.text(font, title, 4 + align.offset(font.width(title), width - 8), 4, 0xFFFFFFFF, shadow);
            for (int i = 0; i < stats.size(); i++) {
                Component stat = stats.get(i);
                g.text(font, stat, 4 + align.offset(font.width(stat), width - 8), statsY + 10 * i, 0xFFFFFFFF, shadow);
            }
        }, (regions, align) -> {
            if (title != null) HudBox.addText(regions, title, 4 + align.offset(font.width(title), width - 8), 3, 1);
            for (int i = 0; i < stats.size(); i++) {
                Component stat = stats.get(i);
                HudBox.addText(regions, stat, 4 + align.offset(font.width(stat), width - 8), statsY + 10 * i - 1, 1);
            }
        });
    }

    private static void addStat(List<Component> stats, String part, String label, String value) {
        if (HUD.on(part)) stats.add(HUD.part(part, label, "text").append(HUD.part(part, value)));
    }

    public static Component onMessage(Component message) {

        String unformattedMessage = Utils.getUnformattedString(Utils.textWithoutTimeStamp(message).getString());
        if (unformattedMessage == null) return message;
        unformattedMessage = unformattedMessage.replaceAll(newWarMessagePrefix, "").replaceAll(repeatedWarMessagePrefix, "").replaceAll("\\s+", " ").trim();
        if (ConfigsHandler.getConfigBoolean("dpsInWars") && System.currentTimeMillis() - lastTimeInWar < 5000 && unformattedMessage.contains(previousTerritoryName.trim())) {
            // If you saw a tower health bar less than 5 seconds ago (if you're in a war)
            if (unformattedMessage.startsWith("You have taken control of ")) {
                warEnded(true);
            }
            if (unformattedMessage.startsWith("Your guild has lost the war for ") || unformattedMessage.startsWith("Your active attack was canceled and refunded to your headquarter")) {
                warEnded(false);
            }
        }
        return message;
    }

    public static InteractionResult onRenderBossBar(GuiGraphicsExtractor drawContext, int x, int y, BossEvent bossBar) {
        try {
            String bossBarText = bossBar.getName().getString();
            String[] bossBarWords = bossBarText.split(" ");


            if (ConfigsHandler.getConfigBoolean("dpsInWars") && bossBarText.contains("Tower") && bossBarWords.length >= 6) {
                try {
                    execute(bossBarWords);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return InteractionResult.SUCCESS;
    }
}
