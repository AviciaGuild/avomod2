package cf.avicia.avomod2.client.renderer.territoryhighlight;

import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;

import java.util.HashMap;
import java.util.Map;

/**
 * Finds the walkable surface height of block columns near the player, cheaply.
 * Uses the chunk heightmap first (O(1), data the client already has) and only scans a few blocks
 * when the heightmap is a roof/overhang far above the player. Results are cached and the cache is
 * dropped about once a second so newly loaded chunks and block changes show up.
 */
public final class SurfaceHeights {
    /** Returned for columns in unloaded chunks or where nothing walkable was found. */
    public static final double UNKNOWN = Double.NaN;

    private static final Map<Long, Double> cache = new HashMap<>();
    private static long cacheTime = 0;
    private static int cachePlayerY = Integer.MIN_VALUE;
    /** Increases every time the cache is dropped, so geometry built from these heights knows when to rebuild. */
    public static int generation = 0;

    private SurfaceHeights() {
    }

    /** Call once per frame before sampling. */
    public static void beginFrame(int playerY) {
        long now = System.currentTimeMillis();
        // Refresh every 5 s (block changes), or right away when the player changes floors (the roof fallback depends
        // on Y). Unloaded chunks are not cached, so they fill in as soon as they arrive.
        if (now - cacheTime > 5000 || Math.abs(playerY - cachePlayerY) > 2) {
            cache.clear();
            generation++;
            cacheTime = now;
            cachePlayerY = playerY;
        }
    }

    public static int cacheSize() {
        return cache.size();
    }

    /** Top surface Y (e.g. 64.5 for a bottom slab at y=64) of column x,z, or {@link #UNKNOWN}. */
    public static double surfaceY(ClientWorld world, int x, int z, int playerY) {
        long key = (((long) x) << 32) ^ (z & 0xffffffffL);
        Double cached = cache.get(key);
        if (cached != null) return cached;
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return UNKNOWN; // not cached: retried on the next build
        double y = compute(world, x, z, playerY);
        if (!Double.isNaN(y)) cache.put(key, y); // same as topSurfaceY: don't remember "nothing" from a still-empty chunk
        return y;
    }

    private static double compute(ClientWorld world, int x, int z, int playerY) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return UNKNOWN;
        BlockPos.Mutable pos = new BlockPos.Mutable();

        // Leaves ignored: they are not ground (trees made the totem ring and floor paint jump onto the canopy).
        int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z); // first free block above the surface
        int startScan;
        if (top <= playerY + 6) {
            // Heightmap is near or below the player: trust it, but still resolve slabs/carpets/fluids below.
            startScan = top - 1;
        } else {
            // Roof/overhang/tree above the player: look for a floor near the player's feet instead.
            startScan = playerY + 3;
        }
        int bottom = Math.max(world.getBottomY(), startScan - 24);
        for (int y = startScan; y >= bottom; y--) {
            pos.set(x, y, z);
            double surface = surfaceOf(world, pos);
            if (!Double.isNaN(surface)) {
                // Needs at least some headroom so we don't pick the inside of a wall.
                pos.set(x, y + 1, z);
                BlockState above = world.getBlockState(pos);
                if (above.isSideSolidFullSquare(world, pos, Direction.DOWN)) continue;
                return surface;
            }
        }
        return UNKNOWN;
    }

    private static double surfaceOf(ClientWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            return pos.getY() + fluid.getHeight(world, pos);
        }
        var shape = state.getCollisionShape(world, pos);
        if (shape.isEmpty()) return UNKNOWN;
        return pos.getY() + shape.getMax(Direction.Axis.Y);
    }
}
