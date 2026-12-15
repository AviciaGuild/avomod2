package cf.avicia.avomod2.client.eventhandlers.hudevents;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeasonRatingLeaderboardHelperTest {
    /** The guild hall leaderboard's text display, as captured with Fieldnotes in December 2026. */
    private static final String BOARD = "§d§lSeason 33 Leaderboard\n§7Season ended at §b§l12/13/2026\n\n"
            + "§6§l1§r§7 - §bEden§d (16,540,162 SR)\n"
            + "§62§r§7 - §bSequoia§d (12,726,866 SR)\n"
            + "§63§r§7 - §bPolish Hussars§d (10,250,552 SR)\n"
            + "§e4§r§7 - §bAvicia§d (8,875,547 SR)\n"
            + "§e5§r§7 - §bPotatoSigmas§d (8,638,570 SR)\n"
            + "§e6§r§7 - §bPaladins United§d (7,806,502 SR)\n"
            + "§f7§r§7 - §bTitans Valor§d (7,756,551 SR)\n"
            + "§f8§r§7 - §bEmpire of Sindria§d (7,608,772 SR)\n"
            + "§f9§r§7 - §bPavilion§d (7,022,803 SR)\n"
            + "§710§r§7 - §bNorthbound§d (4,542,755 SR)\n"
            + "\n§7§l«§r§e ⬟ §a§l»\n§eClick for Options";

    @Test
    void addsGapToNextGuildOnEachLine() {
        String[] lines = SeasonRatingLeaderboardHelper.addGaps(BOARD).split("\n", -1);
        assertEquals("§d§lSeason 33 Leaderboard", lines[0]);
        assertEquals("§6§l1§r§7 - §bEden§d (16,540,162 SR) §a(+3,813,296)", lines[3]);
        assertEquals("§e4§r§7 - §bAvicia§d (8,875,547 SR) §a(+236,977)", lines[6]);
        assertEquals("§f9§r§7 - §bPavilion§d (7,022,803 SR) §a(+2,480,048)", lines[11]);
        // Last place has nobody below it.
        assertEquals("§710§r§7 - §bNorthbound§d (4,542,755 SR)", lines[12]);
        assertEquals("§eClick for Options", lines[15]);
    }

    @Test
    void leavesOtherTextAlone() {
        String text = "§eClick for Options\n§7Some (12 SR) note";
        assertEquals(text, SeasonRatingLeaderboardHelper.addGaps(text));
    }
}
