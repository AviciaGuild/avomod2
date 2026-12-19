package cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Cast sequences from real Fieldnotes captures (December 2026, a mage with Warp's -251 Teleport Cost). */
class SpellCostModelTest {
    private final SpellCostModel model = new SpellCostModel();
    private long now = 1_000_000;

    /** Casts a spell after {@code gapMs}, checking the model predicted the cost Wynncraft then showed. */
    private void cast(String spell, int shownCost, long gapMs) {
        now += gapMs;
        SpellCostModel.Prediction p = model.predict(spell, now);
        if (p != null && !p.upperBound()) assertEquals(shownCost, p.cost(), spell + " at " + now);
        model.onCast(spell, shownCost, now);
    }

    @Test
    void sameSpellAddsFivePerCastAfterTheSecond() {
        // live-2026-12-19_10-54-37: Meteor 16, 16, 21, 26, 31, 36, then 41
        int[] shown = {16, 16, 21, 26, 31, 36};
        for (int cost : shown) cast("Meteor", cost, 550);
        assertEquals(25, model.surcharge(now));
        assertEquals(new SpellCostModel.Prediction(41, false), model.predict("Meteor", now));
    }

    @Test
    void switchingPaysTheSurchargeThenStartsOver() {
        cast("Meteor", 16, 0);
        cast("Meteor", 16, 560);
        cast("Meteor", 21, 580);
        cast("Heal", 28, 600);     // 18 + 10
        cast("Meteor", 16, 1660);  // streak of 1 Heal: no surcharge
        cast("Heal", 18, 1000);
        // Ice Snake x5, then Meteor pays +20
        cast("Ice Snake", 4, 700);
        cast("Ice Snake", 4, 740);
        cast("Ice Snake", 9, 740);
        cast("Ice Snake", 14, 760);
        cast("Ice Snake", 19, 680);
        cast("Meteor", 36, 600);
        assertEquals("Meteor", model.streakSpell(now));
        assertEquals(1, model.streakLength(now));
        assertEquals(0, model.surcharge(now));
    }

    @Test
    void resetsThreeSecondsAfterTheLastCast() {
        // live-2026-12-19_10-45-04: no reset after 2.99 s, reset after 3.04 s
        cast("Teleport", 1, 0);
        for (int i = 0; i < 49; i++) cast("Teleport", 1, 380);
        cast("Teleport", 4, 350);
        cast("Teleport", 9, 400);
        assertEquals(new SpellCostModel.Prediction(14, false), model.predict("Teleport", now));
        cast("Teleport", 14, 2990);
        cast("Teleport", 1, 3040);
        assertEquals(0, model.surcharge(now));
        assertEquals(1, model.streakLength(now));
    }

    @Test
    void clampedCostOnlyGivesAnUpperBound() {
        cast("Teleport", 1, 0);
        cast("Teleport", 1, 400);
        cast("Teleport", 1, 400);
        // Costs 1 with a +5 surcharge, so its own cost is at most -4: the next (+10) costs at most 6
        assertEquals(new SpellCostModel.Prediction(6, true), model.predict("Teleport", now + 100));
        // After a reset it would cost 1 for sure
        assertEquals(new SpellCostModel.Prediction(1, false), model.predict("Teleport", now + 5000));
    }

    @Test
    void costsAreLearnedPerProfile() {
        model.setProfile("Warp");
        cast("Teleport", 1, 0);
        model.setProfile("Lament");
        assertNull(model.predict("Teleport", now));
        model.setProfile("Warp");
        assertNotNull(model.predict("Teleport", now));
    }

    @Test
    void savedCostsAreUnconfirmedUntilCastAndCorrectedByTheFirstCast() {
        model.setProfile("Warp");
        cast("Meteor", 16, 0);
        SpellCostModel next = new SpellCostModel();
        next.loadCosts(model.saveCosts());
        next.setProfile("Warp");
        assertEquals(new SpellCostModel.Prediction(16, false, false), next.predict("Meteor", now + 5000));

        // Gear changed while playing without the mod: the first cast replaces the saved cost
        next.onCast("Meteor", 20, now + 5000);
        assertEquals(new SpellCostModel.Prediction(20, false, true), next.predict("Meteor", now + 10000));
        assertTrue(next.takeChanged());
        assertFalse(next.takeChanged());
    }

    @Test
    void shamanUprootStreak() {
        // buffer-2026-12-19_11-42-36: 19, 19, 24, then reset after 3.6 s
        cast("Uproot", 19, 0);
        cast("Uproot", 19, 2100);
        cast("Uproot", 24, 2160);
        cast("Uproot", 19, 3600);
        cast("Uproot", 19, 2020);
    }

    @Test
    void archerCombosAreMirrored() {
        assertEquals("RRR", WynnClass.MAGE.combo(1));
        assertEquals("LRL", WynnClass.ARCHER.combo(0));
        assertEquals("LLR", WynnClass.ARCHER.combo(3));
    }
}
