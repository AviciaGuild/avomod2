package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.configs.locations.LocationsHandler;
import cf.avicia.avomod2.client.locationselements.Element;
import cf.avicia.avomod2.client.locationselements.ElementGroup;
import cf.avicia.avomod2.client.locationselements.RectangleElement;
import cf.avicia.avomod2.client.locationselements.TextElement;
import cf.avicia.avomod2.utils.MessageType;
import cf.avicia.avomod2.utils.ScreenCoordinates;
import cf.avicia.avomod2.utils.Utils;
import java.awt.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import java.util.List;

public class BombBellTracker {
    private static final HashMap<String, ScreenCoordinates> bombBellCoordinates = new HashMap<>();
    private static final List<BombData> storedBombs = new ArrayList<>();

    public static ElementGroup getElementsToDraw(List<BombData> storedBombs) {
        List<BombData> bombsToRemove = storedBombs.stream().filter(storedBomb -> storedBomb.getTimeLeft() <= 0).toList();
        storedBombs.removeAll(bombsToRemove);
        storedBombs.sort(Comparator.comparing(BombData::getTimeLeft));

        final int rectangleHeight = 12;
        final float scale = 1F;
        ArrayList<Element> elementsList = new ArrayList<>();
        AtomicReference<Float> y = new AtomicReference<>(LocationsHandler.getStartY("bombBellTracker", scale));

        storedBombs.forEach(storedBomb -> {
            double timeLeft = storedBomb.getTimeLeft();
            int minutesLeft = (int) timeLeft / 60;
            int secondsLeft = (int) timeLeft % 60;
            String message = String.format("%s Bomb on %s - %02dm %02ds", storedBomb.getBombType().getBombName(), storedBomb.getWorld(), minutesLeft, secondsLeft);

            int rectangleWidth = Minecraft.getInstance().font.width(message) + 4;
            float x = LocationsHandler.getStartX("bombBellTracker", rectangleWidth, scale);

            elementsList.add(new RectangleElement(x, y.get(), rectangleWidth, rectangleHeight, new Color(100, 100, 100, 100)));
            elementsList.add(new TextElement(message, x + 2, y.get() + 2, new Color(255, 251, 0)));
            bombBellCoordinates.put(storedBomb.getWorld(), new ScreenCoordinates(x, y.get(), x + rectangleWidth, y.get() + rectangleHeight));
            y.updateAndGet(v -> v + rectangleHeight);
        });

        return new ElementGroup("bombBellTracker", scale, elementsList);
    }

    public static List<BombData> getSampleData() {
        return Arrays.asList(
                new BombData("12", BombType.COMBAT_XP),
                new BombData("38", BombType.LOOT)
        );
    }

    private static boolean isDuplicateBomb(BombData bomb) {
        return storedBombs.stream().anyMatch(bombData -> bombData.getWorld().equals(bomb.getWorld()) &&
                bombData.getBombType().equals(bomb.getBombType()));
    }

    public static void render(GuiGraphicsExtractor drawContext) {
        if (!ConfigsHandler.getConfigBoolean("bombBellTracker")) return;
        getElementsToDraw(storedBombs).draw(drawContext);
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
