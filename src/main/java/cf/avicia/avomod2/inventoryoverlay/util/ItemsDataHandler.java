package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.inventoryoverlay.item.*;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class ItemsDataHandler {
    public static volatile String itemFetchProgress = "";
    public static volatile Map<String, WynnItem> items;
    public static Map<String, Set<String>> possibleFilters = new HashMap<>();
    public static volatile boolean isCurrentlyFetchingItemData = false;

    private static final String BACKUP_FILE = "all-wynncraft-items-backup.json";
    // The API caches item data server-side for 1 hour (cache-control: max-age=3600), so a backup younger than that
    // cannot be outdated. Downloading more often would only cost requests from the shared keyless rate limit.
    private static final long REFRESH_AFTER_MS = 60 * 60 * 1000L;
    private static volatile String currentDataHash = null;

    /** Startup: use the backup if present, and only download when it's missing or older than REFRESH_AFTER_MS. */
    public static void updateItemsFromAPI() {
        updateItemsFromAPI(stringWynnItemMap -> {
        }, false);
    }

    /** Forced download (used by the retry button). */
    public static void updateItemsFromAPI(Consumer<Map<String, WynnItem>> callback) {
        updateItemsFromAPI(callback, true);
    }

    public static void updateItemsFromAPI(Consumer<Map<String, WynnItem>> callback, boolean force) {
        if (isCurrentlyFetchingItemData) {
            return;
        }
        if (items == null) {
            loadFromBackup(callback); // If we have items backed up, use those and load new data in the background
        }
        long backupAge = System.currentTimeMillis() - ConfigFileUtil.lastModified(BACKUP_FILE);
        if (!force && items != null && backupAge < REFRESH_AFTER_MS) {
            System.out.println("InventoryOverlay: Item backup is " + backupAge / 60000 + " min old, skipping download");
            return;
        }
        isCurrentlyFetchingItemData = true;
        itemFetchProgress = "Downloading item database...";
        new Thread(() -> {
            try {
                String allItemDataString = fetchAllItemsInOneRequest();
                if (allItemDataString == null) {
                    allItemDataString = fetchAllItemsPaged();
                }

                String newHash = sha256(allItemDataString);
                if (items != null && newHash.equals(currentDataHash)) {
                    // Nothing changed: keep the parsed items and built item stacks, just mark the backup as fresh
                    ConfigFileUtil.touch(BACKUP_FILE);
                    System.out.println("InventoryOverlay: Item data unchanged");
                    return;
                }
                items = parseAPIStringToItems(allItemDataString);
                currentDataHash = newHash;
                ItemStackBuilder.prebuild(items); // build item stacks in the background so opening a screen never has to
                callback.accept(items);
                ConfigFileUtil.writeFile(BACKUP_FILE, allItemDataString);
            } catch (Exception e) {
                e.printStackTrace();
                if (items == null) {
                    loadFromBackup(callback);
                }
            } finally {
                isCurrentlyFetchingItemData = false;
            }
        }, "AvoMod2 item download").start();
    }

    /**
     * Downloads every item with a single keyless request (?fullResult, ~1s). Returns null on any failure so the caller
     * can fall back to the paged download: fullResult was briefly restricted to API-key holders in 2026 (lifted in
     * API v3.7), so it must never be the only way to get item data.
     */
    private static String fetchAllItemsInOneRequest() {
        try {
            WebRequest.Response response = WebRequest.getCompressed("https://api.wynncraft.com/v3/item/database?fullResult", Duration.ofSeconds(60));
            if (response.status() != 200) {
                System.out.println("InventoryOverlay: fullResult download returned HTTP " + response.status() + ", falling back to paged download");
                return null;
            }
            JsonElement json = JsonParser.parseString(response.body());
            // Documented to return the "results" object directly; accept either a list or a {"results": [...]} wrapper
            JsonArray results = json.isJsonArray() ? json.getAsJsonArray()
                    : json.isJsonObject() && json.getAsJsonObject().has("results") ? json.getAsJsonObject().getAsJsonArray("results") : null;
            if (results == null || results.isEmpty()) {
                System.out.println("InventoryOverlay: fullResult download had unexpected format, falling back to paged download");
                return null;
            }
            Map<String, Object> allItemsMap = new HashMap<>();
            for (JsonElement item : results) {
                allItemsMap.put(item.getAsJsonObject().get("displayName").getAsString(), item);
            }
            itemFetchProgress = "Loaded " + allItemsMap.size() + " items";
            return new Gson().toJson(allItemsMap);
        } catch (Exception e) {
            System.out.println("InventoryOverlay: fullResult download failed (" + e + "), falling back to paged download");
            return null;
        }
    }

    /** Keyless fallback: page through the API within the guest rate limit (~6 min for all items). */
    private static String fetchAllItemsPaged() throws InterruptedException {
        final int MAX_REQUESTS_PER_MINUTE = 50;
        final long MIN_DELAY_MS = 60000 / MAX_REQUESTS_PER_MINUTE;

        final int MAX_RETRIES_PER_PAGE = 10;

        Gson gson = new Gson();
        Type listType = new TypeToken<List<JsonObject>>(){}.getType();

        Map<String, Object> allItemsMap = new HashMap<>();

        int currentPage = 1;
        int totalPages = 1;

        while (currentPage <= totalPages) {

            int attempts = 0;
            boolean success = false;

            while (!success && attempts < MAX_RETRIES_PER_PAGE) {
                long requestStart = System.currentTimeMillis();

                try {
                    String url = "https://api.wynncraft.com/v3/item/database?page=" + currentPage;
                    String response = WebRequest.getData(url);

                    if (response == null || response.isEmpty() || !response.trim().startsWith("{")) {
                        throw new RuntimeException("Invalid/non-JSON response");
                    }

                    JsonObject json = JsonParser.parseString(response).getAsJsonObject();

                    JsonObject controller = json.getAsJsonObject("controller");
                    JsonArray results = json.getAsJsonArray("results");

                    if (controller == null || results == null) {
                        throw new RuntimeException("Missing controller/results");
                    }

                    totalPages = controller.get("pages").getAsInt();

                    List<JsonObject> pageItems = gson.fromJson(results, listType);
                    if (pageItems != null) {
                        for (JsonObject item : pageItems)
                        {
                            allItemsMap.put(item.get("displayName").getAsString(), item);
                        }
                    }

                    int percent = (int) ((currentPage * 100.0) / totalPages);

                    itemFetchProgress = "Loading from API... " + percent + "% (" +
                            currentPage + "/" + totalPages +
                            ", items: " + allItemsMap.size() + ")";

                    success = true;

                    long elapsed = System.currentTimeMillis() - requestStart;
                    Thread.sleep(Math.max(MIN_DELAY_MS - elapsed, 0));

                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    attempts++;

                    long waitTime = 2000L * attempts; // grows: 2s, 4s, 6s...
                    System.out.println("InventoryOverlay: Page " + currentPage + " failed (attempt " + attempts + "): "
                            + e.getMessage() + " → waiting " + waitTime + "ms");

                    Thread.sleep(waitTime);
                }
            }

            if (!success) {
                throw new RuntimeException("Failed to fetch page " + currentPage + " after many retries");
            }

            currentPage++;
        }

        if (allItemsMap.isEmpty()) {
            throw new RuntimeException("No data fetched at all");
        }

        return gson.toJson(allItemsMap);
    }

    private static void loadFromBackup(Consumer<Map<String, WynnItem>> callback) {
        try {
            if (ConfigFileUtil.lastModified(BACKUP_FILE) == 0) {
                return; // No backup yet (first launch)
            }
            String backup = ConfigFileUtil.readFile(BACKUP_FILE);

            if (backup != null && !backup.isEmpty()) {
                backup = backup.strip();
                items = parseAPIStringToItems(backup);
                currentDataHash = sha256(backup);
                ItemStackBuilder.prebuild(items);
                callback.accept(items);
            }

        } catch (Exception e) {
            System.err.println("InventoryOverlay: Failed to load backup!");
            e.printStackTrace();
        }
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, WynnItem> parseAPIStringToItems(String apiString) {
        Gson gson = new GsonBuilder()
                .registerTypeAdapter(new TypeToken<Map<String, WynnItem>>() {
                }.getType(), new WynnItemDeserializer())
                .registerTypeAdapter(new TypeToken<Map<String, Identification>>() {
                }.getType(), new IdentificationDeserializer())
                .registerTypeAdapter(DroppedBy.class, new DroppedByDeserializer())
                .create();
        Type type = new TypeToken<Map<String, WynnItem>>() {
        }.getType();
        return gson.fromJson(apiString, type);
    }
}
