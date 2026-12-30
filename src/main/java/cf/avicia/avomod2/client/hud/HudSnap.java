package cf.avicia.avomod2.client.hud;

import java.util.List;

/** Lines a dragged HUD element up with the screen and the other elements, along one axis. */
record HudSnap(float position, float guide) {
    static final float DISTANCE = 4;

    /** Something to line up with, from start to end. */
    record Span(float start, float end) {}

    /**
     * @param screen the middle and edges of the screen
     * @return where the element ends up and the line it is on, or null if nothing is close enough
     */
    static HudSnap find(float position, float size, float screen, List<Span> others) {
        HudSnap best = closer(null, position, position, 0, 0);
        best = closer(best, position, position + size, screen, size);
        best = closer(best, position, position + size / 2, screen / 2, size / 2);
        for (Span other : others) {
            for (float edge : new float[]{other.start, other.end}) {
                best = closer(best, position, position, edge, 0);
                best = closer(best, position, position + size, edge, size);
            }
            best = closer(best, position, position + size / 2, (other.start + other.end) / 2, size / 2);
        }
        return best;
    }

    /** @param mine the part of the element, this far from its start, that would move onto the guide */
    private static HudSnap closer(HudSnap best, float position, float mine, float guide, float fromStart) {
        float distance = Math.abs(mine - guide);
        if (distance > DISTANCE || best != null && Math.abs(best.position - position) <= distance) return best;
        return new HudSnap(guide - fromStart, guide);
    }
}
