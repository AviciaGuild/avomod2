package cf.avicia.avomod2.inventoryoverlay.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WynnCurrencyTest {
    private static double calc(String text) {
        return InventoryOverlayUtils.eval(WynnCurrency.expand(text));
    }

    @Test
    void unitsAreExpanded() {
        assertEquals(64, calc("eb"));
        assertEquals(4096, calc("LE"));
        assertEquals(262144, calc("stx"));
        assertEquals(262144, calc("1 stack"));
        assertEquals(2 * 262144, calc("2stacks"));
        assertEquals(2 * 4096 + 32 * 64, calc("2le+32eb"));
        assertEquals(1.5 * 4096, calc("1.5le"));
        assertEquals(10 * 4096, calc("5le*2"));
    }

    @Test
    void spaceBetweenAmountsMeansPlus() {
        assertEquals(262144 + 2 * 4096 + 64, calc("1stx 2le 1eb"));
    }

    @Test
    void wordsContainingUnitsAreLeftAlone() {
        assertEquals("leather", WynnCurrency.expand("leather"));
        assertEquals("table", WynnCurrency.expand("table"));
        assertFalse(WynnCurrency.usesUnits("cosmic"));
        assertThrows(RuntimeException.class, () -> calc("leather"));
    }

    @Test
    void formatsLikeWynncraft() {
        assertEquals("1stx 2le 1eb", WynnCurrency.format(262144 + 2 * 4096 + 64));
        assertEquals("2le 32eb", WynnCurrency.format(2 * 4096 + 32 * 64));
        assertEquals("1le 5e", WynnCurrency.format(4101));
        assertEquals("0e", WynnCurrency.format(0));
    }
}
