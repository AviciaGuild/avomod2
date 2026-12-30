package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import cf.avicia.avomod2.utils.MessageType;
import cf.avicia.avomod2.utils.ScreenCoordinates;
import cf.avicia.avomod2.utils.Utils;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionResult;
import java.util.List;

public class BombBellTracker {
    public static final HudElement HUD = new HudElement("bombBellTracker", "Bomb bells", "bombBellTracker", "1,0.25,false",
            1F, 0x64646464, BombBellTracker::sample,
            HudOption.part("type", "Bomb", 0xFFFB00, "What the bomb gives."),
            HudOption.part("world", "World", 0xFFFB00, "The world it was thrown on. Click it with chat open to switch there."),
            HudOption.part("time", "Time left", 0xFFFB00, "How long the bomb still lasts."));

    private static final HashMap<String, ScreenCoordinates> bombBellCoordinates = new HashMap<>();
    private static final List<BombData> storedBombs = new ArrayList<>();

    private static Component row(BombData bomb) {
        int timeLeft = (int) bomb.getTimeLeft();
        MutableComponent row = Component.empty();
        String type = bomb.getBombType().getBombName() + " Bomb";
        if (HUD.on("world")) type += " on ";
        row.append(HUD.part("type", type)).append(HUD.part("world", bomb.getWorld()));
        String time = String.format("%02dm %02ds", timeLeft / 60, timeLeft % 60);
        return row.append(HUD.part("time", row.getString().isEmpty() ? time : " - " + time));
    }

    private static HudBox sample() {
        return HudBox.rows(HUD, List.of(row(new BombData("EU12", BombType.COMBAT_XP)), row(new BombData("EU38", BombType.LOOT))));
    }

    private static boolean isDuplicateBomb(BombData bomb) {
        return storedBombs.stream().anyMatch(bombData -> bombData.getWorld().equals(bomb.getWorld()) &&
                bombData.getBombType().equals(bomb.getBombType()));
    }

    public static void render(GuiGraphicsExtractor drawContext) {
        if (!ConfigsHandler.getConfigBoolean("bombBellTracker")) return;
        storedBombs.removeIf(bomb -> bomb.getTimeLeft() <= 0);
        storedBombs.sort(Comparator.comparing(BombData::getTimeLeft));
        List<Component> rows = storedBombs.stream().map(BombBellTracker::row).toList();
        HudBox box = HudBox.rows(HUD, rows);
        bombBellCoordinates.clear();
        for (int i = 0; i < rows.size(); i++) {
            bombBellCoordinates.put(storedBombs.get(i).getWorld(), box.rowBounds(rows.get(i), i));
        }
        box.draw(drawContext);
    }

    public static Component onMessage(Component message) {
        if (!ConfigsHandler.getConfigBoolean("bombBellTracker")) return message;
        BombData bombData = parse(message);
        if (bombData != null && !isDuplicateBomb(bombData)) {
            storedBombs.add(bombData);
        }
        return message;
    }

    private static final Pattern BOMB_PATTERN = Pattern.compile(".+ has thrown an? (?<bombName>.+) Bomb on (?<world>.{2}\\d+)");

    /** The bomb announced in a bomb bell chat message, or null if it isn't one (or the bomb type is unknown). */
    static BombData parse(Component message) {
        if (Utils.getMessageType(message) != MessageType.BOMB_BELL) return null;
        Matcher matcher = BOMB_PATTERN.matcher(Utils.getChatMessageWithOnlyMessage(message));
        if (!matcher.find()) return null;
        BombType bombType = BombType.getBombType(matcher.group("bombName"));
        return bombType == null ? null : new BombData(matcher.group("world"), bombType);
    }

    public static InteractionResult mouseClicked(double mouseX, double mouseY) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("bombBellTracker")
                || !ConfigsHandler.getConfigBoolean("bombBellSwitchWorld")) return InteractionResult.SUCCESS;
        for (Map.Entry<String, ScreenCoordinates> bombBellCoordinate : bombBellCoordinates.entrySet()) {
            if (bombBellCoordinate.getValue().mouseIn((int) mouseX, (int) mouseY)) {
                if (Minecraft.getInstance().getConnection() != null) {
                    Minecraft.getInstance().getConnection().sendCommand("switch " + bombBellCoordinate.getKey());
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

        enum BombType {
        COMBAT_XP("Combat Experience"),
        PROFESSION_XP("Profession Experience"),
        PROFESSION_SPEED("Profession Speed"),
        DUNGEON("Dungeon"),
        LOOT("Loot"),
        LOOT_CHEST("Loot Chest");

        private final String bombName;

        BombType(String bombName) {
            this.bombName = bombName;
        }

        public static BombType getBombType(String bombName) {
            Optional<BombType> optional = Arrays.stream(values()).filter(e -> e.bombName.equals(bombName)).findFirst();

            return optional.orElse(null);
        }

        public static int getTimeRemaining(BombType bombType) {
            return switch (bombType) {
                case PROFESSION_SPEED, DUNGEON -> 600;
                default -> 1200;
            };
        }

        public String getBombName() {
            return bombName;
        }
    }

    public static class BombData {
        private final String world;
        private final long startTime;
        private final BombType bombType;

        public BombData(String world, BombType bombType) {
            this.world = world;
            this.bombType = bombType;

            startTime = System.currentTimeMillis();
        }

        public String getWorld() {
            return world;
        }

        public double getTimeLeft() {
            return BombType.getTimeRemaining(this.bombType) - ((System.currentTimeMillis() - startTime) / 1000.0);
        }

        public BombType getBombType() {
            return bombType;
        }
    }

}
