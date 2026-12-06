package cf.avicia.avomod2.client.renderer.totem;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class TotemHighlightTest {
    @Test
    void singleSpikesAreRemoved() {
        // Flat ground at 64 with a tree trunk (one point) and a two-block-wide fence top.
        double[] heights = {64, 64, 70, 64, 64, 64, 66, 66, 64, 64, 64, 64};
        double[] smooth = TotemHighlight.smoothRing(heights, 0);
        assertArrayEquals(new double[]{64, 64, 64, 64, 64, 64, 64, 64, 64, 64, 64, 64}, smooth, 0.001);
    }

    @Test
    void realStepsAreKept() {
        // Half the ring is on a ledge 3 blocks higher.
        double[] heights = {64, 64, 64, 64, 64, 64, 67, 67, 67, 67, 67, 67};
        double[] smooth = TotemHighlight.smoothRing(heights, 0);
        assertArrayEquals(heights, smooth, 0.001);
    }

    @Test
    void unknownHeightsUseNeighbours() {
        double[] heights = {64, Double.NaN, 64, 64, 64, 64};
        assertArrayEquals(new double[]{64, 64, 64, 64, 64, 64}, TotemHighlight.smoothRing(heights, 0), 0.001);
        double[] none = {Double.NaN, Double.NaN, Double.NaN};
        assertArrayEquals(new double[]{50, 50, 50}, TotemHighlight.smoothRing(none, 50), 0.001);
    }
}
