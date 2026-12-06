package cf.avicia.avomod2.client.renderer.totem;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.inventoryoverlay.item.DroppedBy;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How many spawn spots a Mob Totem would cover where you stand, and how many placed totems cover. Uses every mob in
 * the item data that drops something (mobs that drop nothing aren't in the data) and the same range as the
 * recommendation: spot centre within 20 blocks horizontally and 8 vertically.
 * <ul>
 *   <li>Preview at your position: shown automatically within 30 blocks of a totem recommendation, or anywhere with
 *       /am totem preview or its keybind. A ring around your feet and a line above the hotbar.</li>
 *   <li>Placed totems near you ({@link TotemTracker}): a floating label with what they cover.</li>
 * </ul>
 */
public final class TotemPreview {
    /** A spawn spot of a named mob. */
    record MobSpot(String mob, TotemPlanner.Spot spot) {}

    /** What a totem at a position covers: mob -> number of spots, and the spots themselves (for drawing). */
    record Coverage(double x, double y, double z, Map<String, Integer> counts, List<MobSpot> covered, List<MobSpot> vertical) {}

    private static final double RADIUS = TotemPlanner.DEFAULT_RADIUS;
    private static final double AUTO_DISTANCE = 30;
    private static final double PLACED_LABEL_DISTANCE = 64;
    private static final int PREVIEW_COLOR = 0xFF55FFFF;
    private static final int COVERED_COLOR = 0xFF55FF55;
    private static final int VERTICAL_COLOR = 0xFFFF5555;

    private static boolean manual = false;
    private static KeyBinding keyBinding;
    private static int tickCounter = 0;
    private static Coverage preview = null;
    private static final List<Coverage> placed = new ArrayList<>();
    private static final List<TotemTracker.Placed> placedTotems = new ArrayList<>();

    private static Map<String, WynnItem> indexedItems = null;
    private static List<MobSpot> index = List.of();
    /** Mob -> names of the items it drops (from the items' "dropped by" lists). */
    private static Map<String, List<String>> mobDrops = Map.of();

    private TotemPreview() {}

    public static void initKeybind() {
        keyBinding = new KeyBinding("Toggle Mob Totem preview", InputUtil.UNKNOWN_KEY.getCode(), AvoMod2Client.avomodCategory);
        KeyBindingRegistryImpl.registerKeyBinding(keyBinding);
    }

    /** Toggles the preview anywhere (/am totem preview, keybind). Returns the new state. */
    public static boolean toggle() {
        manual = !manual;
        if (!manual) preview = null;
        return manual;
    }

    private static boolean previewWanted(MinecraftClient client) {
        if (manual) return true;
        TotemPlanner.Plan plan = TotemHighlight.currentPlan();
        return plan != null && Math.hypot(plan.x() - client.player.getX(), plan.z() - client.player.getZ()) <= AUTO_DISTANCE;
    }

    public static void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (keyBinding != null) {
            while (keyBinding.wasPressed()) {
                boolean on = toggle();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA)
                            .append(Text.literal("Mob Totem preview " + (on ? "on" : "off")).formatted(Formatting.GRAY)), false);
                }
            }
        }
        if (client.world == null || client.player == null || ++tickCounter % 10 != 0) return;
        rebuildIndexIfNeeded();
        ClientWorld world = client.world;
        preview = previewWanted(client)
                ? coverage(world, Math.floor(client.player.getX()) + 0.5, client.player.getBlockY(), Math.floor(client.player.getZ()) + 0.5)
                : null;
        placed.clear();
        placedTotems.clear();
        for (TotemTracker.Placed totem : TotemTracker.active()) {
            if (Math.hypot(totem.x() - client.player.getX(), totem.z() - client.player.getZ()) > PLACED_LABEL_DISTANCE) continue;
            placed.add(coverage(world, totem.x() + 0.5, totem.y(), totem.z() + 0.5));
            placedTotems.add(totem);
        }
    }

    /** All mobs' spawn spots from the item data (deduplicated), rebuilt when the item data changes. */
    private static void rebuildIndexIfNeeded() {
        Map<String, WynnItem> items = ItemsDataHandler.items;
        if (items == null || items == indexedItems) return;
        Set<String> seen = new LinkedHashSet<>();
        List<MobSpot> out = new ArrayList<>();
        Map<String, Set<String>> drops = new HashMap<>();
        for (WynnItem item : items.values()) {
            if (item.droppedBy == null) continue;
            for (DroppedBy mob : item.droppedBy) {
                if (mob.name == null) continue;
                if (item.name != null) drops.computeIfAbsent(mob.name, k -> new java.util.TreeSet<>()).add(item.name);
                if (mob.coords == null) continue;
                for (List<Integer> c : mob.coords) {
                    if (c == null || c.size() < 3) continue;
                    if (!seen.add(mob.name + "|" + c.get(0) + "|" + c.get(1) + "|" + c.get(2))) continue;
                    out.add(new MobSpot(mob.name, new TotemPlanner.Spot(c.get(0), c.get(1), c.get(2), c.size() > 3 ? c.get(3) : 0)));
                }
            }
        }
        index = out;
        Map<String, List<String>> dropLists = new HashMap<>();
        drops.forEach((mob, names) -> dropLists.put(mob, new ArrayList<>(names)));
        mobDrops = dropLists;
        indexedItems = items;
    }

    /** What a totem at (x, y, z) covers. */
    static Coverage coverage(ClientWorld world, double x, double y, double z) {
        Map<String, Integer> counts = new HashMap<>();
        List<MobSpot> covered = new ArrayList<>(), vertical = new ArrayList<>();
        for (MobSpot ms : index) {
            if (Math.hypot(ms.spot().x() - x, ms.spot().z() - z) > RADIUS) continue;
            TotemPlanner.Spot spot = ms.spot().withLevel(TotemHighlight.countingLevel(world, ms.spot()));
            if (TotemPlanner.inRange(spot, x, z, y, RADIUS)) {
                counts.merge(ms.mob(), 1, Integer::sum);
                covered.add(new MobSpot(ms.mob(), spot));
            } else {
                vertical.add(new MobSpot(ms.mob(), spot));
            }
        }
        // Most spots first.
        Map<String, Integer> sorted = new LinkedHashMap<>();
        counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return new Coverage(x, y, z, sorted, covered, vertical);
    }

    /** "2 Plasmatic Shellwalker, 1 Fungal Parasite" (at most a few mobs), or null if nothing is covered. */
    static String summary(Coverage c, int maxMobs) {
        if (c.counts().isEmpty()) return null;
        List<String> parts = new ArrayList<>();
        int shown = 0, rest = 0;
        for (Map.Entry<String, Integer> e : c.counts().entrySet()) {
            if (shown++ < maxMobs) parts.add(e.getValue() + " " + e.getKey());
            else rest += e.getValue();
        }
        return String.join(", ", parts) + (rest > 0 ? ", +" + rest + " more" : "");
    }

    /** The current preview summary ("2 Muddy Zombie, ..."), null if nothing covered or the preview is off (for tests). */
    public static String previewSummary() {
        return preview == null ? null : summary(preview, 10);
    }

    public static boolean previewShown() {
        return preview != null;
    }

    /** Rings and spot circles (AFTER_ENTITIES, gizmos). */
    public static void render(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (preview == null || client.world == null) return;
        ClientWorld world = client.world;
        TotemHighlight.circle(world, preview.x(), preview.z(), RADIUS, 96, PREVIEW_COLOR, 2, preview.y(), 8);
        for (MobSpot ms : preview.covered()) dot(world, ms.spot(), COVERED_COLOR, preview.y());
        for (MobSpot ms : preview.vertical()) dot(world, ms.spot(), VERTICAL_COLOR, preview.y());
    }

    private static void dot(ClientWorld world, TotemPlanner.Spot spot, int color, double ref) {
        double level = Double.isNaN(spot.level()) ? TotemHighlight.spotLevel(world, spot) : spot.level();
        if (Double.isNaN(level)) level = ref;
        GizmoDrawing.line(new Vec3d(spot.x(), level, spot.z()), new Vec3d(spot.x(), level + 2, spot.z()), color, 3);
    }

    /** Labels over placed totems (BEFORE_ENTITIES, text goes through the render command queue). */
    public static void renderLabels(WorldRenderContext ctx) {
        for (int i = 0; i < placed.size(); i++) {
            Coverage c = placed.get(i);
            TotemTracker.Placed totem = placedTotems.get(i);
            String summary = summary(c, 4);
            List<Text> lines = List.of(
                    Text.literal(totem.owner() + "'s totem covers").formatted(Formatting.AQUA),
                    Text.literal(summary == null ? "no known spawn spots" : summary).formatted(summary == null ? Formatting.GRAY : Formatting.WHITE));
            TotemHighlight.label(ctx, c.x(), c.y() + 3.5, c.z(), lines, false);
        }
    }

    /**
     * The preview as a movable HUD element (key "totemPreview", "Edit AvoMod Locations"): a title line, then one line
     * per mob with what it drops, e.g. "2 Plasmatic Shellwalker · Glowing Shell, Plasma Goo".
     */
    public static void renderHud(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (preview == null || client.player == null) return;
        getElementsToDraw(previewLines(preview)).draw(context);
    }

    /** Text lines (legacy colour codes) for a coverage. */
    static List<String> previewLines(Coverage c) {
        List<String> lines = new ArrayList<>();
        int total = c.counts().values().stream().mapToInt(Integer::intValue).sum();
        if (total == 0) {
            lines.add("§bTotem here: §7no known spawn spots in range");
            return lines;
        }
        lines.add("§bTotem here: §fcovers " + total + " spawn spot" + (total == 1 ? "" : "s"));
        int shown = 0;
        for (Map.Entry<String, Integer> e : c.counts().entrySet()) {
            if (shown++ == 4) {
                lines.add("§7+" + (c.counts().size() - 4) + " more mobs");
                break;
            }
            lines.add("§f" + e.getValue() + " " + e.getKey() + dropsSuffix(e.getKey()));
        }
        return lines;
    }

    /** " · Glowing Shell, Plasma Goo" (at most two drops), or "" if unknown. */
    private static String dropsSuffix(String mob) {
        List<String> drops = mobDrops.getOrDefault(mob, List.of());
        if (drops.isEmpty()) return "";
        String shown = String.join(", ", drops.subList(0, Math.min(2, drops.size())));
        return " §7· " + shown + (drops.size() > 2 ? " +" + (drops.size() - 2) : "");
    }

    public static cf.avicia.avomod2.client.locationselements.ElementGroup getElementsToDraw(List<String> lines) {
        MinecraftClient client = MinecraftClient.getInstance();
        List<cf.avicia.avomod2.client.locationselements.Element> elements = new ArrayList<>();
        float scale = 1F;
        int rowHeight = 12;
        int width = lines.stream().mapToInt(l -> client.textRenderer.getWidth(l)).max().orElse(0) + 4;
        float startX = cf.avicia.avomod2.client.configs.locations.LocationsHandler.getStartX("totemPreview", width, scale);
        float startY = cf.avicia.avomod2.client.configs.locations.LocationsHandler.getStartY("totemPreview", scale);
        for (int i = 0; i < lines.size(); i++) {
            elements.add(new cf.avicia.avomod2.client.locationselements.RectangleElement(startX, startY + i * rowHeight, width, rowHeight,
                    new java.awt.Color(0, 0, 0, 120)));
            elements.add(new cf.avicia.avomod2.client.locationselements.TextElement(lines.get(i), startX + 2, startY + i * rowHeight + 2,
                    java.awt.Color.WHITE));
        }
        return new cf.avicia.avomod2.client.locationselements.ElementGroup("totemPreview", scale, elements);
    }

    /** Sample for the locations editor. */
    public static List<String> sampleLines() {
        return List.of("§bTotem here: §fcovers 3 spawn spots", "§f2 Plasmatic Shellwalker §7· Glowing Shell, Plasma Goo",
                "§f1 Fungal Parasite §7· Paralyzing Spores");
    }
}
