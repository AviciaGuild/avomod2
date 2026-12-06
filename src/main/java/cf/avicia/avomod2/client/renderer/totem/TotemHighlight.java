package cf.avicia.avomod2.client.renderer.totem;

import cf.avicia.avomod2.client.renderer.territoryhighlight.SurfaceHeights;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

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

    private static final int RING_COLOR = 0xFFB060FF;      // purple, like the item beacon
    private static final int COVERED_COLOR = 0xFF55FF55;   // spawn spots inside the range
    private static final int OTHER_COLOR = 0xFFFFAA00;     // spawn spots outside it
    private static final double DRAW_DISTANCE = 96;        // spawn spot circles are only drawn this close
    private static final double SPOT_LABEL_DISTANCE = 48;  // spawn spot labels only this close, to avoid clutter
    private static final double LABEL_DISTANCE = 64;       // the "Place Mob Totem here" label only this close

    private TotemHighlight() {}

    public static void set(TotemPlanner.Plan newPlan, List<TotemPlanner.Spot> spots, String mob, double totemRadius) {
        plan = newPlan;
        allSpots = spots;
        mobName = mob;
        radius = totemRadius;
    }

    /**
     * Plans a totem spot for the mob, shows it, points the item beacon at it and says so in chat (with links to switch
     * between the best spot nearby and the best spot for the nearest group of spawns).
     *
     * @param nearest true: best placement for the spawn group closest to the player; false: most spots covered nearby
     */
    public static void start(List<TotemPlanner.Spot> spots, String mob, boolean nearest) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || spots.isEmpty()) return;
        double px = client.player.getX(), pz = client.player.getZ();
        TotemPlanner.Plan newPlan = nearest ? TotemPlanner.planNearest(spots, px, pz, TotemPlanner.DEFAULT_RADIUS)
                : TotemPlanner.plan(spots, px, pz, TotemPlanner.DEFAULT_RADIUS);
        if (newPlan == null) return;
        int x = (int) Math.floor(newPlan.x()), z = (int) Math.floor(newPlan.z());
        cf.avicia.avomod2.utils.BeaconManager.setItemBeacon(new cf.avicia.avomod2.utils.Coordinates(x, 0, z), "Totem: " + mob, 0);
        set(newPlan, spots, mob, TotemPlanner.DEFAULT_RADIUS);
        nearestMode = nearest;

        net.minecraft.text.MutableText message = Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA)
                .append(Text.literal("Totem spot for " + mob + (nearest ? " (nearest group): " : ": ")).formatted(Formatting.GRAY))
                .append(Text.literal(x + ", " + z).formatted(Formatting.AQUA));
        String place = cf.avicia.avomod2.inventoryoverlay.util.LocationNames.describe(x, z);
        if (place != null) message.append(Text.literal("  " + place).formatted(Formatting.WHITE));
        message.append(Text.literal("  " + cf.avicia.avomod2.inventoryoverlay.util.LocationNames.formatDistance(Math.hypot(x - px, z - pz)) + " away").formatted(Formatting.YELLOW))
                .append(Text.literal("  covers " + newPlan.covered().size() + " spawn spot" + (newPlan.covered().size() == 1 ? "" : "s")
                        + (newPlan.covered().size() < newPlan.considered() ? " (" + newPlan.considered() + (nearest ? " in this group" : " within 600m")
                        + ", the rest are too far apart)" : "") + "  ").formatted(Formatting.GRAY))
                .append(command(nearest ? "[Best nearby]" : "[Nearest group]", nearest ? "/am totem best" : "/am totem nearest", Formatting.LIGHT_PURPLE))
                .append(Text.literal(" "))
                .append(command("[Clear]", "/am beacon clear", Formatting.RED));
        client.player.sendMessage(message, false);
        client.player.sendMessage(Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA)
                .append(Text.literal("Purple ring").formatted(Formatting.LIGHT_PURPLE))
                .append(Text.literal(" = totem range (25 blocks), ").formatted(Formatting.GRAY))
                .append(Text.literal("green").formatted(Formatting.GREEN))
                .append(Text.literal(" = spawn areas it covers, ").formatted(Formatting.GRAY))
                .append(Text.literal("orange").formatted(Formatting.GOLD))
                .append(Text.literal(" = spawn areas outside it").formatted(Formatting.GRAY)), false);
    }

    /** Re-plans the current mob in the other mode (from the chat links / /am totem). False if nothing is shown. */
    public static boolean replan(boolean nearest) {
        if (plan == null) return false;
        start(allSpots, mobName, nearest);
        return true;
    }

    private static Text command(String label, String command, Formatting color) {
        return Text.literal(label).styled(style -> style.withColor(color).withClickEvent(new net.minecraft.text.ClickEvent.RunCommand(command)));
    }

    public static void clear() {
        plan = null;
        allSpots = List.of();
    }

    public static boolean isActiveFor(String mob) {
        return plan != null && mob.equals(mobName);
    }

    /** Called every frame (AFTER_ENTITIES, gizmos like the territory outline). */
    public static void render(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (plan == null || world == null || client.player == null) return;
        SurfaceHeights.beginFrame(client.player.getBlockPos().getY());
        double px = client.player.getX(), pz = client.player.getZ();
        if (Math.hypot(plan.x() - px, plan.z() - pz) > radius + DRAW_DISTANCE * 2) return;

        // Totem range, at the level of the spawn spots it covers (a cave if they are in one).
        double ref = referenceLevel(world, client.player.getY());
        circle(world, plan.x(), plan.z(), radius, 128, RING_COLOR, 3, ref, 12);
        // Where to stand: a small cross and a post.
        double y = heightOr(heightAt(world, plan.x(), plan.z(), ref, 12), ref);
        GizmoDrawing.line(new Vec3d(plan.x() - 1.5, y + 0.1, plan.z()), new Vec3d(plan.x() + 1.5, y + 0.1, plan.z()), RING_COLOR, 4);
        GizmoDrawing.line(new Vec3d(plan.x(), y + 0.1, plan.z() - 1.5), new Vec3d(plan.x(), y + 0.1, plan.z() + 1.5), RING_COLOR, 4);
        GizmoDrawing.line(new Vec3d(plan.x(), y, plan.z()), new Vec3d(plan.x(), y + 3, plan.z()), RING_COLOR, 4);

        // Spawn spots of the mob: green inside the range, orange outside.
        for (TotemPlanner.Spot spot : allSpots) {
            if (Math.hypot(spot.x() - px, spot.z() - pz) > DRAW_DISTANCE) continue;
            boolean covered = plan.covered().contains(spot);
            int color = covered ? COVERED_COLOR : OTHER_COLOR;
            double level = heightOr(spotLevel(world, spot), ref);
            double r = Math.max(1.5, spot.radius());
            circle(world, spot.x(), spot.z(), r, r > 8 ? 48 : 20, color, 2, level, 6);
            // A short post at the centre, where its label floats.
            GizmoDrawing.line(new Vec3d(spot.x(), level, spot.z()), new Vec3d(spot.x(), level + 1.5, spot.z()), color, 3);
        }
    }

    /**
     * The "Place Mob Totem here" label. Called BEFORE_ENTITIES: text goes through the render command queue, which is
     * drawn with the entities (submitting it afterwards is too late).
     */
    public static void renderLabel(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (plan == null || world == null || client.player == null) return;
        double px = client.player.getX(), pz = client.player.getZ();
        double ref = referenceLevel(world, client.player.getY());
        // Further away the item beacon (with its own name and distance) shows the way; the label would only overlap it.
        boolean showMain = Math.hypot(plan.x() - px, plan.z() - pz) <= LABEL_DISTANCE;
        int covered = plan.covered().size();
        List<Text> lines = new java.util.ArrayList<>();
        lines.add(Text.literal("Place Mob Totem here").formatted(Formatting.LIGHT_PURPLE));
        lines.add(Text.literal("Covers " + covered + " " + mobName + " spawn spot" + (covered == 1 ? "" : "s")).formatted(Formatting.WHITE));
        if (covered < plan.considered()) {
            lines.add(Text.literal(plan.considered() + (nearestMode ? " in this group" : " within 600m") + ", the rest are too far apart")
                    .formatted(Formatting.GRAY));
        }
        if (showMain) label(ctx, plan.x(), heightOr(heightAt(world, plan.x(), plan.z(), ref, 12), ref) + 4, plan.z(), lines, true);
        // Name each nearby spawn spot, so it's clear what the green/orange circles are.
        for (TotemPlanner.Spot spot : allSpots) {
            if (Math.hypot(spot.x() - px, spot.z() - pz) > SPOT_LABEL_DISTANCE) continue;
            boolean in = plan.covered().contains(spot);
            double level = heightOr(spotLevel(world, spot), ref);
            double top = SurfaceHeights.topSurfaceY(world, (int) Math.floor(spot.x()), (int) Math.floor(spot.z()));
            String size = spot.radius() > 0 ? " · " + Math.round(spot.radius()) + " blocks" : "";
            String underground = !Double.isNaN(top) && level < top - 6 ? " · underground" : "";
            Text text = Text.literal(mobName + " spawn" + size + underground).formatted(in ? Formatting.GREEN : Formatting.GOLD);
            label(ctx, spot.x(), level + 2, spot.z(), List.of(text), false);
        }
    }

    /**
     * Where a spawn spot is, independent of the player: a standable floor within 6 blocks of the API's height if
     * there is one (the API is probably right, e.g. a cave floor), otherwise the surface (the API's height is often
     * wrong: the Muddy Zombie spot says y=16, its mobs spawn on the surface at ~55).
     */
    private static double spotLevel(ClientWorld world, TotemPlanner.Spot spot) {
        int x = (int) Math.floor(spot.x()), z = (int) Math.floor(spot.z());
        if (!Double.isNaN(spot.y())) {
            double floor = SurfaceHeights.floorNear(world, x, z, (int) Math.round(spot.y()), 6);
            if (!Double.isNaN(floor)) return floor;
        }
        return SurfaceHeights.topSurfaceY(world, x, z);
    }

    /** The level of the covered spawn spots (their median), so the ring is drawn where they are. */
    private static double referenceLevel(ClientWorld world, double fallback) {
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
    private static double heightAt(ClientWorld world, double x, double z, double ref, int reach) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        double floor = SurfaceHeights.floorNear(world, bx, bz, (int) Math.round(ref), reach);
        return Double.isNaN(floor) ? SurfaceHeights.topSurfaceY(world, bx, bz) : floor;
    }

    private static double heightOr(double value, double fallback) {
        return Double.isNaN(value) ? fallback : value;
    }

    /**
     * A circle that follows the terrain at the given level. Heights are smoothed so a single tree trunk, fence or
     * wall top doesn't make the line spike up, while real slopes and steps are still followed.
     */
    private static void circle(ClientWorld world, double cx, double cz, double r, int segments, int color, float width, double ref, int reach) {
        double[] heights = new double[segments];
        for (int i = 0; i < segments; i++) {
            double a = 2 * Math.PI * i / segments;
            heights[i] = heightAt(world, cx + Math.cos(a) * r, cz + Math.sin(a) * r, ref, reach);
        }
        double[] smooth = smoothRing(heights, ref);
        Vec3d previous = null;
        for (int i = 0; i <= segments; i++) {
            double a = 2 * Math.PI * i / segments;
            Vec3d point = new Vec3d(cx + Math.cos(a) * r, smooth[i % segments] + 0.15, cz + Math.sin(a) * r);
            if (previous != null) GizmoDrawing.line(previous, point, color, width);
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

    private static void label(WorldRenderContext ctx, double x, double y, double z, List<Text> lines, boolean grow) {
        MinecraftClient client = MinecraftClient.getInstance();
        Camera camera = ctx.gameRenderer().getCamera();
        if (ctx.commandQueue() == null) return;
        MatrixStack matrices = ctx.matrices();
        Vec3d cam = camera.getCameraPos();
        matrices.push();
        matrices.translate(x - cam.x, y - cam.y, z - cam.z);
        matrices.multiply(camera.getRotation());
        double distance = Math.hypot(x - cam.x, z - cam.z);
        // Same size as the beacon label; the main label grows with distance so it stays readable.
        float scale = (float) ((grow ? 0.05 : 0.035) * Math.max(1, distance / 12));
        matrices.scale(scale, -scale, scale);
        TextRenderer textRenderer = client.textRenderer;
        int fullBright = 0xF000F0, background = 0x40000000;
        float lineY = -10f * (lines.size() - 1);
        for (Text line : lines) {
            ctx.commandQueue().submitText(matrices, -textRenderer.getWidth(line) / 2f, lineY, line.asOrderedText(), false,
                    TextRenderer.TextLayerType.SEE_THROUGH, fullBright, 0xFFFFFFFF, background, 0);
            lineY += 10f;
        }
        matrices.pop();
    }
}
