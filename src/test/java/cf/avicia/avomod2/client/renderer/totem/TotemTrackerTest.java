package cf.avicia.avomod2.client.renderer.totem;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Texts as Wynncraft sent them in a recording of placing a Mob Totem (2026-12-06). */
class TotemTrackerTest {
    @Test
    void readsThePlacementMessage() {
        // The message wraps inside the coordinates.
        String chat = "Albin has placed a mob totem in Nomads' Refuge at -352,\n 67, -1765! Get your own mob totems by buying a rank at \n wynncraft.com/store";
        TotemTracker.Placed placed = TotemTracker.parsePlacedMessage(chat, 1000);
        assertNotNull(placed);
        assertEquals("Albin", placed.owner());
        assertEquals(-352, placed.x());
        assertEquals(67, placed.y());
        assertEquals(-1765, placed.z());
        assertEquals(1000 + 5 * 60 * 1000, placed.expiresAtMillis());
    }

    @Test
    void readsTheCountdownLabel() {
        // The label floats one block above the totem block.
        TotemTracker.Placed placed = TotemTracker.parseLabel("Albin's Mob Totem\n 2m 27s", -351.5, 68.0, -1764.5, 0);
        assertNotNull(placed);
        assertEquals("Albin", placed.owner());
        assertEquals(-352, placed.x());
        assertEquals(67, placed.y());
        assertEquals(-1765, placed.z());
        assertEquals((2 * 60 + 27) * 1000, placed.expiresAtMillis());
        assertEquals(9000, TotemTracker.parseLabel("Albb_n's Mob Totem\n 9s", 0, 1, 0, 0).expiresAtMillis());
    }

    @Test
    void ignoresOtherTotemsAndText() {
        assertNull(TotemTracker.parseLabel("Albin's Totem\n 29s", 0, 0, 0, 0));      // Shaman spell
        assertNull(TotemTracker.parseLabel("Albin's Gathering Totem\n 4m 59s", 0, 0, 0, 0));
        assertNull(TotemTracker.parsePlacedMessage("You are inside of Albin's mob totem. Get your own mob totems", 0));
    }
}
