package cf.avicia.avomod2.itemtally;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TallyRecorderTest {
    private static final String MAGE = "aaaaaaa1", ARCHER = "bbbbbbb2";
    private long now = 1_000_000;
    private int opening = 0;
    private TallyRecorder recorder = new TallyRecorder(new Tally(), now);

    private TallyRecorder.Capture capture(String id, List<SeenStack> inventory, Menus.Menu menu, String position, int tradeSlot) {
        now += 1000;
        return new TallyRecorder.Capture(id, inventory, menu == null ? null : MenuKind.of(menu.title()), opening, position, tradeSlot, menu == null ? null : menu.stacks(), now);
    }

    private void inventory(String id, SeenStack... stacks) {
        recorder.capture(capture(id, List.of(stacks), null, null, -1));
    }

    private void open(String id, Menus.Menu menu, SeenStack... inventory) {
        opening++;
        see(id, menu, inventory);
    }

    /** The open menu changed. */
    private void see(String id, Menus.Menu menu, SeenStack... inventory) {
        assertNotNull(MenuKind.of(menu.title()));
        recorder.capture(capture(id, List.of(inventory), menu, null, -1));
    }

    private TallyView view() {
        return new TallyView(recorder.tally, true);
    }

    private long all(String name) {
        TallyView.Owned owned = view().get(name);
        return owned == null ? 0 : owned.all();
    }

    private String doubt(String name) {
        return view().get(name).holdings.getFirst().doubt();
    }

    private static SeenStack next(int page) {
        return Menus.item(52, "Page " + page + " >>>>>", 1);
    }

    private static SeenStack previous(int page) {
        return Menus.item(51, "Page " + page + " <<<<<", 1);
    }

    @Test
    void recognisesEveryCapturedMenu() {
        Map.of("character_bank", MenuKind.CHARACTER_BANK, "account_bank", MenuKind.ACCOUNT_BANK, "bookshelf", MenuKind.BOOKSHELF, "misc_bucket", MenuKind.MISC_BUCKET,
                "pouch", MenuKind.POUCH, "trades", MenuKind.TRADES, "stand", MenuKind.BUILD_STAND, "pedestal_b", MenuKind.PEDESTAL, "class_menu", MenuKind.CLASS_MENU,
                "backups", MenuKind.BACKUPS).forEach((name, kind) -> assertEquals(kind, MenuKind.of(Menus.get(name).title()), name));
        assertEquals(MenuKind.SELL, MenuKind.of(Menus.get("sell").title()));
        assertEquals(MenuKind.TRADE_DETAILS, MenuKind.of(Menus.get("details").title()));
        assertEquals(MenuKind.TOMES, MenuKind.of(Menus.get("tomes").title()));
        assertNull(MenuKind.of("Chest"));
    }

    @Test
    void readsStorages() {
        open(MAGE, Menus.get("character_bank"));
        open(MAGE, Menus.get("account_bank"));
        open(MAGE, Menus.get("misc_bucket"));
        open(MAGE, Menus.get("bookshelf"));
        open(MAGE, Menus.get("tomes"));
        assertEquals(12, all("Packed Crafter Bag"), "charges are left out of the name");
        assertEquals(4, view().get("Unidentified Boots (Mythic)").holdings.size());
        assertEquals(48, all("Glacial Anomaly"));
        assertEquals(5, all("Syndicate's Tome of Hospitality I֎"), "4 on the shelf and 1 equipped");
        assertEquals(1, all("Syndicate's Tome of Hospitality I֎֎"), "another item");
        assertEquals(0, all("Quick Actions"));
        assertEquals("aaaaaaa1.character_bank.1", view().get("Dernic Axe T12").holdings.getFirst().section().id());
        assertTrue(recorder.tally.pageCounts.isEmpty(), "there are more pages");
    }

    /** Held for this many minutes, reported every minute like in the game. */
    private String hold(String weapon, int minutes) {
        for (int i = 0; i < minutes; i++) recorder.played(MAGE, 60, Map.of(weapon, 60L), "Mage", now);
        return recorder.tally.character(MAGE).mainWeapon();
    }

    @Test
    void mainWeaponFollowsWhatIsUsedLately() {
        assertEquals("Warp", hold("Warp", 365 * 60), "an hour a day for a year");
        assertEquals("Warp", hold("Fatal", 5 * 60));
        assertEquals("Fatal", hold("Fatal", 60), "after 6 hours");
        for (int i = 0; i < 50; i++) {
            assertEquals("Fatal", hold("Warp", 10), "no flipping between two that are used in turns");
            assertEquals("Fatal", hold("Fatal", 10));
        }
        Tally loaded = new Tally();
        loaded.indexFromJson(recorder.tally.indexToJson());
        assertEquals("Fatal", loaded.character(MAGE).mainWeapon());
        assertEquals(recorder.tally.character(MAGE).weaponSeconds, loaded.character(MAGE).weaponSeconds);

        com.google.gson.JsonObject old = recorder.tally.indexToJson();
        com.google.gson.JsonObject mage = old.getAsJsonArray("classes").get(0).getAsJsonObject();
        mage.remove("mainWeapon");
        mage.add("weapons", com.google.gson.JsonParser.parseString("{\"Warp\": 868, \"Lament\": 1212}"));
        Tally fromOld = new Tally();
        fromOld.indexFromJson(old);
        assertEquals("Lament", fromOld.character(MAGE).mainWeapon(), "saved before the main weapon was");
    }

    @Test
    void saysWhenAnotherClassIsNeeded() {
        open(MAGE, Menus.get("character_bank"));
        open(MAGE, Menus.get("account_bank"));
        Section own = view().get("Dernic Axe T12").holdings.getFirst().section();
        String location = view().location(own);
        assertEquals(location, ItemFinder.directions(view(), own, MAGE));
        assertEquals("switch with /class to " + location, ItemFinder.directions(view(), own, ARCHER));
        assertEquals(location, ItemFinder.directions(view(), own, null), "the current class isn't known yet");
        Section shared = view().sections.stream().filter(s -> s.kind() == StorageKind.ACCOUNT_BANK).findFirst().orElseThrow();
        assertEquals("Account bank, page 1", ItemFinder.directions(view(), shared, ARCHER));
        recorder.tally.character(MAGE).state = CharacterInfo.State.DELETED;
        assertEquals(view().location(own), ItemFinder.directions(view(), own, ARCHER), "a deleted class can't be joined");
    }

    @Test
    void knowsWhichPageIsTheLastUnlockedOne() {
        open(MAGE, Menus.get("locked_page"));
        assertEquals(1, view().pageCounts.get("aaaaaaa1.character_bank"));
        open(MAGE, Menus.get("character_bank"));
        assertNull(view().pageCounts.get("aaaaaaa1.character_bank"), "page 2 was bought");
        open(MAGE, Menus.get("character_bank").with(51, previous(1)).with(52, Menus.item(52, "Page 3 >>>>>", 1, "Purchase the page", "to unlock it")));
        assertEquals(2, view().pageCounts.get("aaaaaaa1.character_bank"));
        open(MAGE, Menus.get("character_bank"));
        assertEquals(2, view().pageCounts.get("aaaaaaa1.character_bank"), "going back to page 1 changes nothing");
    }

    @Test
    void readsThePouchFromItsTooltipAndFromInside() {
        SeenStack pouch = Menus.get("stats").at(13);
        inventory(MAGE, pouch);
        assertEquals(43, all("Lost Spirit"));
        open(MAGE, Menus.get("pouch").with(1, Menus.item(1, "Lost Spirit", 50)), pouch);
        assertEquals(50, all("Lost Spirit"));
        inventory(MAGE, pouch);
        assertEquals(50, all("Lost Spirit"), "the tooltip hasn't caught up yet");
        inventory(MAGE, Menus.item(13, "Ingredient Pouch", 1, "51 x Lost Spirit"));
        assertEquals(51, all("Lost Spirit"));
        assertNotNull(view().get("Lost Spirit").appearance(), "still looks like it did inside");
        assertEquals(0, all("Calmed Thunder"));
    }

    @Test
    void readsAnUltimateIronman() {
        recorder.capture(capture(ARCHER, Menus.get("ultimate_ironman").stacks(), null, null, -1));
        assertTrue(recorder.tally.character(ARCHER).ultimateIronman);
        assertEquals("6 on an ironman", view().get("Emerald").countText());
        assertNull(view().get("Helmet Slot"));
        inventory(MAGE, Menus.item(20, "Emerald", 10));
        assertEquals("10 + 6 on an ironman", view().get("Emerald").countText());
    }

    @Test
    void countsEmeraldsInAPouch() {
        inventory(MAGE, Menus.item(20, "Emerald Pouch [Tier 9]", 1, "60,011² (14¼² 41²½ 43²)"));
        assertEquals(14, all("Liquid Emerald"));
        assertEquals(41, all("Emerald Block"));
        assertEquals(43, all("Emerald"));
    }

    @Test
    void collectsTooltipPages() {
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), null, null, -1));
        ItemData warp = view().get("Warp").appearance();
        assertTrue(warp.hasPage(0) && !warp.hasPage(1) && !warp.hasPage(2));
        recorder.capture(capture(MAGE, Menus.get("powders").stacks(), null, null, -1));
        recorder.capture(capture(MAGE, Menus.get("lore").stacks(), null, null, -1));
        warp = view().get("Warp").appearance();
        assertTrue(warp.hasPage(0) && warp.hasPage(1) && warp.hasPage(2));
        assertTrue(warp.text.contains("reflection") && warp.text.contains("wind prison") && warp.text.contains("notorious"));

        // Into the bank, while its lore is showing: it's still the same item.
        SeenStack moved = Menus.get("lore").at(36);
        open(MAGE, Menus.get("account_bank").with(9, moved), Menus.get("lore").without(36).stacks().toArray(SeenStack[]::new));
        TallyView.Holding inBank = view().get("Warp").holdings.getFirst();
        assertEquals(1, all("Warp"));
        assertEquals("Account bank, page 1", inBank.location());
        assertTrue(inBank.item().data().hasPage(0));
    }

    @Test
    void neverInventsPagesForAnotherCopy() {
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), null, null, -1));
        // Another Warp turns up on the lore page while the first one stays.
        List<SeenStack> two = new ArrayList<>(Menus.get("stats").stacks());
        SeenStack lore = Menus.get("lore").at(36);
        two.add(new SeenStack(30, 1, lore.json()));
        recorder.capture(capture(MAGE, two, null, null, -1));
        TallyItem second = view().get("Warp").holdings.stream().map(TallyView.Holding::item).filter(i -> i.slot() == 30).findFirst().orElseThrow();
        assertFalse(second.data().hasPage(0));
    }

    @Test
    void noticesADifferentInventoryWhenJoining() {
        open(MAGE, Menus.get("account_bank"));
        inventory(MAGE, Menus.item(20, "Corkian Insulator", 2));
        recorder.joined(now += 1000);
        inventory(MAGE, Menus.item(20, "Corkian Insulator", 2));
        assertNull(doubt("Unidentified Boots (Mythic)"), "nothing changed");
        recorder.joined(now += 1000);
        inventory(MAGE, Menus.item(20, "Corkian Insulator", 5));
        assertNotNull(doubt("Unidentified Boots (Mythic)"));
        assertNull(doubt("Corkian Insulator"), "was just seen");
        open(MAGE, Menus.get("account_bank"), Menus.item(20, "Corkian Insulator", 5));
        assertNull(doubt("Unidentified Boots (Mythic)"), "seen again");
    }

    @Test
    void noticesABankChangedElsewhere() {
        open(MAGE, Menus.get("account_bank"));
        open(MAGE, Menus.get("bookshelf"));
        open(MAGE, Menus.get("account_bank").without(3));
        assertNull(doubt("Syndicate's Tome of Safety I֎"), "changed during this session: something the mod doesn't understand, but not another PC");
        recorder.joined(now += 1000);
        open(MAGE, Menus.get("account_bank").without(4));
        assertNotNull(doubt("Syndicate's Tome of Safety I֎"));
        assertNull(doubt("Unidentified Bow (Mythic)"));
    }

    @Test
    void readsTrades() {
        open(MAGE, Menus.get("trades"));
        assertEquals(9, all("Terracotta Chunk"));
        assertEquals(2588, all("Dernic Ingot"), "18 are sold");
        assertEquals(845, all("Ominous Pearl"), "bought, not collected");
        assertEquals("Selling for 621² each", view().get("Terracotta Chunk").holdings.getFirst().item().note());
        assertNull(view().get("Available Slot"));
        assertFalse(view().get("Dernic Ingot").appearance().hasTooltip());
    }

    @Test
    void aSellOrderThatTakesFromTheBank() {
        String key = "Eldritch Outlook Key";
        Menus.Menu bank = Menus.get("account_bank").with(7, Menus.item(7, key, 64)).with(8, Menus.item(8, key, 6));
        open(MAGE, bank, Menus.item(20, key, 1));
        assertEquals(71, all(key));
        opening++;
        Menus.Menu sell = Menus.get("sell_stack");
        recorder.clicked(capture(MAGE, null, sell, null, -1), 34, 0, 36);
        String message = "Only 1 items were in your inventory so 63 items have been taken from your Account Bank";
        assertTrue(TallyRecorder.isBankMessage(message));
        recorder.chat(message, now += 100);
        inventory(MAGE);
        opening++;
        recorder.capture(capture(MAGE, List.of(), Menus.get("details").with(21, Menus.item(21, key, 64)).with(28, Menus.item(28, key, 1)), null, -1));
        recorder.finishTrades(MAGE, now += 2000);
        assertEquals(71, all(key), "64 in the trade, 7 left in the bank");
        assertEquals(Map.of("Account bank", -63L), view().get(key).adjustments);
        open(MAGE, bank.without(7).with(8, Menus.item(8, key, 7)));
        assertEquals(71, all(key));
        assertTrue(view().get(key).adjustments.isEmpty());
        assertNull(doubt("Unidentified Boots (Mythic)"), "the change was explained");
    }

    @Test
    void aWithdrawalWithAFullInventory() {
        open(MAGE, Menus.get("account_bank"));
        open(MAGE, Menus.get("trades"));
        opening++;
        Menus.Menu details = Menus.get("details").with(21, Menus.item(21, "Ominous Pearl", 64)).with(28, Menus.item(28, "Ominous Pearl", 1))
                .with(34, Menus.item(34, "... and more", 1, "- 700x Ominous Pearl", "- 81x Ominous Pearl"));
        recorder.capture(capture(MAGE, List.of(), details, null, 14));
        assertEquals(845, all("Ominous Pearl"));
        recorder.clicked(capture(MAGE, null, details, null, 14), 52, 0, 36);
        recorder.chat("Some of the withdrawn items were deposited into your Account Bank", now += 100);
        inventory(MAGE, Menus.item(20, "Ominous Pearl", 45));
        open(MAGE, Menus.get("trades").without(14), Menus.item(20, "Ominous Pearl", 45));
        recorder.finishTrades(MAGE, now += 2000);
        open(MAGE, Menus.get("account_bank").with(9, Menus.item(9, "Ominous Pearl", 800)), Menus.item(20, "Ominous Pearl", 45));
        assertEquals(845, all("Ominous Pearl"));
        assertNull(doubt("Unidentified Boots (Mythic)"));
    }

    @Test
    void anOrderOfManyStacks() {
        opening++;
        recorder.capture(capture(MAGE, List.of(), Menus.get("details_8000"), null, 12));
        assertEquals(8000, all("Hemp String ★"), "without having seen the list");
        open(MAGE, Menus.get("trades"));
        opening++;
        recorder.capture(capture(MAGE, List.of(), Menus.get("details_8000"), null, 12));
        assertEquals(8000, all("Hemp String ★"));
        assertTrue(view().get("Hemp String ★").holdings.getFirst().item().note().startsWith("Expired"));
        assertTrue(view().get("Hemp String ★").appearance().hasTooltip());
    }

    @Test
    void anOrderThatHasPartlySold() {
        open(MAGE, Menus.get("trades"));
        for (int i = 0; i < 2; i++) { // looking twice changes nothing
            opening++;
            recorder.capture(capture(MAGE, List.of(), Menus.get("details_sold"), null, 11));
            assertEquals(2588, all("Dernic Ingot ★"));
            assertEquals(16, all("Emerald Block"));
            assertEquals(56, all("Emerald"));
            assertEquals("From the trade of Dernic Ingot ★, not collected", view().get("Emerald").holdings.getFirst().item().note());
            assertEquals("Expired, not collected for 63² each", view().get("Dernic Ingot ★").holdings.getFirst().item().note());
        }
        open(MAGE, Menus.get("trades"));
        assertEquals(2588, all("Dernic Ingot ★"));
        assertEquals(16, all("Emerald Block"), "still in there, though the list doesn't show it");
        open(MAGE, Menus.get("trades").without(11));
        assertEquals(0, all("Dernic Ingot ★"));
        assertEquals(0, all("Emerald Block"), "collected");
    }

    @Test
    void tellsMaterialTiersApart() {
        open(MAGE, Menus.get("trades"));
        assertEquals(2588, all("Dernic Ingot"), "the list doesn't show the tier");
        opening++;
        recorder.capture(capture(MAGE, List.of(), Menus.get("details_sold"), null, 11));
        assertEquals(2588, all("Dernic Ingot ★"), "the '... and more' part too");
        assertEquals(0, all("Dernic Ingot"));
        open(MAGE, Menus.get("trades"));
        assertEquals(2588, all("Dernic Ingot ★"), "remembered");
        assertEquals(16, all("Emerald Block"));
        assertEquals("Dernic Ingot", WynnText.withoutVariant("Dernic Ingot ★★★"));
        assertEquals("", WynnText.variant("Lost Spirit", "minecraft:potion", List.of("profession_ingredient", "profession_tier_3"), List.of()), "ingredients have different names already");
    }

    @Test
    void tellsRaritiesOfBoxesApart() {
        inventory(MAGE);
        open(MAGE, Menus.get("account_bank"));
        assertEquals(4, all("Unidentified Boots (Mythic)"));
        assertEquals("Unidentified Boots", WynnText.withoutVariant("Unidentified Boots (Mythic)"));
        assertEquals(" (Fabled)", WynnText.variant("Unidentified Boots", "minecraft:potion", List.of("item_tier_fabled", "locked"), List.of()));
        assertEquals("", WynnText.variant("Warp", "minecraft:potion", List.of("item_tier_mythic"), List.of()));
    }

    @Test
    void tellsItemsWithTheSameNameApart() {
        assertEquals("Blooming Tome of Defensive Mastery I֎", WynnText.itemName("§bBlooming Tome of Defensive Mastery I֎"));
        assertEquals("Sunstar (Shiny)", WynnText.itemName("Shiny Sunstar"));
        assertEquals("Shiny Gravel", WynnText.itemName("Shiny Gravel"));
        assertEquals(" (Leggings)", WynnText.variant("clysm", "minecraft:leather_leggings", List.of("item_tier_crafted"), List.of()));
        open(MAGE, new Menus.Menu(Menus.get("account_bank").title(), List.of(
                Menus.item(0, "Potion of Mana", 1, "Effect:", "- Mana: 160 ✺", "✔ Combat Lv. Min: 100"),
                Menus.item(1, "Potion of Mana", 2, "Effect:", "- Mana: 140 ✺", "✔ Combat Lv. Min: 80"),
                Menus.item(2, "Emblem of the Heroes", 1, "Thank you for participating in", "the 2023 Festival of the Heroes!"),
                Menus.item(3, "Spirit Fireworks", 1, "Unique Item", "Festival of the Spirits 2021"),
                Menus.item(4, "Spirit Fireworks", 1, "Unique Item", "Festival of the Spirits"),
                Menus.item(5, "Haunted Mask [2024]", 1, "Festival of the Spirits 2024"),
                Menus.item(6, "Shiny Sunstar", 1), Menus.item(7, "Sunstar", 1), previous(1))));
        assertEquals(List.of("Potion of Mana (Lv. 80)", "Potion of Mana (Lv. 100)"), view().variants("Potion of Mana").stream().map(o -> o.name).toList());
        assertEquals(1, all("Emblem of the Heroes (2023)"));
        assertEquals(1, all("Spirit Fireworks (2021)"));
        assertEquals(1, all("Spirit Fireworks"));
        assertEquals(1, all("Haunted Mask [2024]"));
        assertEquals(2, view().variants("Sunstar").size());
        assertEquals(1, view().variants("Sunstar (Shiny)").size());
    }

    @Test
    void saysWhichPagesWereSkipped() {
        assertEquals("Not seen: 3-4 and any after 5", TallyOverviewScreen.unseenPages(List.of(1, 2, 5), 0));
        assertEquals("Not seen: 2-7", TallyOverviewScreen.unseenPages(List.of(1, 8), 8));
        assertEquals("Not seen: any after 2", TallyOverviewScreen.unseenPages(List.of(1, 2), 0));
    }

    @Test
    void quickStashToAnotherPage() {
        Menus.Menu first = Menus.get("account_bank"), second = new Menus.Menu(first.title(), List.of(Menus.item(0, "Corkian Insulator", 3), previous(1)));
        open(MAGE, first, Menus.item(20, "Corkian Insulator", 2));
        see(MAGE, second, Menus.item(20, "Corkian Insulator", 2));
        assertEquals(2, recorder.tally.pageCounts.get("account_bank"));
        see(MAGE, first, Menus.item(20, "Corkian Insulator", 2));
        recorder.clicked(capture(MAGE, null, first, null, -1), 46, 0, 36);
        see(MAGE, first);
        assertEquals(5, all("Corkian Insulator"));
        see(MAGE, new Menus.Menu(first.title(), List.of(Menus.item(0, "Corkian Insulator", 5), previous(1))));
        assertEquals(5, all("Corkian Insulator"));
        assertTrue(recorder.tally.changes.isEmpty());
    }

    @Test
    void standsAndPedestals() {
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), null, null, -1));
        opening++;
        recorder.capture(capture(MAGE, null, Menus.get("stand2"), "1_2_3", -1));
        assertEquals(2, all("Warp"));
        assertEquals(1, all("Moontower"));
        opening++;
        recorder.capture(capture(MAGE, null, Menus.get("pedestal_b"), "4_5_6", -1));
        assertEquals(1, all("Unidentified Dagger (Rare)"));
        opening++;
        recorder.capture(capture(MAGE, null, Menus.get("pedestal_a"), "4_5_6", -1));
        assertEquals(0, all("Unidentified Dagger (Rare)"));
        opening++;
        recorder.capture(capture(MAGE, null, Menus.get("stand_empty"), "1_2_3", -1));
        assertEquals(1, all("Warp"));
    }

    @Test
    void placingABuildRemembersItsRolls() {
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), null, null, -1));
        opening++;
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), Menus.get("stand_empty"), "1_2_3", -1));
        recorder.clicked(capture(MAGE, null, Menus.get("stand_empty"), "1_2_3", -1), 12, 0, 36);
        recorder.capture(capture(MAGE, Menus.get("stats").stacks().stream().filter(s -> s.slot >= 37).toList(), Menus.get("stand2"), "1_2_3", -1));
        assertEquals(1, all("Warp"));
        assertTrue(view().get("Warp").appearance().hasPage(0));
        assertNull(view().get("Warp").holdings.getFirst().doubt());
    }

    @Test
    void readsTheClassMenu() {
        Menus.Menu menu = Menus.get("class_menu");
        open(null, menu);
        assertEquals(15, view().unknownClasses.size());
        recorder.clicked(capture(null, null, menu, null, -1), 19, 0, 36);
        inventory(MAGE);
        CharacterInfo mage = view().characters.get(MAGE);
        assertEquals("Mage", mage.className);
        assertEquals(121, mage.level);
        assertEquals("", mage.nickname);
        assertEquals(19, mage.menuSlot);
        assertEquals(14, view().unknownClasses.size());
        recorder.played(MAGE, 3600, Map.of("Warp", 3000L, "Lament", 100L), "Mage", now);
        assertEquals("Mage Lv. 121 (Warp)", view().characters.get(MAGE).label());
        open(null, menu);
        assertEquals(MAGE, view().menuSlots.get(19));
        assertEquals(1, view().menuSlots.size());
        assertEquals(0, recorder.tally.elsewhereAt);
    }

    @Test
    void linksAClassThatWasJoinedWithoutTheMenu() {
        // The book in this capture is complete; only the Mage in slot 9 has done that much.
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), null, null, -1));
        recorder.played(MAGE, 10, Map.of("Warp", 10L), "Mage", now);
        open(null, Menus.get("class_menu"));
        assertEquals(Map.of(9, MAGE), view().menuSlots);
        assertEquals("Mage Lv. 121 (Warp)", view().characters.get(MAGE).label());
        assertEquals(14, view().unknownClasses.size());
        // Clicking another one corrects a wrong guess.
        recorder.clicked(capture(null, null, Menus.get("class_menu"), null, -1), 9, 0, 36);
        inventory(ARCHER);
        assertEquals(ARCHER, view().menuSlots.get(9));
        assertEquals(-1, view().characters.get(MAGE).playtime);
    }

    @Test
    void doesNotGuessBetweenClasses() {
        inventory(MAGE, Menus.item(44, "Content Book", 1, "Quests: 50/159 [31%]", "Discoveries:", "- Territorial: 200/376 [53%]", "- World: 50/177 [28%]", "- Secret: 5/121 [4%]"));
        recorder.played(MAGE, 10, Map.of("Warp", 10L), "Mage", now);
        open(null, Menus.get("class_menu"));
        assertTrue(view().menuSlots.isEmpty());
        CharacterInfo mage = view().characters.get(MAGE);
        assertEquals(305, mage.bookDone);
        assertEquals(List.of(19, 27, 47), view().unknownClasses.stream().filter(e -> e.couldBe(mage)).map(ClassMenuEntry::slot).toList());
    }

    private static Menus.Menu longerPlayed(Menus.Menu menu, int slot, double hours) {
        ClassMenuEntry e = ClassMenuEntry.parse(slot, menu.at(slot).json());
        return menu.with(slot, Menus.item(slot, e.name(), 1, "- Class: " + e.className(), "- Time Played: " + (e.playtime() + hours) + " hours", "- Level: " + e.level() + " (0%)"));
    }

    @Test
    void noticesPlaytimeWithoutTheMod() {
        Menus.Menu menu = Menus.get("class_menu");
        open(null, menu);
        recorder.clicked(capture(null, null, menu, null, -1), 9, 0, 36);
        open(MAGE, Menus.get("account_bank"));
        recorder.played(MAGE, 7200, Map.of(), "Mage", now);
        open(null, longerPlayed(menu, 9, 2.08));
        assertNull(doubt("Unidentified Boots (Mythic)"), "all of it with the mod");
        recorder.joined(now += 1000);
        open(null, longerPlayed(menu, 9, 5.08));
        assertEquals("Mage was played for 3 h without the mod", doubt("Unidentified Boots (Mythic)"));
    }

    @Test
    void aDeletedClassKeepsItsItems() {
        Menus.Menu menu = Menus.get("class_menu");
        open(null, menu);
        recorder.clicked(capture(null, null, menu, null, -1), 9, 0, 36);
        inventory(MAGE, Menus.item(20, "Corkian Insulator", 2));
        open(null, menu.without(9));
        assertEquals("2 on a deleted class", view().get("Corkian Insulator").countText());
        assertEquals("deleted", view().characters.get(MAGE).tag());
    }

    @Test
    void savesAndLoads(@TempDir Path folder) throws Exception {
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), null, null, -1));
        open(MAGE, Menus.get("account_bank"));
        open(MAGE, Menus.get("trades"));
        open(null, Menus.get("class_menu"));
        recorder.tally.change("account_bank", "Unidentified Boots (Mythic)", -1, now, "test");
        TallyStore store = new TallyStore(folder);
        store.save(recorder.tally);
        Files.writeString(folder.resolve("misc_bucket.3.json.gz"), "broken");
        Tally loaded = new TallyStore(folder).load();
        assertEquals(recorder.tally.indexToJson(), loaded.indexToJson());
        assertEquals(recorder.tally.sections.keySet(), loaded.sections.keySet());
        for (String id : loaded.sections.keySet()) {
            assertEquals(TallyStore.sectionToJson(recorder.tally.sections.get(id)), TallyStore.sectionToJson(loaded.sections.get(id)));
        }
        assertTrue(Files.exists(folder.resolve("misc_bucket.3.json.gz.broken")), "kept, not overwritten");
    }

    @Test
    void searches() {
        recorder.capture(capture(MAGE, Menus.get("stats").stacks(), null, null, -1));
        TallyView.Owned warp = view().get("Warp");
        assertTrue(OwnedItems.matches(warp, "war", false));
        assertTrue(OwnedItems.matches(warp, "lament|warp", false));
        assertFalse(OwnedItems.matches(warp, "reflection", false));
        assertTrue(OwnedItems.matches(warp, "reflection, agility", true));
        assertFalse(OwnedItems.matches(warp, "reflection, thorns banana", true));
    }

    @Test
    void pageRanges() {
        assertEquals("1-3, 7", TallyOverviewScreen.ranges(List.of(1, 2, 3, 7)));
        assertEquals("4", TallyOverviewScreen.ranges(List.of(4)));
    }
}
