package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.testutil.Fixtures;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import net.minecraft.network.chat.Component;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A real Warp tooltip (December 2026). Its meter levels were checked against the API roll ranges:
 * Walk Speed +234% is a perfect roll (level 35), Teleport Cost -167 sits at ~26% (level 8), etc.
 */
class RollSearchTest {
    private static List<Component> warp;

    @BeforeAll
    static void load() {
        Map<String, Component> lines = new TreeMap<>(Fixtures.load("/items/warp-tooltip-2026-12.jsonl"));
        warp = List.copyOf(lines.values());
    }

    private static boolean search(String term) {
        return RollSearch.matches(warp, RollSearch.parse(term).orElseThrow(() -> new AssertionError("not a roll term: " + term)));
    }

    private static OptionalInt level(String stat) {
        for (Component line : warp) {
            if (RollSearch.statName(line).filter(stat::equals).isPresent()) return RollSearch.meterLevel(line);
        }
        throw new AssertionError("no line for " + stat);
    }

    @Test
    void readsMeterLevels() {
        assertEquals(OptionalInt.of(35), level("Walk Speed"));
        assertEquals(OptionalInt.of(8), level("Teleport Cost"));
        assertEquals(OptionalInt.of(29), level("Exploding"));
        assertEquals(OptionalInt.of(7), level("Reflection"));
        // Fixed (unrolled) stats only have the dark gray background, no level.
        assertEquals(OptionalInt.empty(), level("Agility"));
    }

    @Test
    void comparisons() {
        assertTrue(search("walk speed=max"));
        assertTrue(search("Walk Speed>80%"));
        assertTrue(search("walk speed >= 100"));
        assertFalse(search("teleport cost>50%"));
        assertTrue(search("teleport cost<50%"));
        assertTrue(search("exploding>80%"));   // level 29 = ~89.4%
        assertFalse(search("exploding>90%"));
        assertFalse(search("reflection=max"));
    }

    @Test
    void rawAndPercentLinesOfTheSameStat() {
        // This Warp has Health Regen -187% (roll level 2, poor) and raw Health Regen -588 (level 35, perfect).
        assertTrue(search("health regen=max"));          // plain name: either line
        assertTrue(search("raw health regen=max"));      // the raw line is perfect
        assertTrue(search("health regen raw=max"));
        assertFalse(search("%health regen=max"));        // the percent line is not
        assertFalse(search("health regen%=max"));
        assertTrue(search("health regen%<20%"));
        assertFalse(search("raw health regen<20%"));
    }

    @Test
    void numberWithoutPercentComparesTheValue() {
        assertTrue(search("walk speed=234"));
        assertTrue(search("walk speed>200"));
        assertFalse(search("walk speed>234"));
        assertTrue(search("raw health regen=-588"));
        assertFalse(search("raw health regen=-187"));    // that value belongs to the percent line
        assertTrue(search("%health regen=-187"));
        assertTrue(search("teleport cost<-100"));        // -167
    }

    @Test
    void statMustExistAndHaveARoll() {
        assertFalse(search("mana steal>0%"));   // not on this item
        assertFalse(search("agility>0%"));      // fixed stat, no meter
    }

    @Test
    void parsing() {
        assertTrue(RollSearch.parse("walk speed>80%").isPresent());
        assertTrue(RollSearch.parse("walk speed = max").isPresent());
        assertTrue(RollSearch.parse("health regen<=10").isPresent());
        assertTrue(RollSearch.parse("raw health regen=-588").isPresent());
        assertEquals(RollSearch.LineKind.RAW, RollSearch.parse("raw health regen=max").orElseThrow().kind());
        assertEquals(RollSearch.LineKind.PERCENT, RollSearch.parse("%health regen=max").orElseThrow().kind());
        assertEquals(RollSearch.LineKind.PERCENT, RollSearch.parse("health regen% > 50%").orElseThrow().kind());
        assertFalse(RollSearch.parse("walk speed>80").orElseThrow().roll());
        assertTrue(RollSearch.parse("walk speed>80%").orElseThrow().roll());
        assertFalse(RollSearch.parse("warp").isPresent());
        assertFalse(RollSearch.parse("walk speed").isPresent());
        assertFalse(RollSearch.parse("walk speed>150%").isPresent());
        // Plain arithmetic like "2*3" (the search bar also evaluates expressions) is not a roll term.
        assertFalse(RollSearch.parse("2*3").isPresent());
    }

    private static boolean levelMatches(String term, int level) {
        return RollSearch.parse(term).orElseThrow().acceptsLevel(level);
    }

    @Test
    void levelsReadLikeWynntilsPercentages() {
        // Reported 2026-12-05: Wynntils showed 94.4% / 95.0% (meter level 31), and "> 90%" didn't match.
        assertTrue(levelMatches("mana regen>90%", 31));
        assertTrue(levelMatches("raw health regen>90%", 31));
        // Level 29 covers ~88.8-90.0%, level 30 ~91.1-93.8%.
        assertFalse(levelMatches("walk speed>90%", 29));
        assertTrue(levelMatches("walk speed>90%", 30));
        assertTrue(levelMatches("walk speed=95%", 31));
        assertFalse(levelMatches("walk speed=90%", 31));
        assertTrue(levelMatches("walk speed=max", 35));
        assertFalse(levelMatches("walk speed=max", 34));
        assertTrue(levelMatches("walk speed<10%", 1));
    }

    @Test
    void levelTableIsComplete() {
        assertEquals(36, RollSearch.LEVEL_PERCENT.length);
        for (int i = 1; i < RollSearch.LEVEL_PERCENT.length; i++) {
            assertTrue(RollSearch.LEVEL_PERCENT[i] > RollSearch.LEVEL_PERCENT[i - 1], "not increasing at level " + i);
        }
        assertEquals(100.0, RollSearch.LEVEL_PERCENT[35]);
    }
}
