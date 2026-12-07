package cf.avicia.avomod2.client.renderer.spawnspots;

import cf.avicia.avomod2.client.renderer.totem.TotemPlanner;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Bookkeeping for walking a mob's spawn spots (e.g. looking for a rare mob): which spots you have checked, how long
 * ago, and which one to go to next. No Minecraft code, so it can be unit-tested.
 */
public final class SpotRoute {
    /** Rare-mob respawn times aren't known, so the colours only say how long ago you were there. */
    public static final long RECENT_MILLIS = 2 * 60 * 1000;
    public static final long WHILE_MILLIS = 5 * 60 * 1000;
    public static final long LONG_MILLIS = 10 * 60 * 1000;

    public enum State {
        /** The spot to go to next. */
        NEXT(0xFFFFFFFF),
        /** Not checked yet, or more than 10 minutes ago. */
        UNCHECKED(0xFF55FFFF),
        /** Checked in the last 2 minutes. */
        RECENT(0xFFAAAAAA),
        /** Checked 2-5 minutes ago. */
        WHILE(0xFFFFFF55),
        /** Checked 5-10 minutes ago. */
        LONG(0xFFFFAA00);

        public final int color;

        State(int color) {
            this.color = color;
        }
    }

    private SpotRoute() {}

    /** The state from when the spot was last checked (0 = never), ignoring whether it is the next one. */
    public static State stateOf(long checkedAt, long now) {
        if (checkedAt <= 0) return State.UNCHECKED;
        long age = now - checkedAt;
        if (age < RECENT_MILLIS) return State.RECENT;
        if (age < WHILE_MILLIS) return State.WHILE;
        if (age < LONG_MILLIS) return State.LONG;
        return State.UNCHECKED;
    }

    /**
     * How close (horizontally, to the centre) counts as having checked a spot: inside its spawn area, but at most 24
     * blocks in (from there you see the mobs of a big area) and at least 8 (tiny areas).
     */
    public static double checkDistance(TotemPlanner.Spot spot) {
        return Math.max(8, Math.min(spot.radius(), 24));
    }

    /**
     * Marks every spot the player is close enough to as checked now.
     *
     * @return whether a spot became checked that wasn't recently checked (to update the "next" spot)
     */
    public static boolean markVisited(List<TotemPlanner.Spot> spots, long[] checkedAt, double px, double pz, long now) {
        boolean changed = false;
        for (int i = 0; i < spots.size(); i++) {
            TotemPlanner.Spot spot = spots.get(i);
            if (Math.hypot(spot.x() - px, spot.z() - pz) <= checkDistance(spot)) {
                if (stateOf(checkedAt[i], now) != State.RECENT) changed = true;
                checkedAt[i] = now;
            }
        }
        return changed;
    }

    /**
     * The spot to go to next: the nearest one you haven't been to (or not for 10 minutes); if there is none, the one
     * checked longest ago. -1 if there are no spots.
     */
    public static int next(List<TotemPlanner.Spot> spots, long[] checkedAt, double px, double pz, long now) {
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < spots.size(); i++) {
            if (stateOf(checkedAt[i], now) != State.UNCHECKED) continue;
            double d = Math.hypot(spots.get(i).x() - px, spots.get(i).z() - pz);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        if (best >= 0) return best;
        for (int i = 0; i < spots.size(); i++) {
            if (best < 0 || checkedAt[i] < checkedAt[best]) best = i;
        }
        return best;
    }

    /** "never", "just now", "45s ago", "3m ago". */
    public static String ago(long checkedAt, long now) {
        if (checkedAt <= 0) return "not checked yet";
        long seconds = (now - checkedAt) / 1000;
        if (seconds < 5) return "checked just now";
        if (seconds < 60) return "checked " + seconds + "s ago";
        return "checked " + seconds / 60 + "m ago";
    }

    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    /**
     * An arrow pointing from where the player looks to the target: "↑" ahead, "→" to the right, "↓" behind.
     * Minecraft yaw: 0 = facing +Z (south), 90 = facing -X (west); increasing yaw turns right.
     */
    public static String arrow(double playerYaw, double dx, double dz) {
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = ((targetYaw - playerYaw) % 360 + 540) % 360 - 180; // -180..180, positive = to the right
        int index = Math.floorMod((int) Math.round(relative / 45), 8);
        return ARROWS[index];
    }

    /**
     * Which far spots get a label, without labels jumping between spots as you walk: a labelled spot keeps its label
     * while it is among the nearest {@code keepWithin}; free places go to the nearest unlabelled spots, up to {@code max}.
     *
     * @param byDistance far spot indices, nearest first
     */
    public static Set<Integer> stickyLabels(List<Integer> byDistance, Set<Integer> current, int max, int keepWithin) {
        Set<Integer> out = new LinkedHashSet<>();
        for (int rank = 0; rank < byDistance.size() && rank < keepWithin; rank++) {
            if (current.contains(byDistance.get(rank)) && out.size() < max) out.add(byDistance.get(rank));
        }
        for (int i = 0; i < byDistance.size() && out.size() < max; i++) out.add(byDistance.get(i));
        return out;
    }
}
