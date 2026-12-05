package cf.avicia.avomod2.client.renderer.territoryhighlight;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "Highlight floor": paints the ground near the player by block. Blocks inside the territory are green (tops and
 * the sides of steps), the first few blocks outside are red, so the boundary is visible on the ground even when the
 * cage is out of sight.
 *
 * <p>Performance: shapes are built once and replayed every frame (only those in the camera's view). A rebuild
 * starts when the player moves 2+ blocks or the surface heights refresh, and is spread over several frames
 * (about 1 ms each) while the previous shapes stay on screen.
 */
public final class TerritoryFloorPainter {
    private static final double RADIUS = 48;
    private static final double ALPHA = 0.35;
    private static final int OUTSIDE_MARGIN = 3;
    private static final double GRID_RADIUS = 16;
    private static final long BUILD_BUDGET_NANOS = 1_000_000;

    private record Prim(boolean isLine, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color, double cx, double cy, double cz, double radius) {
        static Prim of(boolean isLine, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color) {
            Vec3d min = new Vec3d(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z));
            Vec3d max = new Vec3d(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
            if (c != null) {
                min = new Vec3d(Math.min(min.x, Math.min(c.x, d.x)), Math.min(min.y, Math.min(c.y, d.y)), Math.min(min.z, Math.min(c.z, d.z)));
                max = new Vec3d(Math.max(max.x, Math.max(c.x, d.x)), Math.max(max.y, Math.max(c.y, d.y)), Math.max(max.z, Math.max(c.z, d.z)));
            }
            Vec3d center = min.add(max).multiply(0.5);
            return new Prim(isLine, a, b, c, d, color, center.x, center.y, center.z, max.subtract(min).length() / 2);
        }
    }

    private record TopKey(int z0, int z1, double y, int color) {
    }

    private static List<Prim> shapes = List.of();
    private static String shapesKey = "";
    private static Builder builder = null;

    private TerritoryFloorPainter() {
    }

    public static void render(int startX, int startZ, int endX, int endZ) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        Vec3d player = client.player.getEntityPos();
        int playerY = client.player.getBlockPos().getY();
        SurfaceHeights.beginFrame(playerY);

        String key = startX + "," + startZ + "," + endX + "," + endZ + "|" + (int) Math.floor(player.x / 2) + ","
                + (int) Math.floor(player.z / 2) + "|" + SurfaceHeights.generation;
        if (builder == null && !key.equals(shapesKey)) {
            builder = new Builder(client.world, player, playerY, startX, startZ, endX, endZ);
            shapesKey = key;
        }
        if (builder != null && builder.step(System.nanoTime() + BUILD_BUDGET_NANOS)) {
            shapes = builder.out;
            builder = null;
        }
        draw(client);
    }

    /** Draws the built shapes that are inside the camera's view cone. */
    private static void draw(MinecraftClient client) {
        Camera camera = client.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        Vec3d look = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
        double aspect = (double) client.getWindow().getFramebufferWidth() / Math.max(1, client.getWindow().getFramebufferHeight());
        double tanHalfV = Math.tan(Math.toRadians(client.options.getFov().getValue()) / 2);
        // Cone around the screen diagonal, plus a margin for FOV effects (sprinting etc.).
        double halfAngle = Math.atan(tanHalfV * Math.sqrt(1 + aspect * aspect)) + Math.toRadians(10);
        for (Prim p : shapes) {
            double dx = p.cx - cam.x, dy = p.cy - cam.y, dz = p.cz - cam.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > p.radius + 1) {
                double angle = Math.acos(Math.max(-1, Math.min(1, (dx * look.x + dy * look.y + dz * look.z) / dist)));
                if (angle > halfAngle + Math.asin(Math.min(1, p.radius / dist))) continue;
            }
            if (p.isLine) {
                GizmoDrawing.line(p.a, p.b, p.color, 1);
            } else {
                // Both windings so step sides are visible from either side.
                GizmoDrawing.quad(p.a, p.b, p.c, p.d, DrawStyle.filled(p.color));
                GizmoDrawing.quad(p.d, p.c, p.b, p.a, DrawStyle.filled(p.color));
            }
        }
    }

    private static int argb(double alpha, int rgb) {
        int a = (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    /** Resumable build: processes columns along X until the time budget for this frame is used up. */
    private static final class Builder {
        final List<Prim> out = new ArrayList<>();
        final ClientWorld world;
        final Vec3d origin;
        final int playerY, startX, startZ, endX, endZ, x0, x1, z0, z1, width;
        int x;
        double[] prevRow = null;
        int[] prevColors = null;
        // Top faces are merged in 2D: a strip (same z range, height, colour) continues from column to column.
        Map<TopKey, Integer> open = new HashMap<>();

        Builder(ClientWorld world, Vec3d origin, int playerY, int startX, int startZ, int endX, int endZ) {
            this.world = world;
            this.origin = origin;
            this.playerY = playerY;
            this.startX = startX;
            this.startZ = startZ;
            this.endX = endX;
            this.endZ = endZ;
            int px = (int) Math.floor(origin.x), pz = (int) Math.floor(origin.z);
            x0 = Math.max(startX - OUTSIDE_MARGIN, px - (int) RADIUS);
            x1 = Math.min(endX - 1 + OUTSIDE_MARGIN, px + (int) RADIUS);
            z0 = Math.max(startZ - OUTSIDE_MARGIN, pz - (int) RADIUS);
            z1 = Math.min(endZ - 1 + OUTSIDE_MARGIN, pz + (int) RADIUS);
            width = z1 - z0 + 1;
            x = x0;
        }

        /** @return true when finished. Always does at least one column so it can't stall. */
        boolean step(long deadline) {
            if (x0 > x1 || z0 > z1) return true;
            do {
                column(x++);
            } while (x <= x1 && System.nanoTime() < deadline);
            if (x <= x1) return false;
            for (Map.Entry<TopKey, Integer> e : open.entrySet()) top(e.getValue(), x1 + 1, e.getKey());
            return true;
        }

        double dist(int x, int z) {
            double dx = x + 0.5 - origin.x, dz = z + 0.5 - origin.z;
            return Math.sqrt(dx * dx + dz * dz);
        }

        boolean inside(int x, int z) {
            return x >= startX && x < endX && z >= startZ && z < endZ;
        }

        /** Colour of a block: green inside, red fading out over the first blocks outside, faded near the radius. */
        int color(int x, int z) {
            double d = dist(x, z);
            if (d > RADIUS) return 0;
            double fade = Math.min(1, (RADIUS - d) / (RADIUS * 0.25)); // solid until 75% of the radius
            if (inside(x, z)) return argb(Math.round(ALPHA * fade * 16) / 16.0, 0x00FF00);
            int outside = Math.max(Math.max(startX - x, x - (endX - 1)), Math.max(startZ - z, z - (endZ - 1)));
            double a = ALPHA * (1 - (outside - 1) / (double) OUTSIDE_MARGIN);
            // Opacity is quantised so neighbouring tiles can merge into one quad.
            return argb(Math.round(a * fade * 16) / 16.0, 0xFF0000);
        }

        void top(int fromX, int toX, TopKey k) {
            double y = k.y + 0.02;
            out.add(Prim.of(false, new Vec3d(fromX, y, k.z0), new Vec3d(fromX, y, k.z1), new Vec3d(toX, y, k.z1), new Vec3d(toX, y, k.z0), k.color));
        }

        void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color) {
            if ((color >>> 24) != 0) out.add(Prim.of(false, a, b, c, d, color));
        }

        void column(int x) {
            double[] row = new double[width];
            int[] colors = new int[width];
            for (int i = 0; i < width; i++) {
                int z = z0 + i;
                colors[i] = color(x, z);
                row[i] = colors[i] == 0 ? Double.NaN : SurfaceHeights.surfaceY(world, x, z, playerY);
            }

            // Tops: strips along Z, extended along X while the next column has the identical strip.
            Map<TopKey, Integer> next = new HashMap<>();
            int runStart = 0;
            for (int i = 1; i <= width; i++) {
                boolean same = i < width && !Double.isNaN(row[i]) && row[i] == row[runStart] && colors[i] == colors[runStart];
                if (same) continue;
                if (!Double.isNaN(row[runStart]) && (colors[runStart] >>> 24) != 0) {
                    TopKey k = new TopKey(z0 + runStart, z0 + i, row[runStart], colors[runStart]);
                    Integer fromX = open.remove(k);
                    next.put(k, fromX != null ? fromX : x);
                }
                runStart = i;
            }
            for (Map.Entry<TopKey, Integer> e : open.entrySet()) top(e.getValue(), x, e.getKey());
            open = next;

            // Step sides, painted by the higher of two neighbouring columns in its own colour.
            for (int i = 0; i < width; i++) {
                int z = z0 + i;
                double h = row[i];
                if (i > 0 && !Double.isNaN(h) && !Double.isNaN(row[i - 1])) {
                    double hn = row[i - 1];
                    if (h > hn + 0.01) {
                        quad(new Vec3d(x, hn, z), new Vec3d(x + 1, hn, z), new Vec3d(x + 1, h, z), new Vec3d(x, h, z), colors[i]);
                    } else if (hn > h + 0.01) {
                        quad(new Vec3d(x, h, z), new Vec3d(x + 1, h, z), new Vec3d(x + 1, hn, z), new Vec3d(x, hn, z), colors[i - 1]);
                    }
                }
                if (prevRow != null && !Double.isNaN(h) && !Double.isNaN(prevRow[i])) {
                    double hn = prevRow[i];
                    if (h > hn + 0.01) {
                        quad(new Vec3d(x, hn, z), new Vec3d(x, hn, z + 1), new Vec3d(x, h, z + 1), new Vec3d(x, h, z), colors[i]);
                    } else if (hn > h + 0.01) {
                        quad(new Vec3d(x, h, z), new Vec3d(x, h, z + 1), new Vec3d(x, hn, z + 1), new Vec3d(x, hn, z), prevColors[i]);
                    }
                }
            }

            // Thin block outlines on the inside tiles near the player, so single blocks are easy to tell apart.
            for (int i = 0; i < width; i++) {
                int z = z0 + i;
                double d = dist(x, z);
                if (Double.isNaN(row[i]) || !inside(x, z) || d > GRID_RADIUS) continue;
                double t = d / GRID_RADIUS;
                int color = argb(0.5 * (1 - t * t * (3 - 2 * t)), 0x00FF00);
                double y = row[i] + 0.03;
                out.add(Prim.of(true, new Vec3d(x, y, z), new Vec3d(x + 1, y, z), null, null, color));
                out.add(Prim.of(true, new Vec3d(x, y, z), new Vec3d(x, y, z + 1), null, null, color));
            }
            prevRow = row;
            prevColors = colors;
        }
    }
}
