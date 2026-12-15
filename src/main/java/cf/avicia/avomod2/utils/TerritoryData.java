package cf.avicia.avomod2.utils;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.territory.TerritoriesHolder;
import cf.avicia.avomod2.utils.territory.Territory;
import cf.avicia.avomod2.webrequests.TerritoryDataHttpServer;
import cf.avicia.avomod2.webrequests.WebRequest;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import oshi.util.tuples.Pair;

import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.Minecraft;

public class TerritoryData {
    private final static Map<String, String> defenses = new HashMap<>();
    public static List<String> territoryList;
    public static JsonObject territoryData;
    public static TerritoriesHolder advancementsTerritoryData;
    private static boolean hasDataBeenRequested = false;
    private static boolean hasServerBeenStarted = false;
    private static HttpServer server;

    private static int tick = 0;

    public static void updateTerritoryData() {
        try {
            if (Minecraft.getInstance().getConnection() == null) return;
            Map<String, Territory> territoriesMap = new HashMap<>();

            for (AdvancementNode placedAdvancement : Minecraft.getInstance().getConnection().getAdvancements().tree().nodes()) {
                Advancement advancement = placedAdvancement.advancement();
                if (advancement.display().isPresent()) {
                    try {
                        String territoryName = advancement.display().get().title().getString().trim();
                        String territoryDataFormatted = Utils.getUnformattedString(advancement.display().get().description().getString());
                        if (territoryDataFormatted == null) return;
                        String territoryData = territoryDataFormatted.trim().replaceAll("\\s+", " ").replaceAll("\\n", " ");

                        int index1 = territoryData.indexOf("Territory Defences: ");
                        int index2 = territoryData.indexOf(" Trading Routes");

                        if (index1 != -1 && index2 != -1) {
                            Territory territory = Territory.parseTerritory(territoryData, advancement.display().get().type() == AdvancementType.CHALLENGE);
                            territoriesMap.put(territoryName, territory);
                            String territoryDefense = territoryData.substring(index1 + 20, index2);

                            defenses.put(territoryName, territoryDefense);
                        }
                    } catch (ArrayIndexOutOfBoundsException e) {
                        e.printStackTrace();
                    }
                }
            }
            advancementsTerritoryData = new TerritoriesHolder(territoriesMap);
        } catch (NullPointerException e) {
            e.printStackTrace();
        }
    }

    public static Pair<String, Long> getTerritoryDefense(String territoryName, Long warTimestamp) {
        return new Pair<>(defenses.getOrDefault(territoryName, "Unknown"), warTimestamp);
    }

    public static String territoryAtCoordinates(Pair<Integer, Integer> coordinates) {
        if (territoryData == null) return null;
        for (Map.Entry<String, JsonElement> territory : territoryData.entrySet()) {
            JsonObject locationObject = territory.getValue().getAsJsonObject().getAsJsonObject("location");
            int apiStartX = locationObject.get("start").getAsJsonArray().get(0).getAsInt();
            int apiStartY = locationObject.get("start").getAsJsonArray().get(1).getAsInt();
            int apiEndX = locationObject.get("end").getAsJsonArray().get(0).getAsInt();
            int apiEndY = locationObject.get("end").getAsJsonArray().get(1).getAsInt();
            int startX = Math.min(apiStartX, apiEndX);
            int startY = Math.min(apiStartY, apiEndY);
            int endX = Math.max(apiStartX, apiEndX);
            int endY = Math.max(apiStartY, apiEndY);

            if (coordinates.getA() > startX && coordinates.getA() < endX && coordinates.getB() > startY && coordinates.getB() < endY) {
                return territory.getKey();
            }
        }

        return null;
    }

    private static void makeApiRequest() {
        hasDataBeenRequested = true;
        try {
            new Thread(() -> {
                String response = WebRequest.getData("https://api.wynncraft.com/v3/guild/list/territory");
                territoryData = new Gson().fromJson(response, JsonObject.class);
                territoryList = territoryData.entrySet().stream().map(Map.Entry::getKey).collect(Collectors.toList());
            }).start();
        } catch (Exception e) {
            new Thread(() -> {
                try {
                    Thread.sleep(10000);
                    makeApiRequest();
                } catch (Exception err) {
                    err.printStackTrace();
                }
            }).start();
        }

    }

    private static void startHTTPServer() {
        hasServerBeenStarted = true;
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 50036), 0);
            server.createContext("/api/data", new TerritoryDataHttpServer());
            server.setExecutor(null); // creates a default executor
            server.start();
            System.out.println("Territory data started on port 50036");
        } catch (Exception e) {
            Thread retry = new Thread(() -> {
                try {
                    Thread.sleep(60_000);
                    startHTTPServer();
                } catch (Exception err) {
                    err.printStackTrace();
                }
            });
            retry.setDaemon(true);
            retry.start();
        }
    }

    /**
     * The server's dispatcher thread is not a daemon, so it would keep the game running after it is closed (since 26.x
     * the client then waits for it and a watchdog crashes the game). Called when the client stops.
     */
    public static void stopHTTPServer() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

        public static Coordinates getMiddleOfTerritory(String territory) {
        if (territoryData == null) return null;
        if (!territoryData.has("Ragni")) return null;
        JsonObject territoryObject = territoryData.getAsJsonObject(territory);
        if (territoryObject == null) return null;

        JsonObject locationObject = territoryObject.getAsJsonObject("location");
        if (locationObject.isJsonNull()) return null;

        int apiStartX = locationObject.get("start").getAsJsonArray().get(0).getAsInt();
        int apiStartY = locationObject.get("start").getAsJsonArray().get(1).getAsInt();
        int apiEndX = locationObject.get("end").getAsJsonArray().get(0).getAsInt();
        int apiEndY = locationObject.get("end").getAsJsonArray().get(1).getAsInt();
        int middleX = (apiStartX + apiEndX) / 2;
        int middleZ = (apiStartY + apiEndY) / 2;
        return new Coordinates(middleX, 0, middleZ);
    }

    public static void onTick() {
        if (ConfigsHandler.getConfigBoolean("disableAll") || Minecraft.getInstance().player == null) return;
        if (!hasDataBeenRequested) {
            makeApiRequest();
        }
        if (ConfigsHandler.getConfigBoolean("shareAdvancementsData") && !hasServerBeenStarted) {
            startHTTPServer();
        }

        if (!ConfigsHandler.getConfigBoolean("shareAdvancementsData") && hasServerBeenStarted) {
            // If the setting was turned off after the server was already started, stop the server
            server.stop(0);
            // Also make it ready to start again if the feature is enabled again
            hasServerBeenStarted = false;
        }
        tick++;
        if (tick >= 20 * 10 || defenses.isEmpty()) {
            updateTerritoryData();
            tick = 0;
        }
    }
}
