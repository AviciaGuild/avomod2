package cf.avicia.avomod2.client.renderer.totem;

import java.util.ArrayList;
import java.util.List;

/**
 * Picks where to place a Mob Totem for one mob: the point whose totem range covers the most of the mob's spawn spots.
 * Measured in-game (2026-12-06): a Mob Totem raises spawns of every mob spawning within ~25 blocks (horizontal) of
 * it, about 20x. Spawn spots come from the item API ("droppedBy": x, y, z, spawn radius); their Y is unreliable.
 */
public final class TotemPlanner {
    public static final double DEFAULT_RADIUS = 25;
    /** Only spots this close to the player are considered, so the recommendation is somewhere reachable. */
    private static final double NEARBY = 600;

    /** A spawn spot: centre, the API's height (NaN if unknown; often wrong) and spawn radius (0 = a point). */
    public record Spot(double x, double y, double z, double radius) {
        public Spot(double x, double z, double radius) {
            this(x, Double.NaN, z, radius);
        }
    }

    /** The recommended position, the spots its range covers, and how many spots were considered. */
    public record Plan(double x, double z, List<Spot> covered, int considered) {}

    private TotemPlanner() {}

    /**
     * Candidate positions are every spot and the centre of the spots around it; a spot counts as covered when its
     * centre is within the totem radius. Most covered wins; ties go to the candidate closer to those spots' centre
     * (so the range sits over them), then to the player. Returns null without spots.
     */
    public static Plan plan(List<Spot> spots, double playerX, double playerZ, double radius) {
        if (spots.isEmpty()) return null;
        List<Spot> nearby = spots.stream().filter(s -> Math.hypot(s.x() - playerX, s.z() - playerZ) <= NEARBY).toList();
        if (nearby.isEmpty()) {
            // Nothing close: plan around the nearest spot's group instead.
            Spot nearest = spots.stream().min((a, b) -> Double.compare(Math.hypot(a.x() - playerX, a.z() - playerZ),
                    Math.hypot(b.x() - playerX, b.z() - playerZ))).orElseThrow();
            nearby = spots.stream().filter(s -> Math.hypot(s.x() - nearest.x(), s.z() - nearest.z()) <= NEARBY).toList();
        }
        List<double[]> candidates = new ArrayList<>();
        for (Spot s : nearby) {
            candidates.add(new double[]{s.x(), s.z()});
            List<Spot> around = covered(nearby, s.x(), s.z(), radius);
            candidates.add(new double[]{around.stream().mapToDouble(Spot::x).average().orElse(s.x()),
                    around.stream().mapToDouble(Spot::z).average().orElse(s.z())});
        }
        Plan best = null;
        double bestSpread = 0, bestPlayerDistance = 0;
        for (double[] c : candidates) {
            List<Spot> cov = covered(nearby, c[0], c[1], radius);
            double cx = cov.stream().mapToDouble(Spot::x).average().orElse(c[0]);
            double cz = cov.stream().mapToDouble(Spot::z).average().orElse(c[1]);
            double spread = Math.hypot(c[0] - cx, c[1] - cz);
            double playerDistance = Math.hypot(c[0] - playerX, c[1] - playerZ);
            boolean better = best == null || cov.size() > best.covered().size()
                    || (cov.size() == best.covered().size() && (spread < bestSpread - 0.5
                    || (Math.abs(spread - bestSpread) <= 0.5 && playerDistance < bestPlayerDistance)));
            if (better) {
                best = new Plan(c[0], c[1], cov, nearby.size());
                bestSpread = spread;
                bestPlayerDistance = playerDistance;
            }
        }
        return best;
    }

    /**
     * The best placement for the group of spots closest to the player (spots within two totem radii of the nearest
     * spot), even if a group further away would cover more.
     */
    public static Plan planNearest(List<Spot> spots, double playerX, double playerZ, double radius) {
        if (spots.isEmpty()) return null;
        Spot nearest = spots.stream().min((a, b) -> Double.compare(Math.hypot(a.x() - playerX, a.z() - playerZ),
                Math.hypot(b.x() - playerX, b.z() - playerZ))).orElseThrow();
        List<Spot> group = spots.stream().filter(s -> Math.hypot(s.x() - nearest.x(), s.z() - nearest.z()) <= 2 * radius).toList();
        return plan(group, playerX, playerZ, radius);
    }

    private static List<Spot> covered(List<Spot> spots, double x, double z, double radius) {
        return spots.stream().filter(s -> Math.hypot(s.x() - x, s.z() - z) <= radius).toList();
    }
}
