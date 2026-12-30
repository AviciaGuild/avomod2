package cf.avicia.avomod2.client.renderer.totem;

import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.inventoryoverlay.item.DroppedBy;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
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
    public static final HudElement HUD = new HudElement("totemPreview", "Totem preview", null, "0,0.35,true", 1F, 0x78000000,
            TotemPreview::sample,
            HudOption.part("title", "Title", 0x55FFFF, ""),
            HudOption.color("text", "Mobs", 0xFFFFFF, "Spawn spots a totem placed here would cover, per mob."),
            HudOption.part("drops", "Drops", 0xAAAAAA, "What the mob drops."),
            HudOption.slider("maxMobs", "Mobs listed", 4, 1, 12, 1));
    /** For the editor, which can be opened before the item data has loaded. */
    private static final Map<String, List<String>> SAMPLE_DROPS = Map.of(
            "Plasmatic Shellwalker", List.of("Glowing Shell", "Plasma Goo"), "Fungal Parasite", List.of("Paralyzing Spores"));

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
    private static KeyMapping keyBinding;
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
        keyBinding = new KeyMapping("Toggle Mob Totem preview", InputConstants.UNKNOWN.getValue(), AvoMod2Client.avomodCategory);
        KeyMappingHelper.registerKeyMapping(keyBinding);
    }

    /** Toggles the preview anywhere (/am totem preview, keybind). Returns the new state. */
    public static boolean toggle() {
        manual = !manual;
        if (!manual) preview = null;
        return manual;
    }

    private static boolean previewWanted(Minecraft client) {
        if (manual) return true;
        TotemPlanner.Plan plan = TotemHighlight.currentPlan();
        return plan != null && Math.hypot(plan.x() - client.player.getX(), plan.z() - client.player.getZ()) <= AUTO_DISTANCE;
    }

    public static void onTick() {
        Minecraft client = Minecraft.getInstance();
        if (keyBinding != null) {
            while (keyBinding.consumeClick()) {
                boolean on = toggle();
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                            .append(Component.literal("Mob Totem preview " + (on ? "on" : "off")).withStyle(ChatFormatting.GRAY)));
                }
            }
        }
        if (client.level == null || client.player == null || ++tickCounter % 10 != 0) return;
        rebuildIndexIfNeeded();
        ClientLevel world = client.level;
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
    static Coverage coverage(ClientLevel world, double x, double y, double z) {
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
    public static void render(LevelSubmitContext ctx) {
        Minecraft client = Minecraft.getInstance();
        if (preview == null || client.level == null) return;
        ClientLevel world = client.level;
        TotemHighlight.circle(world, preview.x(), preview.z(), RADIUS, 96, PREVIEW_COLOR, 2, preview.y(), 8);
        for (MobSpot ms : preview.covered()) dot(world, ms.spot(), COVERED_COLOR, preview.y());
        for (MobSpot ms : preview.vertical()) dot(world, ms.spot(), VERTICAL_COLOR, preview.y());
    }

    private static void dot(ClientLevel world, TotemPlanner.Spot spot, int color, double ref) {
        double level = Double.isNaN(spot.level()) ? TotemHighlight.spotLevel(world, spot) : spot.level();
        if (Double.isNaN(level)) level = ref;
        Gizmos.line(new Vec3(spot.x(), level, spot.z()), new Vec3(spot.x(), level + 2, spot.z()), color, 3);
    }

    /** Labels over placed totems (BEFORE_ENTITIES, text goes through the render command queue). */
    public static void renderLabels(LevelSubmitContext ctx) {
        for (int i = 0; i < placed.size(); i++) {
            Coverage c = placed.get(i);
            TotemTracker.Placed totem = placedTotems.get(i);
            String summary = summary(c, 4);
            List<Component> lines = List.of(
                    Component.literal(totem.owner() + "'s totem covers").withStyle(ChatFormatting.AQUA),
                    Component.literal(summary == null ? "no known spawn spots" : summary).withStyle(summary == null ? ChatFormatting.GRAY : ChatFormatting.WHITE));
            TotemHighlight.label(ctx, c.x(), c.y() + 3.5, c.z(), lines, false);
        }
    }

    /**
     * The preview as a movable HUD element (see {@link #HUD}): a title line, then one line
     * per mob with what it drops, e.g. "2 Plasmatic Shellwalker · Glowing Shell, Plasma Goo".
     */
    public static void renderHud(GuiGraphicsExtractor context) {
        if (preview == null || Minecraft.getInstance().player == null) return;
        box(preview.counts()).draw(context);
    }

    /** @param counts spawn spots in range per mob */
    private static List<Component> previewLines(Map<String, Integer> counts) {
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        Component title = HUD.part("title", "Totem here: ");
        if (total == 0) return List.of(title.copy().append(HUD.text("no known spawn spots in range", "drops")));
        List<Component> lines = new ArrayList<>();
        lines.add(title.copy().append(HUD.text("covers " + total + " spawn spot" + (total == 1 ? "" : "s"), "text")));
        int maxMobs = (int) HUD.number("maxMobs"), shown = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (shown++ == maxMobs) {
                lines.add(HUD.text("+" + (counts.size() - maxMobs) + " more mobs", "drops"));
                break;
            }
            lines.add(HUD.text(e.getValue() + " " + e.getKey(), "text").append(HUD.text(dropsSuffix(e.getKey()), "drops")));
        }
        return lines;
    }

    /** " · Glowing Shell, Plasma Goo" (at most two drops), or "" if unknown. */
    private static String dropsSuffix(String mob) {
        List<String> drops = HUD.on("drops") ? mobDrops.getOrDefault(mob, SAMPLE_DROPS.getOrDefault(mob, List.of())) : List.of();
        if (drops.isEmpty()) return "";
        String shown = String.join(", ", drops.subList(0, Math.min(2, drops.size())));
        return " · " + shown + (drops.size() > 2 ? " +" + (drops.size() - 2) : "");
    }

    private static HudBox box(Map<String, Integer> counts) {
        List<Component> lines = previewLines(counts);
        return HudBox.rows(HUD, lines, lines.stream().mapToInt(HudBox::textWidth).max().orElse(0));
    }

    private static HudBox sample() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("Plasmatic Shellwalker", 2);
        counts.put("Fungal Parasite", 1);
        return box(counts);
    }
}
