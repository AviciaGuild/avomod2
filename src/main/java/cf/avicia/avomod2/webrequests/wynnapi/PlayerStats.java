package cf.avicia.avomod2.webrequests.wynnapi;

import cf.avicia.avomod2.utils.Utils;
import cf.avicia.avomod2.webrequests.WebRequest;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.Instant;


/**
 * A player from the Wynncraft v3 player API. Getters return null (or false) when the value is missing: the player
 * doesn't exist (the API answers with an error object), is offline (server is null) or has no guild (guild is null).
 * Callers treat null as "not a player / not online / not in a guild", so these are expected cases, not errors.
 */
public class PlayerStats {

    private JsonObject playerData = null;

    public PlayerStats(String username) {
        try {
            this.playerData = new Gson().fromJson(WebRequest.getData("https://api.wynncraft.com/v3/player/" + username), JsonObject.class);
        } catch (Exception e) {
            // Network failure or a non-JSON response: behave like an unknown player
            System.err.println("[AvoMod] Player lookup failed for " + username + ": " + e);
        }
    }

    // For tests: build from an API response without a network request
    PlayerStats(JsonObject playerData) {
        this.playerData = playerData;
    }

    private static JsonElement field(JsonObject object, String name) {
        if (object == null) return null;
        JsonElement element = object.get(name);
        return element == null || element.isJsonNull() ? null : element;
    }

    private static String string(JsonObject object, String name) {
        JsonElement element = field(object, name);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private JsonObject getGuildData() {
        JsonElement guild = field(playerData, "guild");
        return guild != null && guild.isJsonObject() ? guild.getAsJsonObject() : null;
    }

    public String getUsername() {
        return string(playerData, "username");
    }

    public boolean isOnline() {
        JsonElement online = field(playerData, "online");
        return online != null && online.isJsonPrimitive() && online.getAsBoolean();
    }

    public String getServer() {
        return string(playerData, "server");
    }

    public String getTimeSinceLastJoin() {
        String lastJoin = string(playerData, "lastJoin");
        if (lastJoin == null) return null;
        try {
            Instant lastJoinedInstant = Utils.parseTimestamp(lastJoin);
            return Utils.getReadableTime((int) ((System.currentTimeMillis() - lastJoinedInstant.toEpochMilli()) / 60000));
        } catch (Exception e) {
            System.err.println("[AvoMod] Unexpected lastJoin timestamp: " + lastJoin);
            return null;
        }
    }

    public String getGuildName() {
        return string(getGuildData(), "name");
    }

    public String getGuildTag() {
        return string(getGuildData(), "prefix");
    }

    public String getGuildRank() {
        return string(getGuildData(), "rank");
    }
}
