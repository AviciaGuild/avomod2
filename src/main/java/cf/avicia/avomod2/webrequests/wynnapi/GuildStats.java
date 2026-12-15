package cf.avicia.avomod2.webrequests.wynnapi;

import cf.avicia.avomod2.utils.Utils;
import cf.avicia.avomod2.webrequests.WebRequest;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class GuildStats {

    private static final String GUILD_API = "https://api.wynncraft.com/v3/guild/";
    private JsonObject guildData = null;

    public GuildStats(String guildName) {
        this.guildData = fetch(GUILD_API + encode(guildName));
    }

    private GuildStats(JsonObject guildData) {
        this.guildData = guildData;
    }

    /**
     * Finds a guild by tag or name using only the official API. Tag lookups are case-sensitive, so a 3-4 character
     * query is tried as typed, then uppercased, before being treated as a guild name.
     * @return the guild, or null if nothing matched
     */
    public static GuildStats lookup(String tagOrName) {
        String query = tagOrName.trim();
        if (query.length() == 3 || query.length() == 4) {
            JsonObject byTag = fetch(GUILD_API + "prefix/" + encode(query));
            if (byTag == null && !query.equals(query.toUpperCase())) {
                byTag = fetch(GUILD_API + "prefix/" + encode(query.toUpperCase()));
            }
            if (byTag != null) {
                return new GuildStats(byTag);
            }
        }
        JsonObject byName = fetch(GUILD_API + encode(query));
        return byName == null ? null : new GuildStats(byName);
    }

    /** Returns the guild JSON, or null if the request failed or the API returned an error (e.g. 404 not found). */
    private static JsonObject fetch(String url) {
        try {
            JsonObject json = new Gson().fromJson(WebRequest.getData(url), JsonObject.class);
            return json == null || json.has("error") ? null : json;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public boolean exists() {
        return guildData != null;
    }

    public String getName() {
        try {
            return guildData.get("name").getAsString();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public String getPrefix() {
        try {
            return guildData.get("prefix").getAsString();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public String getWithRankFormatting(String member) {
        JsonArray members = getMembers();
        Map<String, String> rankStars = new HashMap<>();
//        rankStars.put("OWNER", "\u2605\u2605\u2605\u2605\u2605");
//        rankStars.put("CHIEF", "\u2605\u2605\u2605\u2605");
//        rankStars.put("STRATEGIST", "\u2605\u2605\u2605");
//        rankStars.put("CAPTAIN", "\u2605\u2605");
//        rankStars.put("RECRUITER", "\u2605");
//        rankStars.put("RECRUIT", "");
        rankStars.put("OWNER", "*****");
        rankStars.put("CHIEF", "****");
        rankStars.put("STRATEGIST", "***");
        rankStars.put("CAPTAIN", "**");
        rankStars.put("RECRUITER", "*");
        rankStars.put("RECRUIT", "");
        for (JsonElement jsonElement : members) {
            JsonObject memberData = jsonElement.getAsJsonObject();
            if (memberData.get("name").getAsString().equals(member)) {
                return rankStars.getOrDefault(memberData.get("rank").getAsString().toUpperCase(), "") + memberData.get("name").getAsString();
            }
        }
        return member;
    }

    public JsonArray getMembers() {
        try {
            JsonArray guildMembers = new JsonArray();
            for (Map.Entry<String, JsonElement> rankMap : guildData.getAsJsonObject("members").entrySet()) {
                if (!rankMap.getValue().isJsonObject()) {
                    continue;
                }
                for (Map.Entry<String, JsonElement> member : rankMap.getValue().getAsJsonObject().entrySet()) {
                    JsonObject playerData = new JsonObject();
                    playerData.addProperty("name", member.getKey());
                    for (Map.Entry<String, JsonElement> memberStat : member.getValue().getAsJsonObject().entrySet()) {
                        playerData.add(memberStat.getKey(), memberStat.getValue());
                    }
                    // Set after the stats: the API's member entries carry their own "rank" (the account rank, e.g. "Player")
                    playerData.addProperty("rank", rankMap.getKey());
                    guildMembers.add(playerData);
                }
            }
            return guildMembers;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public String getTimeInGuild(String memberUsername) {
        JsonArray members = getMembers();
        for (JsonElement jsonElement : members) {
            JsonObject memberData = jsonElement.getAsJsonObject();
            if (memberData.get("name").getAsString().equals(memberUsername)) {
                Instant instant = Utils.parseTimestamp(memberData.get("joined").getAsString());
                return Utils.getReadableTime((int) (((System.currentTimeMillis() - instant.toEpochMilli()) / 60000)));
            }
        }
        return "0 minutes";
    }

}
