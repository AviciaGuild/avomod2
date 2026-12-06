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
        TotemPlanner.Plan plan = TotemPlanner.plan(spots, 113, -1870, 25);
        // The two southern spots are 3 apart and 44+ blocks from the first: covering both of them wins.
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
}
