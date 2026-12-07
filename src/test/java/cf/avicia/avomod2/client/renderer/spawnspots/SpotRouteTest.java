package cf.avicia.avomod2.client.renderer.spawnspots;

import cf.avicia.avomod2.client.renderer.totem.TotemPlanner;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpotRouteTest {
    private static final long MIN = 60_000;
    private static final long NOW = 100 * MIN;

    @Test
    void stateFollowsTimeSinceChecked() {
        assertEquals(SpotRoute.State.UNCHECKED, SpotRoute.stateOf(0, NOW));
        assertEquals(SpotRoute.State.RECENT, SpotRoute.stateOf(NOW - MIN, NOW));
        assertEquals(SpotRoute.State.WHILE, SpotRoute.stateOf(NOW - 3 * MIN, NOW));
        assertEquals(SpotRoute.State.LONG, SpotRoute.stateOf(NOW - 7 * MIN, NOW));
        assertEquals(SpotRoute.State.UNCHECKED, SpotRoute.stateOf(NOW - 11 * MIN, NOW));
    }

    @Test
    void checkDistanceIsClampedBetween8And24() {
        assertEquals(8, SpotRoute.checkDistance(new TotemPlanner.Spot(0, 0, 3)));
        assertEquals(15, SpotRoute.checkDistance(new TotemPlanner.Spot(0, 0, 15)));
        assertEquals(24, SpotRoute.checkDistance(new TotemPlanner.Spot(0, 0, 250)));
    }

    @Test
    void visitingMarksOnlyNearbySpots() {
        List<TotemPlanner.Spot> spots = List.of(new TotemPlanner.Spot(0, 0, 10), new TotemPlanner.Spot(100, 0, 10));
        long[] checked = new long[2];
        assertTrue(SpotRoute.markVisited(spots, checked, 5, 0, NOW));
        assertEquals(NOW, checked[0]);
        assertEquals(0, checked[1]);
        // Standing there a bit longer is not a new check.
        assertFalse(SpotRoute.markVisited(spots, checked, 5, 0, NOW + 1000));
    }

    @Test
    void nextIsNearestUncheckedThenOldestChecked() {
        List<TotemPlanner.Spot> spots = List.of(new TotemPlanner.Spot(0, 0, 10), new TotemPlanner.Spot(50, 0, 10), new TotemPlanner.Spot(200, 0, 10));
        long[] checked = {NOW - MIN, 0, 0};
        assertEquals(1, SpotRoute.next(spots, checked, 0, 0, NOW), "nearest not-yet-checked spot");
        checked = new long[]{NOW - MIN, NOW - 4 * MIN, NOW - 3 * MIN};
        assertEquals(1, SpotRoute.next(spots, checked, 0, 0, NOW), "all checked recently: the one checked longest ago");
        checked = new long[]{NOW - MIN, NOW - 4 * MIN, NOW - 20 * MIN};
        assertEquals(2, SpotRoute.next(spots, checked, 0, 0, NOW), "10+ minutes ago counts as unchecked again");
        assertEquals(-1, SpotRoute.next(List.of(), new long[0], 0, 0, NOW));
    }

    @Test
    void agoText() {
        assertEquals("not checked yet", SpotRoute.ago(0, NOW));
        assertEquals("checked just now", SpotRoute.ago(NOW - 2000, NOW));
        assertEquals("checked 45s ago", SpotRoute.ago(NOW - 45_000, NOW));
        assertEquals("checked 3m ago", SpotRoute.ago(NOW - 3 * MIN - 5000, NOW));
    }

    @Test
    void arrowPointsRelativeToWhereYouLook() {
        // Facing south (yaw 0): south is ahead, west (-X) is to the right, east to the left, north behind.
        assertEquals("↑", SpotRoute.arrow(0, 0, 100));
        assertEquals("→", SpotRoute.arrow(0, -100, 0));
        assertEquals("←", SpotRoute.arrow(0, 100, 0));
        assertEquals("↓", SpotRoute.arrow(0, 0, -100));
        assertEquals("↗", SpotRoute.arrow(0, -100, 100));
        // Facing west (yaw 90): west is ahead; yaw wraps around.
        assertEquals("↑", SpotRoute.arrow(90, -100, 0));
        assertEquals("↑", SpotRoute.arrow(-270, -100, 0));
        assertEquals("↑", SpotRoute.arrow(450, -100, 0));
    }

    @Test
    void labelsStickWhileAmongTheNearest() {
        java.util.Set<Integer> labels = SpotRoute.stickyLabels(List.of(1, 2, 3, 4, 5, 6, 7), java.util.Set.of(), 3, 6);
        assertEquals(java.util.Set.of(1, 2, 3), labels, "nearest three at first");
        // Spot 7 walked closer than 3: the three labelled ones are still within the nearest 6, so they keep the labels.
        labels = SpotRoute.stickyLabels(List.of(7, 1, 2, 4, 5, 3, 6), labels, 3, 6);
        assertEquals(java.util.Set.of(1, 2, 3), labels);
        // Spot 3 dropped to 7th: its place goes to the nearest unlabelled spot.
        labels = SpotRoute.stickyLabels(List.of(7, 1, 2, 4, 5, 6, 3), labels, 3, 6);
        assertEquals(java.util.Set.of(1, 2, 7), labels);
    }
}
