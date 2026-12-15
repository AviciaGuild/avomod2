package cf.avicia.avomod2.webrequests.wynnapi;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;


/** Synthetic v3 player API responses (no real player data). */
class PlayerStatsTest {
    private static PlayerStats of(String json) {
        return new PlayerStats(JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void unknownPlayer() {
        PlayerStats p = of("{\"error\": \"NotFound\", \"detail\": \"No player found with that username. [WAPI4]\", \"code\": 404, \"identifier\": \"WAPI4\"}");
        assertNull(p.getUsername());
        assertFalse(p.isOnline());
        assertNull(p.getServer());
        assertNull(p.getTimeSinceLastJoin());
        assertNull(p.getGuildName());
    }

    @Test
    void failedRequest() {
        PlayerStats p = new PlayerStats((JsonObject) null);
        assertNull(p.getUsername());
        assertFalse(p.isOnline());
    }

    @Test
    void offlineWithoutGuild() {
        PlayerStats p = of("{\"username\": \"TestPlayer\", \"online\": false, \"server\": null, \"guild\": null, \"lastJoin\": \"2026-12-01T12:00:00.000Z\"}");
        assertEquals("TestPlayer", p.getUsername());
        assertFalse(p.isOnline());
        assertNull(p.getServer());
        assertNotNull(p.getTimeSinceLastJoin());
        assertNull(p.getGuildName());
        assertNull(p.getGuildRank());
    }

    @Test
    void onlineInGuild() {
        PlayerStats p = of("{\"username\": \"TestPlayer\", \"online\": true, \"server\": \"EU1\", \"guild\": {\"name\": \"Test Guild\", \"prefix\": \"TST\", \"rank\": \"CHIEF\"}}");
        assertTrue(p.isOnline());
        assertEquals("EU1", p.getServer());
        assertEquals("Test Guild", p.getGuildName());
        assertEquals("TST", p.getGuildTag());
        assertEquals("CHIEF", p.getGuildRank());
    }
}
