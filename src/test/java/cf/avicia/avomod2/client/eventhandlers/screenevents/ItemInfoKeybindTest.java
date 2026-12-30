package cf.avicia.avomod2.client.eventhandlers.screenevents;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemInfoKeybindTest {
    @Test
    void cleansWynncraftItemNames() {
        // Item names as Wynncraft sends them (December 2026 snapshots): wrapped in custom-font spacing glyphs.
        assertEquals("Warp", ItemInfoKeybind.cleanName("󏀀Shiny Warp󏀀"));
        assertEquals("Grimtrap", ItemInfoKeybind.cleanName("󏀀Grimtrap󏀀"));
        assertEquals("Retinal Membrane", ItemInfoKeybind.cleanName("Retinal Membrane [✫✫✫]"));
        assertEquals("Copper Ingot", ItemInfoKeybind.cleanName("§fCopper Ingot§6 [§e✫§8✫✫§6]"));
        assertEquals("Warlock's Tome of Allegiance", ItemInfoKeybind.cleanName("Warlock's Tome of Allegiance"));
        assertEquals("Blooming Tome of Defensive Mastery I֎", ItemInfoKeybind.cleanName("§bBlooming Tome of Defensive Mastery I§6֎"));
    }
}
