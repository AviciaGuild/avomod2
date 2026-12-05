package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.webrequests.WebRequest;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Profession gathering nodes (GET /v3/map/gathering-nodes, ~1.6 MB, cached by the API for an hour), by resource.
 * Fetched in the background the first time a material's info panel opens, then at most hourly.
 */
public final class GatheringNodes {
    /** x, y, z and the node's gathering level. */
    public record Node(int x, int y, int z, int level) {}

    private static final String URL = "https://api.wynncraft.com/v3/map/gathering-nodes";
    private static final long REFRESH_MILLIS = 60 * 60 * 1000;

    private static volatile Map<String, List<Node>> byResource = Map.of();
    private static volatile long lastFetch = 0;
    private static volatile int version = 0;
    private static final AtomicBoolean fetching = new AtomicBoolean(false);

    private GatheringNodes() {}

    public static int version() {
        return version;
    }

    public static boolean loaded() {
        return version > 0;
    }

    /** Nodes of a resource such as "COPPER" or "OAK" (empty if none or not loaded yet). */
    public static List<Node> forResource(String resource) {
        return byResource.getOrDefault(resource.toUpperCase(Locale.ROOT), List.of());
    }

    /**
     * The node resource and profession for a material name: "Copper Ingot" is mined from COPPER nodes, "Oak Plank"
     * cut from OAK, ... Returns null for anything that isn't a gathered material name.
     */
    public static String[] resourceAndProfession(String materialName) {
        if (materialName == null) return null;
        String[] words = materialName.trim().split("\\s+");
        if (words.length != 2) return null;
        String profession = switch (words[1].toLowerCase(Locale.ROOT)) {
            case "ingot", "gem" -> "Mining";
            case "plank", "paper" -> "Woodcutting";
            case "grains", "string" -> "Farming";
            case "meat", "oil" -> "Fishing";
            default -> null;
        };
        return profession == null ? null : new String[]{words[0].toUpperCase(Locale.ROOT), profession};
    }

    /**
     * Professions that have materials from this resource, e.g. DERNIC -> all four, MOLTEN -> Mining and Fishing. The API
     * labels all of a resource's nodes the same, so for shared resources the nodes can't be told apart by profession.
     */
    public static java.util.Set<String> professionsOf(String resource, java.util.Collection<String> materialNames) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (String name : materialNames) {
            String[] rp = resourceAndProfession(name);
            if (rp != null && rp[0].equalsIgnoreCase(resource)) out.add(rp[1]);
        }
        return out;
    }

    public static void refreshIfStale() {
        if (System.currentTimeMillis() - lastFetch < REFRESH_MILLIS || !fetching.compareAndSet(false, true)) return;
        Thread thread = new Thread(() -> {
            try {
                String response = WebRequest.getData(URL);
                if (response != null) {
                    Map<String, List<Node>> out = new HashMap<>();
                    for (JsonElement element : JsonParser.parseString(response).getAsJsonArray()) {
                        JsonObject node = element.getAsJsonObject();
                        if (!node.has("resource")) continue;
                        out.computeIfAbsent(node.get("resource").getAsString().toUpperCase(Locale.ROOT), k -> new ArrayList<>())
                                .add(new Node(node.get("x").getAsInt(), node.get("y").getAsInt(), node.get("z").getAsInt(),
                                        node.has("level") ? node.get("level").getAsInt() : 0));
                    }
                    byResource = out;
                    lastFetch = System.currentTimeMillis();
                    version++;
                }
            } catch (Exception e) {
                // Keep the old data; try again next time.
            } finally {
                fetching.set(false);
            }
        }, "AvoMod gathering nodes");
        thread.setDaemon(true);
        thread.start();
    }
}
