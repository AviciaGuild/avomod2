package cf.avicia.avomod2.client.hud;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HudPlacementTest {
    private static final int[][] SCREENS = {{640, 360}, {960, 540}, {427, 240}, {1920, 1080}, {853, 480}};

    /** Placement as avomod up to 1.6.3 did it, in GUI pixels: saved places have to end up where they always were. */
    private static float[] oldPosition(String saved, int width, float scale, int screenWidth, int screenHeight) {
        String[] parts = saved.split(",");
        float scaledWidth = screenWidth / scale;
        float x = parts[2].equals("center") ? scaledWidth / 2 - width / 2F : Float.parseFloat(parts[0]) * scaledWidth;
        if (!parts[2].equals("center") && !Boolean.parseBoolean(parts[2])) x -= width;
        return new float[]{(int) x * scale, (int) (Float.parseFloat(parts[1]) * (screenHeight / scale)) * scale};
    }

    @Test
    void savedPlacesAreDrawnWhereTheyWereBefore() {
        String[] defaults = {"1,0.95,false", "1,0.7,false", "1,0.1,false", "0,0.2,true", "0,0.35,true", "0.42,0.56,true",
                "0.5,0.74,center", "1,0.05,false", "0.9958333,0.013888889,false", "0.3671875,0.93333334,true",
                "1.02,0.98,false", "-0.05,-0.02,true"};
        for (int[] screen : SCREENS) {
            for (String saved : defaults) {
                for (float scale : new float[]{1F, 1.5F}) {
                    for (int width : new int[]{41, 182, 300}) {
                        float[] old = oldPosition(saved, width, scale, screen[0], screen[1]);
                        HudPlacement placement = HudPlacement.parse(saved);
                        String what = saved + " width " + width + " scale " + scale + " on " + screen[0] + "x" + screen[1];
                        // The old code rounded down to its own scaled pixels, so up to one of those apart is the same place.
                        assertEquals(old[0], placement.left(width * scale, screen[0]), scale, what);
                        assertEquals(old[1], placement.top(screen[1]), scale, what);
                    }
                }
            }
        }
    }

    @Test
    void textFormIsTheOldFormat() {
        for (String saved : new String[]{"0.25,0.5,true", "0.75,0.125,false", "0.5,0.74,center"}) {
            assertEquals(saved, HudPlacement.parse(saved).toString());
        }
        assertEquals(HudPlacement.Align.RIGHT, HudPlacement.parse("1,0.95,false").align());
    }

    @Test
    void brokenTextIsIgnored() {
        for (String broken : new String[]{null, "", "1,2", "a,b,true", "NaN,0,true"}) assertNull(HudPlacement.parse(broken));
    }

    @Test
    void aMovedElementStaysWhereItWasDropped() {
        for (int[] screen : SCREENS) {
            for (float width : new float[]{41, 60, 91.5F, 182}) {
                for (int left = 0; left + width <= screen[0]; left += 7) {
                    HudPlacement placement = HudPlacement.parse(HudPlacement.at(left, 20, width, 12, screen[0], screen[1]).toString());
                    assertEquals(left, placement.left(width, screen[0]), 1);
                    assertEquals(20, placement.top(screen[1]));
                }
            }
        }
    }

    @Test
    void alignsToTheNearestSide() {
        assertEquals(HudPlacement.Align.LEFT, HudPlacement.at(10, 0, 100, 12, 640, 360).align());
        assertEquals(HudPlacement.Align.CENTER, HudPlacement.at(270, 0, 100, 12, 640, 360).align());
        assertEquals(HudPlacement.Align.RIGHT, HudPlacement.at(500, 0, 100, 12, 640, 360).align());
    }

    @Test
    void cantBeDraggedOffTheScreen() {
        assertEquals("0.0,0.0,true", HudPlacement.at(-50, -9, 100, 12, 640, 360).toString());
        HudPlacement corner = HudPlacement.at(900, 900, 100, 12, 640, 360);
        assertEquals(540, corner.left(100, 640));
        assertEquals(348, corner.top(360));
    }
}
