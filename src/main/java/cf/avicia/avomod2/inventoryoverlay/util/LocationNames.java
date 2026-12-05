package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.utils.TerritoryData;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;

/**
 * Describes a spot by the nearest named place, using guild territories (they are named after towns and areas and
 * cover almost the whole map): "in Thesead", or "300m south-west of Thesead" when outside every territory.
 */
public final class LocationNames {
    private static final String[] DIRECTIONS = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};

    private LocationNames() {}

    /** A short description, or null if territory data hasn't loaded. */
    public static String describe(int x, int z) {
        JsonObject territories = TerritoryData.territoryData;
        if (territories == null) return null;
        String nearestName = null;
        double nearestDistance = Double.MAX_VALUE;
        double nearestCenterX = 0, nearestCenterZ = 0;
        for (Map.Entry<String, JsonElement> territory : territories.entrySet()) {
            try {
                JsonObject location = territory.getValue().getAsJsonObject().getAsJsonObject("location");
                JsonArray start = location.getAsJsonArray("start"), end = location.getAsJsonArray("end");
                int x1 = Math.min(start.get(0).getAsInt(), end.get(0).getAsInt()), x2 = Math.max(start.get(0).getAsInt(), end.get(0).getAsInt());
                int z1 = Math.min(start.get(1).getAsInt(), end.get(1).getAsInt()), z2 = Math.max(start.get(1).getAsInt(), end.get(1).getAsInt());
                if (x >= x1 && x <= x2 && z >= z1 && z <= z2) return "in " + territory.getKey();
                // Distance to the territory's rectangle (0 inside), so big territories don't lose to small far ones.
                double dx = Math.max(Math.max(x1 - x, 0), x - x2), dz = Math.max(Math.max(z1 - z, 0), z - z2);
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearestName = territory.getKey();
                    nearestCenterX = (x1 + x2) / 2.0;
                    nearestCenterZ = (z1 + z2) / 2.0;
                }
            } catch (Exception ignored) {
                // Territory without a usable location.
            }
        }
        if (nearestName == null) return null;
        // Direction from the territory to the spot (Minecraft: +x east, +z south).
        double angle = Math.toDegrees(Math.atan2(z - nearestCenterZ, x - nearestCenterX));
        String direction = DIRECTIONS[(int) Math.floorMod(Math.round(angle / 45.0), 8)];
        return formatDistance(nearestDistance) + " " + direction + " of " + nearestName;
    }

    /** "850m", "1.9km", "12km". */
    public static String formatDistance(double blocks) {
        if (blocks < 1000) return Math.round(blocks) + "m";
        if (blocks < 10000) return String.format(java.util.Locale.ROOT, "%.1fkm", blocks / 1000);
        return Math.round(blocks / 1000) + "km";
    }
}
