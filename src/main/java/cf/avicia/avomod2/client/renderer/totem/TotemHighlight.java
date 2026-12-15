package cf.avicia.avomod2.client.renderer.totem;

import cf.avicia.avomod2.client.renderer.territoryhighlight.SurfaceHeights;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/**
 * Shows a totem recommendation in the world, on the terrain: the totem's range as a ring, the recommended spot with a
 * label, and the mob's spawn spots (so it's clear why that spot was picked). Set from the item info panel.
 */
public final class TotemHighlight {
    private static TotemPlanner.Plan plan = null;
    private static List<TotemPlanner.Spot> allSpots = List.of();
    private static String mobName = "";
    private static double radius = TotemPlanner.DEFAULT_RADIUS;
    private static boolean nearestMode = false;
    private static long setAtMillis = 0;
    /** Whether a Mob Totem has been seen at the recommended spot (so its expiry clears the highlight). */
    private static boolean totemSeen = false;
    private static int tickCounter = 0;
    private static final long TIMEOUT_MILLIS = 30 * 60 * 1000;

    private static final int RING_COLOR = 0xFFB060FF;      // purple, like the item beacon
    private static final int COVERED_COLOR = 0xFF55FF55;   // spawn spots inside the range
    private static final int OTHER_COLOR = 0xFFFFAA00;     // spawn spots outside it
    private static final int VERTICAL_COLOR = 0xFFFF5555;  // horizontally in range but too high or low
    private static final double DRAW_DISTANCE = 96;        // spawn spot circles are only drawn this close
    private static final double SPOT_LABEL_DISTANCE = 48;  // spawn spot labels only this close, to avoid clutter
    private static final double LABEL_DISTANCE = 64;       // the "Place Mob Totem here" label only this close

    private TotemHighlight() {}

    public static void set(TotemPlanner.Plan newPlan, List<TotemPlanner.Spot> spots, String mob, double totemRadius) {
        plan = newPlan;
        allSpots = spots;
        mobName = mob;
        radius = totemRadius;
        setAtMillis = System.currentTimeMillis();
    }

    /**
     * Plans a totem spot for the mob, shows it, points the item beacon at it and says so in chat (with links to switch
     * between the best spot nearby and the best spot for the nearest group of spawns).
     *
     * @param nearest true: best placement for the spawn group closest to the player; false: most spots covered nearby
     */
    public static void start(List<TotemPlanner.Spot> spots, String mob, boolean nearest) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || spots.isEmpty()) return;
        double px = client.player.getX(), pz = client.player.getZ();
        // Floor levels where the world is loaded, so the vertical range (+-8) can be checked.
        ClientLevel world = client.level;
        if (world != null) spots = spots.stream().map(sp -> Double.isNaN(sp.level()) ? sp.withLevel(countingLevel(world, sp)) : sp).toList();
        TotemPlanner.Plan newPlan = nearest ? TotemPlanner.planNearest(spots, px, pz, TotemPlanner.DEFAULT_RADIUS)
                : TotemPlanner.plan(spots, px, pz, TotemPlanner.DEFAULT_RADIUS);
        if (newPlan == null) return;
        int x = (int) Math.floor(newPlan.x()), z = (int) Math.floor(newPlan.z());
        cf.avicia.avomod2.utils.BeaconManager.setItemBeacon(new cf.avicia.avomod2.utils.Coordinates(x, 0, z), "Totem: " + mob, 0);
        set(newPlan, spots, mob, TotemPlanner.DEFAULT_RADIUS);
        nearestMode = nearest;
        setAtMillis = System.currentTimeMillis();
        totemSeen = false;

        net.minecraft.network.chat.MutableComponent message = Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Totem spot for " + mob + (nearest ? " (nearest group): " : ": ")).withStyle(ChatFormatting.GRAY))
                .append(Component.literal(x + ", " + z).withStyle(ChatFormatting.AQUA));
        String place = cf.avicia.avomod2.inventoryoverlay.util.LocationNames.describe(x, z);
        if (place != null) message.append(Component.literal("  " + place).withStyle(ChatFormatting.WHITE));
        message.append(Component.literal("  " + cf.avicia.avomod2.inventoryoverlay.util.LocationNames.formatDistance(Math.hypot(x - px, z - pz)) + " away").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("  covers " + newPlan.covered().size() + " spawn spot" + (newPlan.covered().size() == 1 ? "" : "s")
                        + (newPlan.covered().size() < newPlan.considered() ? " (" + newPlan.considered() + (nearest ? " in this group" : " within 600m")
                        + ", the rest are too far apart)" : "") + "  ").withStyle(ChatFormatting.GRAY))
                .append(command(nearest ? "[Best nearby]" : "[Nearest group]", nearest ? "/am totem best" : "/am totem nearest", ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal(" "))
                .append(command("[Clear]", "/am totem clear", ChatFormatting.RED));
        client.player.displayClientMessage(message, false);
        client.player.displayClientMessage(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Purple ring").withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal(" = totem range (20 blocks, like Wynncraft's own ring), ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("green").withStyle(ChatFormatting.GREEN))
                .append(Component.literal(" = spawn areas it covers, ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("red").withStyle(ChatFormatting.RED))
                .append(Component.literal(" = more than 8 blocks above/below, ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("orange").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" = further away. Clears when your totem there expires (or /am totem clear).").withStyle(ChatFormatting.GRAY)), false);
    }

    /** Re-plans the current mob in the other mode (from the chat links / /am totem). False if nothing is shown. */
    public static boolean replan(boolean nearest) {
        if (plan == null) return false;
        start(allSpots, mobName, nearest);
        return true;
    }

    private static Component command(String label, String command, ChatFormatting color) {
        return Component.literal(label).withStyle(style -> style.withColor(color).withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(command)));
    }

    public static void clear() {
        plan = null;
        allSpots = List.of();
        totemSeen = false;
    }

    public static boolean isActive() {
        return plan != null;
    }

    /** The current recommendation, or null. */
    public static TotemPlanner.Plan currentPlan() {
        return plan;
    }

    /** "Muddy Zombie at 113, -1874" for /am beacon, or null. */
    public static String describe() {
        return plan == null ? null : mobName + " at " + (int) Math.floor(plan.x()) + ", " + (int) Math.floor(plan.z());
    }

    /**
     * Clears the highlight on its own: when a Mob Totem at the spot runs out (see {@link TotemTracker}), or after 30
     * minutes. Called every client tick, checks once a second.
     */
    public static void onTick() {
        Minecraft client = Minecraft.getInstance();
        if (plan == null || client.level == null || client.player == null || ++tickCounter % 20 != 0) return;
        if (System.currentTimeMillis() - setAtMillis > TIMEOUT_MILLIS) {
            clearWithMessage("Totem spot for " + mobName + " cleared after 30 minutes");
            return;
        }
        if (!totemSeen) refineWithLoadedHeights(client);
        // A known Mob Totem at the spot (from its chat message or label): clear once it has run out. Tracked by time,
        // so unloading the area (or /class) doesn't clear it early.
        TotemTracker.Placed here = null;
        for (TotemTracker.Placed t : TotemTracker.active()) {
            if (Math.hypot(t.x() + 0.5 - plan.x(), t.z() + 0.5 - plan.z()) <= radius) here = t;
        }
        if (here != null) {
            totemSeen = true;
        } else if (totemSeen) {
            clearWithMessage("The Mob Totem there ran out, totem spot for " + mobName + " cleared");
        }
    }

    /**
     * Spots whose area wasn't loaded when the plan was made have no height yet, so the vertical range couldn't be
     * checked for them. Once their chunks load, fill the heights in and plan again (same mode). Silent unless the
     * recommendation changes. Not done once the player's totem stands there, so the spot doesn't move under it.
     */
    private static void refineWithLoadedHeights(Minecraft client) {
        ClientLevel world = client.level;
        boolean filled = false;
        List<TotemPlanner.Spot> updated = new java.util.ArrayList<>(allSpots.size());
        for (TotemPlanner.Spot spot : allSpots) {
            if (Double.isNaN(spot.level())) {
                double level = countingLevel(world, spot);
                if (!Double.isNaN(level)) {
                    updated.add(spot.withLevel(level));
                    filled = true;
                    continue;
                }
            }
            updated.add(spot);
        }
        if (!filled) return;
        double px = client.player.getX(), pz = client.player.getZ();
        TotemPlanner.Plan newPlan = nearestMode ? TotemPlanner.planNearest(updated, px, pz, radius) : TotemPlanner.plan(updated, px, pz, radius);
        if (newPlan == null) return;
        boolean changed = Math.hypot(newPlan.x() - plan.x(), newPlan.z() - plan.z()) > 3 || newPlan.covered().size() != plan.covered().size();
        allSpots = updated;
        plan = newPlan;
        if (!changed) return;
        int x = (int) Math.floor(newPlan.x()), z = (int) Math.floor(newPlan.z());
        cf.avicia.avomod2.utils.BeaconManager.setItemBeacon(new cf.avicia.avomod2.utils.Coordinates(x, 0, z), "Totem: " + mobName, 0);
        client.player.displayClientMessage(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Totem spot updated now that the area is loaded: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(x + ", " + z).withStyle(ChatFormatting.AQUA))
                .append(Component.literal("  covers " + newPlan.covered().size() + " spawn spot" + (newPlan.covered().size() == 1 ? "" : "s")).withStyle(ChatFormatting.GRAY)), false);
    }

    private static void clearWithMessage(String message) {
        cf.avicia.avomod2.utils.BeaconManager.clearItemBeacon(); // also clears this highlight
        clear();
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.displayClientMessage(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal(message).withStyle(ChatFormatting.GRAY)), false);
        }
    }

    public static boolean isActiveFor(String mob) {
        return plan != null && mob.equals(mobName);
    }

    /** Called every frame (AFTER_ENTITIES, gizmos like the territory outline). */
    public static void render(WorldRenderContext ctx) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;
        if (plan == null || world == null || client.player == null) return;
        SurfaceHeights.beginFrame(client.player.blockPosition().getY());
        double px = client.player.getX(), pz = client.player.getZ();
        if (Math.hypot(plan.x() - px, plan.z() - pz) > radius + DRAW_DISTANCE * 2) return;

        // Totem range, at the level of the spawn spots it covers (a cave if they are in one).
        double ref = referenceLevel(world, client.player.getY());
        circle(world, plan.x(), plan.z(), radius, 128, RING_COLOR, 3, ref, 12);
        // Where to stand: a small cross and a post.
        double y = heightOr(heightAt(world, plan.x(), plan.z(), ref, 12), ref);
        Gizmos.line(new Vec3(plan.x() - 1.5, y + 0.1, plan.z()), new Vec3(plan.x() + 1.5, y + 0.1, plan.z()), RING_COLOR, 4);
        Gizmos.line(new Vec3(plan.x(), y + 0.1, plan.z() - 1.5), new Vec3(plan.x(), y + 0.1, plan.z() + 1.5), RING_COLOR, 4);
        Gizmos.line(new Vec3(plan.x(), y, plan.z()), new Vec3(plan.x(), y + 3, plan.z()), RING_COLOR, 4);

        // Spawn spots of the mob: green inside the range, orange outside.
        for (TotemPlanner.Spot spot : allSpots) {
            if (Math.hypot(spot.x() - px, spot.z() - pz) > DRAW_DISTANCE) continue;
            boolean covered = plan.covered().contains(spot);
            int color = covered ? COVERED_COLOR : verticallyOut(spot) ? VERTICAL_COLOR : OTHER_COLOR;
            double level = heightOr(spotLevel(world, spot), ref);
            double r = Math.max(1.5, spot.radius());
            circle(world, spot.x(), spot.z(), r, r > 8 ? 48 : 20, color, 2, level, 6);
            // A short post at the centre, where its label floats.
            Gizmos.line(new Vec3(spot.x(), level, spot.z()), new Vec3(spot.x(), level + 1.5, spot.z()), color, 3);
        }
    }

    /**
     * The "Place Mob Totem here" label. Called BEFORE_ENTITIES: text goes through the render command queue, which is
     * drawn with the entities (submitting it afterwards is too late).
     */
    public static void renderLabel(WorldRenderContext ctx) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;
        if (plan == null || world == null || client.player == null) return;
        double px = client.player.getX(), pz = client.player.getZ();
        double ref = referenceLevel(world, client.player.getY());
        // Further away the item beacon (with its own name and distance) shows the way; the label would only overlap it.
        boolean showMain = Math.hypot(plan.x() - px, plan.z() - pz) <= LABEL_DISTANCE;
        int covered = plan.covered().size();
        List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.literal("Place Mob Totem here").withStyle(ChatFormatting.LIGHT_PURPLE));
        java.util.Map<String, Integer> byMob = countByMob(plan.covered());
        if (byMob.size() > 1 || (byMob.size() == 1 && !byMob.containsKey(mobName))) {
            // Planned for an ingredient (several mobs): name the ingredient, then which mobs.
            lines.add(Component.literal("Covers " + covered + " spawn spot" + (covered == 1 ? "" : "s") + " for " + mobName).withStyle(ChatFormatting.WHITE));
            lines.add(Component.literal(byMob.entrySet().stream().limit(3).map(e -> e.getValue() + " " + e.getKey())
                    .collect(java.util.stream.Collectors.joining(", "))).withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.literal("Covers " + covered + " " + mobName + " spawn spot" + (covered == 1 ? "" : "s")).withStyle(ChatFormatting.WHITE));
        }
        if (covered < plan.considered()) {
            lines.add(Component.literal(plan.considered() + (nearestMode ? " in this group" : " within 600m") + ", the rest are too far apart")
                    .withStyle(ChatFormatting.GRAY));
        }
        if (showMain) label(ctx, plan.x(), heightOr(heightAt(world, plan.x(), plan.z(), ref, 12), ref) + 4, plan.z(), lines, true);
        // Name each nearby spawn spot, so it's clear what the green/orange circles are.
        for (TotemPlanner.Spot spot : allSpots) {
            if (Math.hypot(spot.x() - px, spot.z() - pz) > SPOT_LABEL_DISTANCE) continue;
            boolean in = plan.covered().contains(spot);
            boolean vertical = !in && verticallyOut(spot);
            double level = heightOr(spotLevel(world, spot), ref);
            double top = SurfaceHeights.topSurfaceY(world, (int) Math.floor(spot.x()), (int) Math.floor(spot.z()));
            String size = spot.radius() > 0 ? " · " + Math.round(spot.radius()) + " blocks" : "";
            String underground = !Double.isNaN(top) && level < top - 6 ? " · underground" : "";
            String tooFar = vertical ? (level > plan.level() ? " · too high" : " · too low") : "";
            Component text = Component.literal((spot.mob() != null ? spot.mob() : mobName) + " spawn" + size + underground + tooFar)
                    .withStyle(in ? ChatFormatting.GREEN : vertical ? ChatFormatting.RED : ChatFormatting.GOLD);
            label(ctx, spot.x(), level + 2, spot.z(), List.of(text), false);
        }
    }

    /**
     * Where a spawn spot is, independent of the player: a standable floor within 6 blocks of the API's height if
     * there is one (the API is probably right, e.g. a cave floor), otherwise the surface (the API's height is often
     * wrong: the Muddy Zombie spot says y=16, its mobs spawn on the surface at ~55).
     */
    public static double spotLevel(ClientLevel world, TotemPlanner.Spot spot) {
        double level = countingLevel(world, spot);
        return Double.isNaN(level) ? SurfaceHeights.topSurfaceY(world, (int) Math.floor(spot.x()), (int) Math.floor(spot.z())) : level;
    }

    /**
     * The height used for the vertical range check: a floor near the API's height (within 6 blocks, else 16), or the
     * surface when the API has no height. NaN when unknown: then the spot isn't ruled out vertically. Falling back to
     * the surface here was wrong in caves (the surface is the mountain above, so cave spots were wrongly excluded).
     */
    static double countingLevel(ClientLevel world, TotemPlanner.Spot spot) {
        if (!Double.isNaN(spot.level())) return spot.level();
        int x = (int) Math.floor(spot.x()), z = (int) Math.floor(spot.z());
        if (Double.isNaN(spot.y())) return SurfaceHeights.topSurfaceY(world, x, z);
        double floor = SurfaceHeights.floorNear(world, x, z, (int) Math.round(spot.y()), 6);
        if (Double.isNaN(floor)) floor = SurfaceHeights.floorNear(world, x, z, (int) Math.round(spot.y()), 16);
        return floor;
    }

    /** Covered spots per mob, most first (spots without a mob name are counted under the plan's title). */
    private static java.util.Map<String, Integer> countByMob(List<TotemPlanner.Spot> spots) {
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (TotemPlanner.Spot s : spots) counts.merge(s.mob() != null ? s.mob() : mobName, 1, Integer::sum);
        java.util.Map<String, Integer> sorted = new java.util.LinkedHashMap<>();
        counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /** The level of the covered spawn spots (their median), so the ring is drawn where they are. */
    private static double referenceLevel(ClientLevel world, double fallback) {
        if (!Double.isNaN(plan.level())) return plan.level();
        List<Double> levels = new java.util.ArrayList<>();
        for (TotemPlanner.Spot spot : plan.covered()) {
            double level = spotLevel(world, spot);
            if (!Double.isNaN(level)) levels.add(level);
        }
        if (levels.isEmpty()) {
            return heightOr(SurfaceHeights.topSurfaceY(world, (int) Math.floor(plan.x()), (int) Math.floor(plan.z())), fallback);
        }
        java.util.Collections.sort(levels);
        return levels.get(levels.size() / 2);
    }

    /** The floor nearest the reference level, or the surface if there is none within reach. */
    private static double heightAt(ClientLevel world, double x, double z, double ref, int reach) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        double floor = SurfaceHeights.floorNear(world, bx, bz, (int) Math.round(ref), reach);
        return Double.isNaN(floor) ? SurfaceHeights.topSurfaceY(world, bx, bz) : floor;
    }

    /** Horizontally within the totem range, but too far above or below it (only when both heights are known). */
    private static boolean verticallyOut(TotemPlanner.Spot spot) {
        return Math.hypot(spot.x() - plan.x(), spot.z() - plan.z()) <= radius && !Double.isNaN(plan.level())
                && !Double.isNaN(spot.level()) && Math.abs(spot.level() - plan.level()) > TotemPlanner.VERTICAL_RANGE;
    }

    private static double heightOr(double value, double fallback) {
        return Double.isNaN(value) ? fallback : value;
    }

    /**
     * A circle that follows the terrain at the given level. Heights are smoothed so a single tree trunk, fence or
     * wall top doesn't make the line spike up, while real slopes and steps are still followed.
     */
    public static void circle(ClientLevel world, double cx, double cz, double r, int segments, int color, float width, double ref, int reach) {
        double[] heights = new double[segments];
        for (int i = 0; i < segments; i++) {
            double a = 2 * Math.PI * i / segments;
            heights[i] = heightAt(world, cx + Math.cos(a) * r, cz + Math.sin(a) * r, ref, reach);
        }
        double[] smooth = smoothRing(heights, ref);
        Vec3 previous = null;
        for (int i = 0; i <= segments; i++) {
            double a = 2 * Math.PI * i / segments;
            Vec3 point = new Vec3(cx + Math.cos(a) * r, smooth[i % segments] + 0.15, cz + Math.sin(a) * r);
            if (previous != null) Gizmos.line(previous, point, color, width);
            previous = point;
        }
    }

    /**
     * Median of each height and its two neighbours on each side (the ring wraps around). Unknown heights (unloaded
     * chunks) take the median of the known ones around them, or the fallback if none are known.
     */
    static double[] smoothRing(double[] heights, double fallback) {
        int n = heights.length;
        double[] out = new double[n];
        double[] window = new double[5];
        for (int i = 0; i < n; i++) {
            int count = 0;
            for (int k = -2; k <= 2; k++) {
                double h = heights[Math.floorMod(i + k, n)];
                if (!Double.isNaN(h)) window[count++] = h;
            }
            if (count == 0) {
                out[i] = fallback;
            } else {
                java.util.Arrays.sort(window, 0, count);
                out[i] = count % 2 == 1 ? window[count / 2] : (window[count / 2 - 1] + window[count / 2]) / 2;
            }
        }
        return out;
    }

    public static void label(WorldRenderContext ctx, double x, double y, double z, List<Component> lines, boolean grow) {
        Minecraft client = Minecraft.getInstance();
        Camera camera = ctx.gameRenderer().getMainCamera();
        if (ctx.commandQueue() == null) return;
        PoseStack matrices = ctx.matrices();
        Vec3 cam = camera.position();
        matrices.pushPose();
        matrices.translate(x - cam.x, y - cam.y, z - cam.z);
        matrices.mulPose(camera.rotation());
        double distance = Math.hypot(x - cam.x, z - cam.z);
        // Same size as the beacon label; the main label grows with distance so it stays readable.
        float scale = (float) ((grow ? 0.05 : 0.035) * Math.max(1, distance / 12));
        matrices.scale(scale, -scale, scale);
        Font textRenderer = client.font;
        int fullBright = 0xF000F0, background = 0x40000000;
        float lineY = -10f * (lines.size() - 1);
        for (Component line : lines) {
            ctx.commandQueue().submitText(matrices, -textRenderer.width(line) / 2f, lineY, line.getVisualOrderText(), false,
                    Font.DisplayMode.SEE_THROUGH, fullBright, 0xFFFFFFFF, background, 0);
            lineY += 10f;
        }
        matrices.popPose();
    }
}
