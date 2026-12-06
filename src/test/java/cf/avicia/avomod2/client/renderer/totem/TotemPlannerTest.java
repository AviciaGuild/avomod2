package cf.avicia.avomod2.client.renderer.totem;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TotemPlannerTest {
    private static TotemPlanner.Spot spot(double x, double z) {
        return new TotemPlanner.Spot(x, z, 5);
    }

    @Test
    void picksTheSpotCoveringTheMostSpawns() {
        // A tight group of 4 spots and a lone spot 200 blocks away; the player stands next to the lone one.
        List<TotemPlanner.Spot> spots = List.of(spot(0, 0), spot(10, 0), spot(0, 12), spot(14, 10), spot(200, 0));
        TotemPlanner.Plan plan = TotemPlanner.plan(spots, 200, 5, 25);
        assertEquals(4, plan.covered().size());
        assertTrue(Math.hypot(plan.x() - 6, plan.z() - 5.5) < 8, "should sit over the group: " + plan);
        assertEquals(5, plan.considered());
    }

    @Test
    void realMuddyZombieSpots() {
        // Thick Mud's Muddy Zombie spots from the item API; the in-game test totem stood at 113.5, -1873.5.
        List<TotemPlanner.Spot> spots = List.of(new TotemPlanner.Spot(113, -1874, 20), new TotemPlanner.Spot(105, -1918, 25),
                new TotemPlanner.Spot(100, -1921, 8));
        TotemPlanner.Plan plan = TotemPlanner.plan(spots, 113, -1870, 20);
        // The two southern spots are 3 apart and 45+ blocks from the first (more than the 40-block diameter).
        assertEquals(2, plan.covered().size());
        assertTrue(plan.z() < -1900, plan.toString());
    }

    @Test
    void farAwaySpotsStillGetAPlan() {
        TotemPlanner.Plan plan = TotemPlanner.plan(List.of(spot(5000, 5000), spot(5010, 5000)), 0, 0, 25);
        assertNotNull(plan);
        assertEquals(2, plan.covered().size());
    }

    @Test
    void noSpotsNoPlan() {
        assertNull(TotemPlanner.plan(List.of(), 0, 0, 25));
    }

    @Test
    void nearestGroupInsteadOfBiggest() {
        // 2 spots where the player stands, 5 spots 200 blocks away.
        List<TotemPlanner.Spot> spots = List.of(spot(0, 0), spot(8, 0),
                spot(200, 0), spot(205, 5), spot(210, 0), spot(200, 10), spot(195, 5));
        TotemPlanner.Plan best = TotemPlanner.plan(spots, 2, 2, 25);
        TotemPlanner.Plan nearest = TotemPlanner.planNearest(spots, 2, 2, 25);
        assertEquals(5, best.covered().size());
        assertTrue(best.x() > 150, best.toString());
        assertEquals(2, nearest.covered().size());
        assertTrue(nearest.x() < 20, nearest.toString());
        assertEquals(2, nearest.considered());
    }

    private static TotemPlanner.Spot at(double x, double z, double level) {
        return new TotemPlanner.Spot(x, Double.NaN, z, 5, level);
    }

    @Test
    void spotsOnAnotherFloorDontCount() {
        // Like the moth cave: 3 spots on an upper floor (y 40) and 2 right below on a lower floor (y 22).
        List<TotemPlanner.Spot> spots = List.of(at(0, 0, 40), at(6, 0, 40), at(0, 6, 40), at(2, 2, 22), at(5, 5, 22));
        TotemPlanner.Plan plan = TotemPlanner.plan(spots, 0, 0, 25);
        assertEquals(3, plan.covered().size());
        assertEquals(40, plan.level());
        assertTrue(plan.covered().stream().allMatch(sp -> sp.level() == 40));
    }

    @Test
    void verticalEdgeIsEightBlocks() {
        TotemPlanner.Spot spot = at(0, 0, 30);
        assertTrue(TotemPlanner.inRange(spot, 0, 0, 22, 25));   // 8 below the spot: still in range
        assertFalse(TotemPlanner.inRange(spot, 0, 0, 21, 25));  // 9: out
        assertTrue(TotemPlanner.inRange(spot, 0, 0, Double.NaN, 25)); // unknown totem height: horizontal check only
        assertTrue(TotemPlanner.inRange(at(0, 0, Double.NaN), 0, 0, 0, 25)); // unknown spot height too
    }

    @Test
    void realPlasmaticShellwalkerSpotsAllFit() {
        // Reported 2026-12-06: only 2 of these 3 were covered, though they fit in a 14-block circle.
        List<TotemPlanner.Spot> spots = List.of(new TotemPlanner.Spot(411, 14, -5111, 0, 14), new TotemPlanner.Spot(414, 16, -5093, 0, 16),
                new TotemPlanner.Spot(434, 17, -5094, 0, 17));
        TotemPlanner.Plan plan = TotemPlanner.plan(spots, 420, -5100, 20);
        assertEquals(3, plan.covered().size(), plan.toString());
    }

    /** Best possible coverage by trying every position on a fine grid, at every spot level. */
    private static int bruteForce(List<TotemPlanner.Spot> spots, double radius) {
        double minX = spots.stream().mapToDouble(TotemPlanner.Spot::x).min().orElse(0) - radius;
        double maxX = spots.stream().mapToDouble(TotemPlanner.Spot::x).max().orElse(0) + radius;
        double minZ = spots.stream().mapToDouble(TotemPlanner.Spot::z).min().orElse(0) - radius;
        double maxZ = spots.stream().mapToDouble(TotemPlanner.Spot::z).max().orElse(0) + radius;
        int best = 0;
        for (double x = minX; x <= maxX; x += 0.5) {
            for (double z = minZ; z <= maxZ; z += 0.5) {
                // The totem stands on the floor of one of the spawn areas in range (or anywhere if heights are unknown).
                java.util.Set<Double> levels = new java.util.HashSet<>();
                for (TotemPlanner.Spot s : spots) if (Math.hypot(s.x() - x, s.z() - z) <= radius) levels.add(s.level());
                if (levels.isEmpty()) continue;
                for (double level : levels) {
                    int n = 0;
                    for (TotemPlanner.Spot s : spots) if (TotemPlanner.inRange(s, x, z, level, radius)) n++;
                    best = Math.max(best, n);
                }
            }
        }
        return best;
    }

    @Test
    void neverWorseThanBruteForce() {
        java.util.Random random = new java.util.Random(42);
        for (int round = 0; round < 300; round++) {
            int n = 3 + random.nextInt(10);
            boolean withLevels = round % 2 == 0;
            List<TotemPlanner.Spot> spots = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                double level = withLevels ? 20 + random.nextInt(4) * 6 : Double.NaN; // floors 0, 6, 12, 18 blocks apart
                spots.add(new TotemPlanner.Spot(random.nextDouble() * 80, Double.NaN, random.nextDouble() * 80, 0, level));
            }
            TotemPlanner.Plan plan = TotemPlanner.plan(spots, 40, 40, 20);
            int expected = bruteForce(spots, 20);
            assertTrue(plan.covered().size() >= expected, "round " + round + ": planner " + plan.covered().size() + " < brute force " + expected + " for " + spots);
            // And what it claims is really in range of where it says.
            for (TotemPlanner.Spot s : plan.covered()) assertTrue(TotemPlanner.inRange(s, plan.x(), plan.z(), plan.level(), 20));
        }
    }
}
