package cf.avicia.avomod2.client.renderer.territoryhighlight;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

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
    public static double surfaceY(ClientLevel world, int x, int z, int playerY) {
        long key = (((long) x) << 32) ^ (z & 0xffffffffL);
        Double cached = cache.get(key);
        if (cached != null) return cached;
        if (!world.hasChunk(x >> 4, z >> 4)) return UNKNOWN; // not cached: retried on the next build
        double y = compute(world, x, z, playerY);
        if (!Double.isNaN(y)) cache.put(key, y); // same as topSurfaceY: don't remember "nothing" from a still-empty chunk
        return y;
    }

    private static double compute(ClientLevel world, int x, int z, int playerY) {
        if (!world.hasChunk(x >> 4, z >> 4)) return UNKNOWN;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        // Leaves ignored: they are not ground (trees made the totem ring and floor paint jump onto the canopy).
        int top = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z); // first free block above the surface
        int startScan;
        if (top <= playerY + 6) {
            // Heightmap is near or below the player: trust it, but still resolve slabs/carpets/fluids below.
            startScan = top - 1;
        } else {
            // Roof/overhang/tree above the player: look for a floor near the player's feet instead.
            startScan = playerY + 3;
        }
        int bottom = Math.max(world.getMinY(), startScan - 24);
        for (int y = startScan; y >= bottom; y--) {
            pos.set(x, y, z);
            double surface = surfaceOf(world, pos);
            if (!Double.isNaN(surface)) {
                // Needs at least some headroom so we don't pick the inside of a wall.
                pos.set(x, y + 1, z);
                BlockState above = world.getBlockState(pos);
                if (above.isFaceSturdy(world, pos, Direction.DOWN)) continue;
                return surface;
            }
        }
        return UNKNOWN;
    }

    private static final Map<Long, Double> topCache = new HashMap<>();
    private static final Map<String, Double> floorCache = new HashMap<>();
    private static int extraCacheGeneration = -1;

    private static void syncExtraCaches() {
        if (extraCacheGeneration != generation) {
            topCache.clear();
            floorCache.clear();
            extraCacheGeneration = generation;
        }
    }

    /** The column's top surface (leaves ignored), independent of the player. {@link #UNKNOWN} if not loaded. */
    public static double topSurfaceY(ClientLevel world, int x, int z) {
        syncExtraCaches();
        long key = (((long) x) << 32) ^ (z & 0xffffffffL);
        Double cached = topCache.get(key);
        if (cached != null) return cached;
        if (!world.hasChunk(x >> 4, z >> 4)) return UNKNOWN;
        int top = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double result = UNKNOWN;
        for (int y = top - 1; y >= Math.max(world.getMinY(), top - 24); y--) {
            pos.set(x, y, z);
            double surface = surfaceOf(world, pos);
            if (!Double.isNaN(surface)) {
                result = surface;
                break;
            }
        }
        // A chunk counts as loaded slightly before its blocks are there; don't remember "nothing" from that moment.
        if (!Double.isNaN(result)) topCache.put(key, result);
        return result;
    }

    /**
     * The standable floor (a block to stand on with two free blocks above) closest to {@code nearY}, searching at most
     * {@code maxDistance} blocks up and down. {@link #UNKNOWN} if there is none or the chunk isn't loaded.
     */
    public static double floorNear(ClientLevel world, int x, int z, int nearY, int maxDistance) {
        syncExtraCaches();
        String key = x + "," + z + "," + nearY + "," + maxDistance;
        Double cached = floorCache.get(key);
        if (cached != null) return cached;
        if (!world.hasChunk(x >> 4, z >> 4)) return UNKNOWN;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double result = UNKNOWN;
        for (int d = 0; d <= maxDistance && Double.isNaN(result); d++) {
            for (int y : d == 0 ? new int[]{nearY} : new int[]{nearY - d, nearY + d}) {
                if (y < world.getMinY() || y > world.getMaxY()) continue;
                pos.set(x, y, z);
                double surface = surfaceOf(world, pos);
                if (Double.isNaN(surface) || !passable(world, pos.set(x, y + 1, z)) || !passable(world, pos.set(x, y + 2, z))) continue;
                result = surface;
                break;
            }
        }
        // "No floor here" is only remembered once the column has blocks (see topSurfaceY).
        if (!Double.isNaN(result) || !Double.isNaN(topSurfaceY(world, x, z))) floorCache.put(key, result);
        return result;
    }

    private static boolean passable(ClientLevel world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getCollisionShape(world, pos).isEmpty() || !state.getFluidState().isEmpty();
    }

    private static double surfaceOf(ClientLevel world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            return pos.getY() + fluid.getHeight(world, pos);
        }
        var shape = state.getCollisionShape(world, pos);
        if (shape.isEmpty()) return UNKNOWN;
        return pos.getY() + shape.max(Direction.Axis.Y);
    }
}
