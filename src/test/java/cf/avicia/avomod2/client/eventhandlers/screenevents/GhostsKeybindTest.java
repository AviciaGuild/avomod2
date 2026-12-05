package cf.avicia.avomod2.client.eventhandlers.screenevents;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GhostsKeybindTest {
    @Test
    void readsGhostLimitFromWynncraftsReply() {
        // Text of the reply captured on 2026-12-05 after "/toggle ghosts all" (badge glyphs removed by WynnChat.clean).
        assertEquals("all", GhostsKeybind.parseGhostLimit("Your ghost limit was set to all."));
        assertEquals("none", GhostsKeybind.parseGhostLimit("Your ghost limit was set to NONE."));
        assertEquals("medium", GhostsKeybind.parseGhostLimit("Your ghost limit was set to MEDIUM."));
        assertNull(GhostsKeybind.parseGhostLimit("Albb_n: ghosts are cool"));
    }
}
