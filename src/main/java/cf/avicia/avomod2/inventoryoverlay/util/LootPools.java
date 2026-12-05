package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.webrequests.WebRequest;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * This week's lootrun camp and raid reward pools (GET /v3/map/loot-pools), by item name. Fetched in the background
 * when an item info panel opens and at most every 5 minutes; the API itself caches for 2 minutes.
 */
public final class LootPools {
    /** One pool an item is in this week. */
    public record Entry(String poolName, String poolType, boolean shiny) {}

    private static final String URL = "https://api.wynncraft.com/v3/map/loot-pools";
    private static final long REFRESH_MILLIS = 5 * 60 * 1000;

    private static volatile Map<String, List<Entry>> byItem = Map.of();
    private static volatile long lastFetch = 0;
    /** Increases whenever new data arrives, so open screens know to rebuild. */
    private static volatile int version = 0;
    private static final AtomicBoolean fetching = new AtomicBoolean(false);

    private LootPools() {}

    public static int version() {
        return version;
    }

    public static boolean loaded() {
        return version > 0;
    }

    /** Pools the item is in this week (empty if none or not loaded yet). */
    public static List<Entry> forItem(String itemName) {
        return byItem.getOrDefault(itemName, List.of());
    }

    public static void refreshIfStale() {
        if (System.currentTimeMillis() - lastFetch < REFRESH_MILLIS || !fetching.compareAndSet(false, true)) return;
        Thread thread = new Thread(() -> {
            try {
                String response = WebRequest.getData(URL);
                if (response != null) {
                    byItem = parse(JsonParser.parseString(response));
                    lastFetch = System.currentTimeMillis();
                    version++;
                }
            } catch (Exception e) {
                // Leave the old data; try again next time a panel opens.
            } finally {
                fetching.set(false);
            }
        }, "AvoMod loot pools");
        thread.setDaemon(true);
        thread.start();
    }

    static Map<String, List<Entry>> parse(JsonElement json) {
        Map<String, List<Entry>> out = new HashMap<>();
        if (!json.isJsonArray()) return out;
        for (JsonElement poolElement : json.getAsJsonArray()) {
            JsonObject pool = poolElement.getAsJsonObject();
            String poolName = pool.has("name") ? pool.get("name").getAsString() : "?";
            String poolType = pool.has("type") ? pool.get("type").getAsString() : "";
            JsonArray rewards = pool.has("rewards") ? pool.getAsJsonArray("rewards") : new JsonArray();
            for (JsonElement rewardElement : rewards) {
                JsonObject reward = rewardElement.getAsJsonObject();
                if (!reward.has("name") || !"ITEM".equals(reward.has("type") ? reward.get("type").getAsString() : "")) continue;
                boolean shiny = reward.has("shiny") && reward.get("shiny").getAsBoolean();
                out.computeIfAbsent(reward.get("name").getAsString(), k -> new ArrayList<>()).add(new Entry(poolName, poolType, shiny));
            }
        }
        return out;
    }
}
