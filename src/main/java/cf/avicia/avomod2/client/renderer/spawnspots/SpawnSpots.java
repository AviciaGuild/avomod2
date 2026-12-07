package cf.avicia.avomod2.client.renderer.spawnspots;

import cf.avicia.avomod2.client.renderer.territoryhighlight.SurfaceHeights;
import cf.avicia.avomod2.client.renderer.totem.TotemHighlight;
import cf.avicia.avomod2.client.renderer.totem.TotemPlanner;
import cf.avicia.avomod2.inventoryoverlay.util.LocationNames;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.render.block.entity.BeaconBlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Shows all spawn spots of a mob (or of all mobs that drop an item), for checking them one after another, e.g. for a
 * rare mob: from afar a thin beam per spot (the nearest few), up close the spawn area on the ground. Walking into a
 * spot marks it checked; colours say how long ago, and the nearest unchecked spot is marked "Next".
 * Set from the item info panel's "Spots" link; cleared there, with /am spots clear or the [Clear] in chat.
 */
public final class SpawnSpots {
    // Closer than this a spot is shown on the ground (disk, ring, label) instead of with a beam. One distance for
    // both, so there is no range where a spot has neither (it used to vanish between 48 and 96 blocks).
    private static final double NEAR_DISTANCE = 48;
    private static final double RING_DISTANCE = 96;   // the ring is cheap, so it shows a bit further out
    private static final int MAX_BEAMS = 8;           // beams for the nearest spots only ("Next" always has one)
    private static final int MAX_BEAM_LABELS = 3;     // labels on beams besides "Next"
    private static final int KEEP_LABEL_WITHIN = 6;   // a labelled beam keeps its label while among the nearest 6
    private static final int UNDERGROUND = 6;         // a spot this far below the surface gets its label at the surface
    private static final int MAX_DISK_RADIUS = 40;    // bigger spawn areas get a disk this big (the ring stays exact)

    private static java.util.Set<Integer> labelled = new java.util.HashSet<>();
    private static final java.util.Map<Integer, Disk> disks = new java.util.HashMap<>();

    /** A spawn area painted on the floor: strips of blocks along X with the same height, merged into one quad each. */
    private record Disk(List<double[]> strips, boolean complete, long builtAt) {}

    private static List<TotemPlanner.Spot> spots = List.of();
    private static long[] checkedAt = new long[0];
    private static String title = null;
    private static int next = -1;
    private static int tickCounter = 0;
    /** Rare-mob mode (opt-in from chat): mark visited spots, colour them by time since, point at the next one. */
    private static boolean tracking = false;

    private SpawnSpots() {}

    public static boolean isActiveFor(String name) {
        return title != null && title.equals(name);
    }

    public static boolean isActive() {
        return title != null;
    }

    public static String title() {
        return title;
    }

    /**
     * Shows the spots. Plain by default (most mobs: you just want to see where they spawn); checking spots off is
     * opt-in via the [Track checked spots] link, for rare mobs.
     */
    public static void start(List<TotemPlanner.Spot> newSpots, String name) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || newSpots.isEmpty()) return;
        spots = List.copyOf(newSpots);
        checkedAt = new long[spots.size()];
        title = name;
        tracking = false;
        next = -1;
        labelled = new java.util.HashSet<>();
        disks.clear();

        MutableText message = prefix().append(Text.literal("Showing " + spots.size() + " spawn spot" + (spots.size() == 1 ? "" : "s")
                + " for " + name + ".  ").formatted(Formatting.GRAY));
        if (spots.size() > 1) {
            message.append(Text.literal("[Track checked spots]").styled(style -> style.withColor(Formatting.AQUA)
                    .withClickEvent(new ClickEvent.RunCommand("/am spots track"))
                    .withHoverEvent(new net.minecraft.text.HoverEvent.ShowText(Text.literal(
                            "For rare mobs: marks the spots you have walked to and points you to the next one")))));
            message.append(Text.literal(" "));
        }
        client.player.sendMessage(message.append(clearLink()), false);
    }

    /** Turns rare-mob mode on or off for the shown spots. False if no spots are shown. */
    public static boolean setTracking(boolean on) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (title == null || client.player == null) return false;
        tracking = on;
        checkedAt = new long[spots.size()];
        next = -1;
        if (!on) return true;
        long now = System.currentTimeMillis();
        SpotRoute.markVisited(spots, checkedAt, client.player.getX(), client.player.getZ(), now);
        next = SpotRoute.next(spots, checkedAt, client.player.getX(), client.player.getZ(), now);
        client.player.sendMessage(prefix().append(Text.literal("Tracking checked spots for " + title + ": walk into a spot to check it. ").formatted(Formatting.GRAY))
                .append(Text.literal("White").formatted(Formatting.WHITE)).append(Text.literal(" = next, ").formatted(Formatting.GRAY))
                .append(Text.literal("aqua").formatted(Formatting.AQUA)).append(Text.literal(" = not checked (or 10+ min ago), ").formatted(Formatting.GRAY))
                .append(Text.literal("grey").formatted(Formatting.GRAY)).append(Text.literal(" = under 2 min, ").formatted(Formatting.GRAY))
                .append(Text.literal("yellow").formatted(Formatting.YELLOW)).append(Text.literal(" = 2-5 min, ").formatted(Formatting.GRAY))
                .append(Text.literal("orange").formatted(Formatting.GOLD)).append(Text.literal(" = 5-10 min ago.").formatted(Formatting.GRAY)), false);
        return true;
    }

    public static boolean isTracking() {
        return tracking;
    }

    public static void clear() {
        spots = List.of();
        checkedAt = new long[0];
        title = null;
        next = -1;
        tracking = false;
        labelled = new java.util.HashSet<>();
        disks.clear();
    }

    /** Marks visited spots and updates "Next". Called every client tick, works twice a second. */
    public static void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (title == null || !tracking || client.player == null || ++tickCounter % 10 != 0) return;
        long now = System.currentTimeMillis();
        double px = client.player.getX(), pz = client.player.getZ();
        int previousNext = next;
        boolean checked = SpotRoute.markVisited(spots, checkedAt, px, pz, now);
        next = SpotRoute.next(spots, checkedAt, px, pz, now);
        if (checked && spots.size() > 1) {
            int recent = 0;
            for (long t : checkedAt) if (SpotRoute.stateOf(t, now) != SpotRoute.State.UNCHECKED) recent++;
            MutableText message = prefix().append(Text.literal("Spot checked (" + recent + " of " + spots.size() + " in the last 10 min)").formatted(Formatting.GRAY));
            if (next >= 0 && next != previousNext) {
                TotemPlanner.Spot n = spots.get(next);
                message.append(Text.literal(", next: ").formatted(Formatting.GRAY))
                        .append(Text.literal(LocationNames.formatDistance(Math.hypot(n.x() - px, n.z() - pz)) + " away").formatted(Formatting.YELLOW));
            }
            client.player.sendMessage(message, false);
        }
    }

    /** Spawn areas on the ground, for spots near the player: a faint disk on the floor and a ring. AFTER_ENTITIES (gizmos). */
    public static void render(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (title == null || world == null || client.player == null) return;
        SurfaceHeights.beginFrame(client.player.getBlockPos().getY());
        double px = client.player.getX(), pz = client.player.getZ();
        long now = System.currentTimeMillis();
        for (int i = 0; i < spots.size(); i++) {
            TotemPlanner.Spot spot = spots.get(i);
            double distance = Math.hypot(spot.x() - px, spot.z() - pz);
            if (distance > RING_DISTANCE) continue;
            int color = state(i, now).color;
            double level = level(world, spot, client.player.getY());
            double r = Math.max(1.5, spot.radius());
            TotemHighlight.circle(world, spot.x(), spot.z(), r, r > 8 ? 48 : 20, color, i == next ? 3 : 2, level, 6);
            GizmoDrawing.line(new Vec3d(spot.x(), level, spot.z()), new Vec3d(spot.x(), level + (i == next ? 4 : 1.5), spot.z()), color, 3);
            if (distance <= NEAR_DISTANCE + r) drawDisk(world, i, spot, level, (i == next ? 0x60000000 : 0x3C000000) | (color & 0xFFFFFF), now);
        }
    }

    /**
     * Paints the spawn area on the floor (the ring alone can be hidden by hills and walls). Built once per spot and
     * rebuilt every few seconds while parts of it have no floor yet.
     */
    private static void drawDisk(ClientWorld world, int index, TotemPlanner.Spot spot, double level, int color, long now) {
        Disk disk = disks.get(index);
        if (disk == null || (!disk.complete() && now - disk.builtAt() > 3000)) {
            disk = buildDisk(world, spot, level, now);
            disks.put(index, disk);
        }
        for (double[] strip : disk.strips()) {
            double y = strip[3] + 0.05;
            Vec3d a = new Vec3d(strip[0], y, strip[2]), b = new Vec3d(strip[1], y, strip[2]);
            Vec3d c = new Vec3d(strip[1], y, strip[2] + strip[4]), d = new Vec3d(strip[0], y, strip[2] + strip[4]);
            GizmoDrawing.quad(a, b, c, d, DrawStyle.filled(color));
            GizmoDrawing.quad(d, c, b, a, DrawStyle.filled(color));
        }
    }

    /** Strips {x0, x1, z, y, depth}: per row of the disk, neighbouring columns at the same floor height merged. */
    private static Disk buildDisk(ClientWorld world, TotemPlanner.Spot spot, double level, long now) {
        double r = Math.min(Math.max(1.5, spot.radius()), MAX_DISK_RADIUS);
        int step = r > 20 ? 2 : 1; // big areas in 2x2 cells: a quarter of the shapes
        List<double[]> strips = new ArrayList<>();
        boolean complete = true;
        int x0 = (int) Math.floor(spot.x() - r), x1 = (int) Math.ceil(spot.x() + r);
        for (int z = (int) Math.floor(spot.z() - r); z <= spot.z() + r; z += step) {
            double runStart = Double.NaN, runY = Double.NaN;
            for (int x = x0; x <= x1 + step; x += step) {
                double y = Double.NaN;
                if (x <= x1 && Math.hypot(x + step / 2.0 - spot.x(), z + step / 2.0 - spot.z()) <= r) {
                    y = SurfaceHeights.floorNear(world, x, z, (int) Math.round(level), 6);
                    // No floor found: maybe a wall or a drop, maybe blocks that haven't arrived yet (a chunk counts as
                    // loaded before its blocks are there), so try again in a few seconds.
                    if (Double.isNaN(y)) complete = false;
                }
                if (!Double.isNaN(runStart) && (Double.isNaN(y) || y != runY)) {
                    strips.add(new double[]{runStart, x, z, runY, step});
                    runStart = Double.NaN;
                }
                if (!Double.isNaN(y) && Double.isNaN(runStart)) {
                    runStart = x;
                    runY = y;
                }
            }
        }
        return new Disk(strips, complete, now);
    }

    /**
     * Beams for far spots, and labels. BEFORE_ENTITIES: beams and text go through the render command queue, which is
     * drawn with the entities.
     */
    public static void renderBeamsAndLabels(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        Camera camera = ctx.gameRenderer().getCamera();
        if (title == null || world == null || client.player == null || camera == null || ctx.commandQueue() == null) return;
        double px = client.player.getX(), pz = client.player.getZ();
        long now = System.currentTimeMillis();

        List<Integer> far = new ArrayList<>();
        for (int i = 0; i < spots.size(); i++) {
            TotemPlanner.Spot spot = spots.get(i);
            double distance = Math.hypot(spot.x() - px, spot.z() - pz);
            if (distance > NEAR_DISTANCE) {
                far.add(i);
                continue;
            }
            // Near: a label over the spot. In a cave below you it floats at the surface and says how far down, so it
            // doesn't seem to drop into the ground.
            double level = level(world, spot, client.player.getY());
            double top = SurfaceHeights.topSurfaceY(world, (int) Math.floor(spot.x()), (int) Math.floor(spot.z()));
            boolean underground = !Double.isNaN(top) && level < top - UNDERGROUND;
            double labelY = (underground ? top : level) + (i == next ? 5 : 2.5);
            Text text = spotText(i, now, -1);
            if (underground) {
                text = text.copy().append(Text.literal("  ↓ " + Math.round(top - level) + " blocks down").formatted(Formatting.YELLOW));
            }
            TotemHighlight.label(ctx, spot.x(), labelY, spot.z(), List.of(text), false);
            // "Next" keeps its beam until you get there, also when it's behind a hill.
            if (i == next) beam(ctx, camera, i, state(i, now).color, true, -1);
        }
        far.sort(Comparator.comparingDouble(i -> Math.hypot(spots.get(i).x() - px, spots.get(i).z() - pz)));
        List<Integer> others = far.stream().filter(i -> i != next).toList();
        labelled = SpotRoute.stickyLabels(others, labelled, MAX_BEAM_LABELS, KEEP_LABEL_WITHIN);
        // Label heights: "Next" lowest, the others above it nearest first, so labels in the same direction don't overlap.
        List<Integer> labelOrder = new ArrayList<>(others.stream().filter(labelled::contains).toList());
        if (far.contains(next)) labelOrder.addFirst(next);
        for (int k = 0; k < far.size(); k++) {
            int i = far.get(k);
            if (k >= MAX_BEAMS && i != next && !labelled.contains(i)) continue;
            beam(ctx, camera, i, state(i, now).color, i == next, labelOrder.indexOf(i));
        }
    }

    /** Where the spot's ring, disk and label go: its floor, else the surface, else the player's height. */
    private static double level(ClientWorld world, TotemPlanner.Spot spot, double fallback) {
        return heightOr(TotemHighlight.spotLevel(world, spot), fallback);
    }

    /** A thin beam at the spot (pulled in to the render distance, like the item beacon), with a label if ranked. */
    /** @param labelRank -1: no label; otherwise how many label heights above the lowest one */
    private static void beam(WorldRenderContext ctx, Camera camera, int index, int color, boolean isNext, int labelRank) {
        TotemPlanner.Spot spot = spots.get(index);
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d cam = camera.getCameraPos();
        double dx = spot.x() - cam.x, dz = spot.z() - cam.z;
        double distance = Math.hypot(dx, dz);
        int maxDistance = client.options.getClampedViewDistance() * 15;
        if (distance > maxDistance) {
            dx *= maxDistance / distance;
            dz *= maxDistance / distance;
        }
        MatrixStack matrices = ctx.matrices();
        matrices.push();
        matrices.translate(dx, -300, dz);
        float animationTime = camera.getFocusedEntity().age + camera.getLastTickProgress();
        BeaconBlockEntityRenderer.renderBeam(matrices, ctx.commandQueue(), BeaconBlockEntityRenderer.BEAM_TEXTURE, 1.0F, animationTime,
                0, BeaconBlockEntityRenderer.MAX_BEAM_HEIGHT, color, isNext ? 0.25F : 0.12F, isNext ? 0.3F : 0.15F);
        matrices.pop();
        if (labelRank < 0) return;
        // Labels keep the same size on screen at any distance, so the step between them grows with distance too.
        double shown = Math.hypot(dx, dz);
        TotemHighlight.label(ctx, cam.x + dx, cam.y + shown * (0.03 + 0.06 * labelRank), cam.z + dz,
                List.of(spotText(index, System.currentTimeMillis(), distance)), true);
    }

    /**
     * "Next: Scared Eye · 230m ↗" on screen while tracking, so the next spot is easy to find even behind a mountain.
     * A movable HUD element (key "spawnSpotsNext", "Edit AvoMod Locations").
     */
    public static void renderHud(net.minecraft.client.gui.DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (title == null || !tracking || next < 0 || client.player == null) return;
        TotemPlanner.Spot spot = spots.get(next);
        double dx = spot.x() - client.player.getX(), dz = spot.z() - client.player.getZ();
        String arrow = SpotRoute.arrow(client.player.getYaw(), dx, dz);
        String line = "§fNext: §b" + (spot.mob() != null ? spot.mob() : title) + " §7· §e"
                + LocationNames.formatDistance(Math.hypot(dx, dz)) + " §f" + arrow;
        getElementsToDraw(line).draw(context);
    }

    public static cf.avicia.avomod2.client.locationselements.ElementGroup getElementsToDraw(String line) {
        MinecraftClient client = MinecraftClient.getInstance();
        float scale = 1F;
        int width = client.textRenderer.getWidth(line) + 4;
        float x = cf.avicia.avomod2.client.configs.locations.LocationsHandler.getStartX("spawnSpotsNext", width, scale);
        float y = cf.avicia.avomod2.client.configs.locations.LocationsHandler.getStartY("spawnSpotsNext", scale);
        return new cf.avicia.avomod2.client.locationselements.ElementGroup("spawnSpotsNext", scale, List.of(
                new cf.avicia.avomod2.client.locationselements.RectangleElement(x, y, width, 12, new java.awt.Color(0, 0, 0, 120)),
                new cf.avicia.avomod2.client.locationselements.TextElement(line, x + 2, y + 2, java.awt.Color.WHITE)));
    }

    /**
     * "Muddy Zombie · 230m" (far) or "Muddy Zombie spawn · 10 blocks" (near), in the spot's colour; when tracking, with
     * "Next · " in front and "· checked 3m ago" after. Distance -1 = near.
     */
    private static Text spotText(int i, long now, double distance) {
        TotemPlanner.Spot spot = spots.get(i);
        StringBuilder text = new StringBuilder();
        if (i == next) text.append("Next · ");
        text.append(spot.mob() != null ? spot.mob() : title);
        if (distance >= 0) {
            text.append(" · ").append(LocationNames.formatDistance(distance));
        } else {
            text.append(" spawn");
            if (spot.radius() > 0) text.append(" · ").append(Math.round(spot.radius())).append(" blocks");
        }
        if (tracking) text.append(" · ").append(SpotRoute.ago(checkedAt[i], now));
        return Text.literal(text.toString()).withColor(state(i, now).color & 0xFFFFFF);
    }

    private static SpotRoute.State state(int i, long now) {
        return i == next ? SpotRoute.State.NEXT : SpotRoute.stateOf(checkedAt[i], now);
    }

    private static double heightOr(double value, double fallback) {
        return Double.isNaN(value) ? fallback : value;
    }

    private static MutableText prefix() {
        return Text.literal("[AvoMod] ").formatted(Formatting.DARK_AQUA);
    }

    private static Text clearLink() {
        return Text.literal("[Clear]").styled(style -> style.withColor(Formatting.RED).withClickEvent(new ClickEvent.RunCommand("/am spots clear")));
    }
}
