package cf.avicia.avomod2.client.renderer.totem;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Picks where to place a Mob Totem for one mob: the point whose totem range covers the most of the mob's spawn spots.
 * Measured in-game (2026-12-06): a Mob Totem boosts spawn spots within ~20 blocks horizontally (its own light-blue
 * particle ring has a radius of 18.5-21.5) and about 8 blocks vertically (strongest near its own height, nothing from
 * ~11-12 blocks up or down), about 20x. Mobs then appear up to ~25 blocks away because each spot scatters its mobs
 * within its own spawn radius.
 * Spawn spots come from the item API ("droppedBy": x, y, z, spawn radius); the API's Y is often wrong, so the vertical
 * check uses the floor level found in the world ({@link Spot#level()}) and is skipped where that is unknown.
 */
public final class TotemPlanner {
    public static final double DEFAULT_RADIUS = 20;
    /** How far above or below the totem a spawn spot can be and still be boosted. */
    public static final double VERTICAL_RANGE = 8;
    /** Only spots this close to the player are considered, so the recommendation is somewhere reachable. */
    private static final double NEARBY = 600;

    /**
     * A spawn spot: centre, the API's height (NaN if unknown; often wrong), spawn radius (0 = a point), the floor
     * level found in the world (NaN if not known, e.g. the chunk isn't loaded) and which mob spawns there (may be null
     * when planning for a single mob).
     */
    public record Spot(double x, double y, double z, double radius, double level, String mob) {
        public Spot(double x, double y, double z, double radius, double level) {
            this(x, y, z, radius, level, null);
        }

        public Spot(double x, double y, double z, double radius) {
            this(x, y, z, radius, Double.NaN, null);
        }

        public Spot(double x, double z, double radius) {
            this(x, Double.NaN, z, radius, Double.NaN, null);
        }

        public Spot withLevel(double newLevel) {
            return new Spot(x, y, z, radius, newLevel, mob);
        }

        public Spot withMob(String name) {
            return new Spot(x, y, z, radius, level, name);
        }
    }

    /**
     * The recommended position and the height to place the totem at (NaN if unknown), the spots its range covers,
     * and how many spots were considered.
     */
    public record Plan(double x, double z, double level, List<Spot> covered, int considered) {}

    private TotemPlanner() {}

    /**
     * Candidate positions are every spot, the centre of the spots around it and the circle centres through every
     * pair of spots ({@link #candidatePositions}), each tried at the levels of the spots there. A spot counts as covered when its centre is within the totem radius horizontally and, if both
     * heights are known, within {@link #VERTICAL_RANGE} vertically. Most covered wins; ties go to the candidate closer
     * to those spots' centre (so the range sits over them), then to the player. Returns null without spots.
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
        List<double[]> candidates = candidatePositions(nearby, radius);
        Plan best = null;
        double bestSpread = 0, bestPlayerDistance = 0;
        for (double[] c : candidates) {
            for (double level : candidateLevels(nearby, c[0], c[1], radius)) {
                List<Spot> cov = covered(nearby, c[0], c[1], level, radius);
                double cx = cov.stream().mapToDouble(Spot::x).average().orElse(c[0]);
                double cz = cov.stream().mapToDouble(Spot::z).average().orElse(c[1]);
                double spread = Math.hypot(c[0] - cx, c[1] - cz);
                double playerDistance = Math.hypot(c[0] - playerX, c[1] - playerZ);
                boolean better = best == null || cov.size() > best.covered().size()
                        || (cov.size() == best.covered().size() && (spread < bestSpread - 0.5
                        || (Math.abs(spread - bestSpread) <= 0.5 && playerDistance < bestPlayerDistance)));
                if (better) {
                    best = new Plan(c[0], c[1], level, cov, nearby.size());
                    bestSpread = spread;
                    bestPlayerDistance = playerDistance;
                }
            }
        }
        // Prefer the middle of the covered spots when that still covers all of them (a circle through two spots puts
        // them right on the edge).
        if (best != null && !best.covered().isEmpty()) {
            double cx = best.covered().stream().mapToDouble(Spot::x).average().orElse(best.x());
            double cz = best.covered().stream().mapToDouble(Spot::z).average().orElse(best.z());
            List<Spot> atCentre = covered(nearby, cx, cz, best.level(), radius);
            if (atCentre.containsAll(best.covered()) && atCentre.size() >= best.covered().size()) {
                best = new Plan(cx, cz, best.level(), atCentre, best.considered());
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

    /**
     * Every position that can be the centre of a best circle: each spot itself, and for every pair of spots closer
     * than two radii the two circle centres that put both spots exactly on the edge. Any group of spots that fits in
     * one circle also fits in a circle through two of them (or centred on one), so the maximum is always among these.
     * Also the centroid of each spot's neighbourhood, which tends to sit more centrally over a group.
     */
    static List<double[]> candidatePositions(List<Spot> spots, double radius) {
        List<double[]> candidates = new ArrayList<>();
        double r = radius - 1e-6; // exactly-on-the-edge spots must still count after rounding
        for (int i = 0; i < spots.size(); i++) {
            Spot a = spots.get(i);
            candidates.add(new double[]{a.x(), a.z()});
            double sx = 0, sz = 0;
            int n = 0;
            for (Spot s : spots) {
                if (Math.hypot(s.x() - a.x(), s.z() - a.z()) <= radius) {
                    sx += s.x();
                    sz += s.z();
                    n++;
                }
            }
            candidates.add(new double[]{sx / n, sz / n});
            for (int j = i + 1; j < spots.size(); j++) {
                Spot b = spots.get(j);
                double dx = b.x() - a.x(), dz = b.z() - a.z();
                double d = Math.hypot(dx, dz);
                if (d == 0 || d > 2 * r) continue;
                double mx = (a.x() + b.x()) / 2, mz = (a.z() + b.z()) / 2;
                double h = Math.sqrt(Math.max(0, r * r - (d / 2) * (d / 2)));
                // Perpendicular to the pair, both sides.
                candidates.add(new double[]{mx - dz / d * h, mz + dx / d * h});
                candidates.add(new double[]{mx + dz / d * h, mz - dx / d * h});
            }
        }
        return candidates;
    }

    /** Whether a spot at this position is boosted by a totem at (x, level, z); unknown heights don't rule it out. */
    public static boolean inRange(Spot s, double x, double z, double level, double radius) {
        if (Math.hypot(s.x() - x, s.z() - z) > radius) return false;
        return Double.isNaN(level) || Double.isNaN(s.level()) || Math.abs(s.level() - level) <= VERTICAL_RANGE;
    }

    /** The known levels of spots horizontally in range of the position, or just NaN if none is known. */
    private static Set<Double> candidateLevels(List<Spot> spots, double x, double z, double radius) {
        Set<Double> levels = new LinkedHashSet<>();
        for (Spot s : spots) {
            if (!Double.isNaN(s.level()) && Math.hypot(s.x() - x, s.z() - z) <= radius) levels.add(s.level());
        }
        if (levels.isEmpty()) levels.add(Double.NaN);
        return levels;
    }

    private static List<Spot> covered(List<Spot> spots, double x, double z, double level, double radius) {
        return spots.stream().filter(s -> inRange(s, x, z, level, radius)).toList();
    }
}
