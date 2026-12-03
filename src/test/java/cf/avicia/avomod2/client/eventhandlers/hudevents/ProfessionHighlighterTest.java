package cf.avicia.avomod2.client.eventhandlers.hudevents;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Ingredient and material tooltip text as Wynncraft sends it (December 2026), including the icon and spacing glyphs. */
class ProfessionHighlighterTest {
    private static final String VOIDSTONE_SAMPLE = String.join("\n",
            "󏀀voidstone sample󏀀",
            "",
            "󐀂96 crafting level",
            "󐀂can be used in recipes for",
            "󐀂󐀁󏿿 alchemism󐀄 󐀁󏿾 jeweling󐀅",
            "󐀈",
            "durability󏿗󐁲-72",
            "life steal󏿕󐀳+35/3s to +40/3s");

    private static final String DERNIC_INGOT = String.join("\n",
            "\udafc\udc00dernic ingot\udafc\udc00",
            "\udaff\udff0\ue031\udaff\udfcf\ue017\udb00\udc05dernic ingot",
            "\udb00\udc26\ue060\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue062\udaff\udfe9\ue000\ue000\ue000\udb00\udc02\udb00\udc01\ue060\udaff\udfff\ue03c\udaff\udfff\ue030\udaff\udfff\ue043\udaff\udfff\ue034\udaff\udfff\ue041\udaff\udfff\ue038\udaff\udfff\ue030\udaff\udfff\ue03b\udaff\udfff\ue062\udaff\udfd0\ue00c\ue000\ue013\ue004\ue011\ue008\ue000\ue00b\udb00\udc02",
            "\udb00\udc14\ue000",
            "\ue007\udaff\udfff \ue002\udaff\udffe mining level\udaff\udfb5\udb00\udc8b105",
            "\udb00\udc14\ue000",
            "\udb00\udc00feed to your mount to upgrade its",
            "\udb00\udc1btoughness and energy",
            "\udb00\udc4c",
            "\udb00\udc00can be used to purchase blocks in",
            "\udb00\udc03housing, or to craft \ue00a\udaff\udfff spears, \ue00a\udaff\udfff",
            "\udb00\udc05daggers, \ue009 boots, \ue009 leggings, \udb00\udc01\ue005\udaff\udfff",
            "\udb00\udc15helmets, & \udb00\udc01\ue005\udaff\udfff chestplates",
            "");

    private static final String DERNIC_GRAINS = String.join("\n",
            "\udafc\udc00dernic grains\udafc\udc00",
            "\udaff\udff0\ue031\udaff\udfcf\ue017\udb00\udc05dernic grains",
            "\udb00\udc26\ue060\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue062\udaff\udfe9\ue000\ue000\ue000\udb00\udc02\udb00\udc01\ue060\udaff\udfff\ue03c\udaff\udfff\ue030\udaff\udfff\ue043\udaff\udfff\ue034\udaff\udfff\ue041\udaff\udfff\ue038\udaff\udfff\ue030\udaff\udfff\ue03b\udaff\udfff\ue062\udaff\udfd0\ue00c\ue000\ue013\ue004\ue011\ue008\ue000\ue00b\udb00\udc02",
            "\udb00\udc16\ue000",
            "\ue007\udaff\udfff \ue000 farming level\udaff\udfad\udb00\udc8e105",
            "\udb00\udc16\ue000",
            "\udb00\udc01feed to your mount to upgrade its",
            "\udb00\udc25speed and altitude",
            "\udb00\udc4e",
            "\udb00\udc01can be used to purchase blocks in",
            "\udb00\udc00housing, or to craft \udb00\udc01\ue004\udaff\udfff potions & \ue006\udaff\udffe",
            "\udb00\udc44food",
            "");

    private static final String DERNIC_GEM = String.join("\n",
            "\udafc\udc00dernic gem\udafc\udc00",
            "\udaff\udff0\ue031\udaff\udfcf\ue017\udb00\udc05dernic gem",
            "\udb00\udc26\ue060\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue062\udaff\udfe9\ue000\ue000\ue000\udb00\udc02\udb00\udc01\ue060\udaff\udfff\ue03c\udaff\udfff\ue030\udaff\udfff\ue043\udaff\udfff\ue034\udaff\udfff\ue041\udaff\udfff\ue038\udaff\udfff\ue030\udaff\udfff\ue03b\udaff\udfff\ue062\udaff\udfd0\ue00c\ue000\ue013\ue004\ue011\ue008\ue000\ue00b\udb00\udc02",
            "\udb00\udc14\ue000",
            "\ue007\udaff\udfff \ue002\udaff\udffe mining level\udaff\udfb5\udb00\udc8b105",
            "\udb00\udc14\ue000",
            "\udb00\udc00feed to your mount to upgrade its",
            "\udb00\udc11training, speed and energy",
            "\udb00\udc4c",
            "\udb00\udc00can be used to purchase blocks in",
            "\udb00\udc07housing, or to craft \udb00\udc01\ue007\udaff\udffe rings, \udb00\udc01\ue007\udaff\udffe",
            "\udb00\udc15bracelets & \udb00\udc01\ue007\udaff\udffe necklaces",
            "");

    private static final String BORANGE_FLUFF = String.join("\n",
            "\udafc\udc00borange fluff\udafc\udc00",
            "\udaff\udff0\ue031\udaff\udfcf\ue034\udb00\udc05borange fluff",
            "\udb00\udc26\ue060\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue062\udaff\udfe9\ue000\ue000\ue000\udb00\udc02\udb00\udc01\ue060\udaff\udfff\ue038\udaff\udfff\ue03d\udaff\udfff\ue036\udaff\udfff\ue041\udaff\udfff\ue034\udaff\udfff\ue033\udaff\udfff\ue038\udaff\udfff\ue034\udaff\udfff\ue03d\udaff\udfff\ue043\udaff\udfff\ue062\udaff\udfc6\ue008\ue00d\ue006\ue011\ue004\ue003\ue008\ue004\ue00d\ue013\udb00\udc02",
            "",
            "\udb00\udc02100 crafting level",
            "\udb00\udc02can be used in recipes for",
            "\udb00\udc02\ue00a\udaff\udfff weaponsmithing\udb00\udc04 \ue00b\udaff\udffe woodworking\udb00\udc0b",
            "\udb00\udc02\udb00\udc01\ue005\udaff\udfff armouring\udb00\udc04 \ue009 tailoring\udb00\udc05",
            "\udb00\udc02\udb00\udc01\ue004\udaff\udfff alchemism\udb00\udc04 \udb00\udc01\ue007\udaff\udffe jeweling\udb00\udc05",
            "\udb00\udc02\ue008\udaff\udffe scribing\udb00\udc06 \ue006\udaff\udffe cooking\udb00\udc04",
            "\udb00\udc18\ue000",
            "\ue060\udaff\udfff\ue034\udaff\udfff\ue035\udaff\udfff\ue035\udaff\udfff\ue034\udaff\udfff\ue032\udaff\udfff\ue043\udaff\udfff\ue038\udaff\udfff\ue045\udaff\udfff\ue034\udaff\udfff\ue03d\udaff\udfff\ue034\udaff\udfff\ue042\udaff\udfff\ue042\udaff\udfff\ue062\udaff\udfb2\ue004\ue005\ue005\ue004\ue002\ue013\ue008\ue015\ue004\ue00d\ue004\ue012\ue012\udb00\udc02",
            "grants an effectiveness multiplier",
            "to nearby ingredients when used in",
            "a crafted item recipe",
            "\udb00\udc16\uf000",
            "\udb00\udc1a\udb00\udc07+15%\udb00\udc07\udb00\udc06\udb00\udc02+15%\udb00\udc06\udb00\udc06\udb00\udc02+15%\udb00\udc06",
            "\udb00\udc1a\udb00\udc07+15%\udb00\udc07\udb00\udc06\udb00\udc02+15%\udb00\udc06\udb00\udc06\udb00\udc02+15%\udb00\udc06",
            "\udb00\udc1a\udb00\udc07+15%\udb00\udc07\udb00\udc10\udb00\udc02\udb00\udc02\udb00\udc10\udb00\udc06\udb00\udc02+15%\udb00\udc06",
            "\udb00\udc1a\udb00\udc07+15%\udb00\udc07\udb00\udc06\udb00\udc02+15%\udb00\udc06\udb00\udc06\udb00\udc02+15%\udb00\udc06",
            "\udb00\udc1a\udb00\udc07+15%\udb00\udc07\udb00\udc06\udb00\udc02+15%\udb00\udc06\udb00\udc06\udb00\udc02+15%\udb00\udc06",
            "");

    private static final String DERNIC_PAPER = String.join("\n",
            "\udafc\udc00dernic paper\udafc\udc00",
            "\udaff\udff0\ue031\udaff\udfcf\ue017\udb00\udc05dernic paper",
            "\udb00\udc26\ue060\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue062\udaff\udfe9\ue000\ue000\ue000\udb00\udc02\udb00\udc01\ue060\udaff\udfff\ue03c\udaff\udfff\ue030\udaff\udfff\ue043\udaff\udfff\ue034\udaff\udfff\ue041\udaff\udfff\ue038\udaff\udfff\ue030\udaff\udfff\ue03b\udaff\udfff\ue062\udaff\udfd0\ue00c\ue000\ue013\ue004\ue011\ue008\ue000\ue00b\udb00\udc02",
            "\udb00\udc14\ue000",
            "\ue007\udaff\udfff \udb00\udc01\ue003\udaff\udfff woodcutting level\udaff\udf9b\udb00\udc8b105",
            "\udb00\udc14\ue000",
            "\udb00\udc00feed to your mount to upgrade its",
            "\udb00\udc24altitude and boost",
            "\udb00\udc4c",
            "\udb00\udc00can be used to purchase blocks in",
            "\udb00\udc02housing, or to craft \ue008\udaff\udffe scrolls, \udb00\udc01\ue005\udaff\udfff",
            "\udb00\udc15helmets, & \udb00\udc01\ue005\udaff\udfff chestplates",
            "");

    private static final String ROTTEN_FLESH = String.join("\n",
            "\udafc\udc00rotten flesh\udafc\udc00",
            "\udaff\udff0\ue031\udaff\udfcf\ue034\udb00\udc05rotten flesh",
            "\udb00\udc26\ue060\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue001\udaff\udfff\ue062\udaff\udfe9\ue000\ue000\ue000\udb00\udc02\udb00\udc01\ue060\udaff\udfff\ue038\udaff\udfff\ue03d\udaff\udfff\ue036\udaff\udfff\ue041\udaff\udfff\ue034\udaff\udfff\ue033\udaff\udfff\ue038\udaff\udfff\ue034\udaff\udfff\ue03d\udaff\udfff\ue043\udaff\udfff\ue062\udaff\udfc6\ue008\ue00d\ue006\ue011\ue004\ue003\ue008\ue004\ue00d\ue013\udb00\udc02",
            "",
            "\udb00\udc021 crafting level",
            "\udb00\udc02can be used in recipes for",
            "\udb00\udc02\ue00a\udaff\udfff weaponsmithing\udb00\udc04 \ue00b\udaff\udffe woodworking\udb00\udc0b",
            "\udb00\udc18\ue000",
            "durability\udaff\udfd7\udb00\udc92-17",
            "main attack damage\udaff\udfab\udb00\udc6c+2% to +4%",
            "");

    @Test
    void matchesListedProfessions() {
        assertTrue(ProfessionHighlighter.isUsedBy(VOIDSTONE_SAMPLE, "Alchemism"));
        assertTrue(ProfessionHighlighter.isUsedBy(VOIDSTONE_SAMPLE, "Jeweling"));
        assertFalse(ProfessionHighlighter.isUsedBy(VOIDSTONE_SAMPLE, "Scribing"));
    }

    @Test
    void ignoresNonIngredients() {
        // A crafted potion mentions a profession-like word elsewhere but has no "recipes for" line
        String potion = "heffpot\n3/3 charges\ncombat level 117\ncrafted by someone\ncooking";
        assertFalse(ProfessionHighlighter.isUsedBy(potion, "Cooking"));
        assertFalse(ProfessionHighlighter.isUsedBy("", "Cooking"));
        assertFalse(ProfessionHighlighter.isUsedBy("can be used in recipes for", "Cooking"));
    }

    @Test
    void readsProfessionListsWrappedOverSeveralLines() {
        // Borange Fluff lists all eight professions over four lines
        for (String profession : new String[]{"Weaponsmithing", "Woodworking", "Armouring", "Tailoring", "Alchemism", "Jeweling", "Scribing", "Cooking"}) {
            assertTrue(ProfessionHighlighter.isUsedBy(BORANGE_FLUFF, profession), profession);
        }
        assertTrue(ProfessionHighlighter.isUsedBy(ROTTEN_FLESH, "Woodworking"));
        assertFalse(ProfessionHighlighter.isUsedBy(ROTTEN_FLESH, "Cooking"));
    }

    @Test
    void materialsMatchByCraftedItemType() {
        // "craft Spears, Daggers, Boots, Leggings, Helmets, & Chestplates"
        assertTrue(ProfessionHighlighter.isUsedBy(DERNIC_INGOT, "Weaponsmithing"));
        assertTrue(ProfessionHighlighter.isUsedBy(DERNIC_INGOT, "Tailoring"));
        assertTrue(ProfessionHighlighter.isUsedBy(DERNIC_INGOT, "Armouring"));
        assertFalse(ProfessionHighlighter.isUsedBy(DERNIC_INGOT, "Jeweling"));
        assertFalse(ProfessionHighlighter.isUsedBy(DERNIC_INGOT, "Cooking"));
        // "craft Potions & Food"
        assertTrue(ProfessionHighlighter.isUsedBy(DERNIC_GRAINS, "Alchemism"));
        assertTrue(ProfessionHighlighter.isUsedBy(DERNIC_GRAINS, "Cooking"));
        assertFalse(ProfessionHighlighter.isUsedBy(DERNIC_GRAINS, "Scribing"));
        assertTrue(ProfessionHighlighter.isUsedBy(DERNIC_GEM, "Jeweling"));
        assertTrue(ProfessionHighlighter.isUsedBy(DERNIC_PAPER, "Scribing"));
        assertFalse(ProfessionHighlighter.isUsedBy(DERNIC_PAPER, "Weaponsmithing"));
    }
}
