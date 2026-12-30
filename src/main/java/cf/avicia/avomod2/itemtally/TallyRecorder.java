package cf.avicia.avomod2.itemtally;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns what the player sees (menus, the inventory, clicks, chat) into tally updates. Nothing here opens or clicks
 * anything. Only used on the tally thread.
 */
final class TallyRecorder {
    static final int FIRST_INVENTORY_SLOT = 5, POUCH_SLOT = 13, COMPASS_SLOT = 43, CONTENT_BOOK_SLOT = 44;
    private static final int LAST_STORAGE_SLOT = 44, PREVIOUS_PAGE_SLOT = 51, NEXT_PAGE_SLOT = 52;
    private static final int WITHDRAW_SLOT = 52, PLACE_ORDER_SLOT = 34, ORDER_ITEM_SLOT = 22, ORDER_PRICE_SLOT = 28;
    private static final int STAND_BUILD_SLOT = 12, PEDESTAL_ITEM_SLOT = 3;
    static final int QUICK_ACTIONS_SLOT = 46;
    /** Slot number of an order that was just placed; its place in the trade list isn't known until that is opened. */
    static final int NEW_TRADE = 100;
    private static final long PICK_TIMEOUT = 3 * 60_000, STAND_TIMEOUT = 15_000, ORDER_TIMEOUT = 60_000;

    private static final Pattern PAGE = Pattern.compile("Page (\\d+)\\b.*");
    private static final Pattern BOOK_LINE = Pattern.compile("(?:- )?\\w+: ([\\d,]+)/([\\d,]+) \\[\\d+%]");
    private static final Pattern POUCH_LINE = Pattern.compile("([\\d,]+) x (.+)");
    private static final Pattern EMERALD_POUCH = Pattern.compile("([\\d,]+)².*");
    private static final Pattern TRADE = Pattern.compile("(Pending|Expired|Fulfilled|Cancelled|[A-Z][a-z]+) - (Sold|Bought) ([\\d,]+)/([\\d,]+) items?");
    private static final Pattern ORDER_LINE = Pattern.compile("- ([\\d,]+)x (.+)");
    private static final Pattern ORDER_TOTAL = Pattern.compile("- Total: ([\\d,]+).*");
    private static final Pattern PRICE_EACH = Pattern.compile("([\\d,]+)² .*each.*");
    private static final Pattern TAKEN_FROM_BANK = Pattern.compile("Only .*?([\\d,]+) items? (?:has|have) been taken from your (Account|Character) Bank.*");
    private static final Pattern PUT_IN_BANK = Pattern.compile("Some of the withdrawn items were deposited into your (Account|Character) Bank.*");

    /**
     * Everything seen at one moment.
     *
     * @param character    the class being played, or null outside of a class
     * @param inventory    the player's own slots, or null if they weren't read
     * @param menu         the open menu, or null
     * @param opening      a number that is different every time a menu is opened
     * @param position     where the block or entity is that opened the menu
     * @param tradeSlot    the trade list slot that opened the trade details, or -1
     */
    record Capture(String character, List<SeenStack> inventory, MenuKind menu, int opening, String position, int tradeSlot,
                   List<SeenStack> contents, long now) {}

    private record Order(String name, long count, ItemData data, boolean selling, long price, long emeraldsBefore, long at) {}
    private record Withdrawal(String name, long count, long inventoryBefore, boolean emeralds, long at) {}
    private record StandSwap(String position, List<TallyItem> worn, long at) {}
    private record QuickAction(String storage, StorageKind kind, Map<String, Long> inventoryBefore, String page, Map<String, Long> pageBefore) {}

    final Tally tally;
    /** When this play session started. The mod has seen everything since, so what was seen after it can be trusted. */
    private long sessionStart;
    private String character = null;
    private ClassMenuEntry picked = null;
    private long pickedAt = 0;
    private int lastOpening = -1;
    private final Set<String> pagesThisOpening = new HashSet<>();
    private List<String> pouchLoreWhileOpen = null;
    private Order order = null;
    private boolean orderPlaced = false;
    private Withdrawal withdrawal = null;
    private String withdrawnInto = null;
    private StandSwap standSwap = null;
    private QuickAction quickAction = null;

    TallyRecorder(Tally tally, long now) {
        this.tally = tally;
        this.sessionStart = now;
    }

    /** The player (re)joined the server. */
    void joined(long now) {
        sessionStart = now;
        character = null;
    }

    // ----------------------------------------------------------------------------------------------- captures

    void capture(Capture c) {
        List<Section> sections = new ArrayList<>();
        if (c.opening() != lastOpening) {
            lastOpening = c.opening();
            pagesThisOpening.clear();
            quickAction = null;
        }
        if (c.character() != null && c.inventory() != null) inventory(c, sections);
        if (c.menu() != null && c.contents() != null) {
            switch (c.menu()) {
                case ACCOUNT_BANK, CHARACTER_BANK, MISC_BUCKET, BOOKSHELF -> bankPage(c, sections);
                case POUCH -> pouchMenu(c, sections);
                case TOMES -> tomes(c, sections);
                case TRADES -> trades(c, sections);
                case TRADE_DETAILS -> tradeDetails(c, sections);
                case BUILD_STAND -> buildStand(c, sections);
                case PEDESTAL -> pedestal(c, sections);
                case CLASS_MENU -> tally.classMenu(classes(c), sessionStart);
                case BACKUPS -> tally.deletedMenu(classes(c), CharacterInfo.State.IN_BACKUPS);
                case PENDING_DELETIONS -> tally.deletedMenu(classes(c), CharacterInfo.State.PENDING_DELETION);
                case SELL, BUY -> {}
            }
        }
        tally.see(sections);
        if (quickAction != null) finishQuickAction(c.now());
    }

    private void inventory(Capture c, List<Section> sections) {
        String id = c.character();
        CharacterInfo info = tally.character(id);
        info.lastPlayed = c.now();
        List<TallyItem> items = new ArrayList<>();
        SeenStack pouch = null;
        for (SeenStack stack : c.inventory()) {
            if (stack.slot == CONTENT_BOOK_SLOT) contentBook(stack, info);
            if (stack.slot < FIRST_INVENTORY_SLOT || stack.slot == COMPASS_SLOT || stack.slot == CONTENT_BOOK_SLOT) continue;
            if (stack.slot == POUCH_SLOT) pouch = stack;
            else addItem(stack, items);
        }
        Section section = new Section(StorageKind.INVENTORY, id, "", c.now(), items);
        if (!id.equals(character)) {
            // The class was just joined: it must hold what it held when it was last played with the mod.
            character = id;
            if (picked != null && c.now() - pickedAt < PICK_TIMEOUT) tally.picked(picked, id);
            picked = null;
            pouchLoreWhileOpen = null;
            String difference = tally.unexplainedDifference(section);
            if (difference != null) {
                System.out.println("[AvoMod] Item tally: the inventory of " + id + " changed while the mod wasn't there (" + difference + ")");
                tally.playedElsewhere(id, info.shortName() + " was played without the mod", sessionStart);
            }
        }
        if (standSwap != null) finishStandSwap(section, c.now(), sections);
        sections.add(section);
        if (pouch != null && c.menu() != MenuKind.POUCH) pouchTooltip(c, info, pouch, sections);
        tally.dirtyIndex = true;
    }

    /** "Quests: 12/159 [7%]" and three kinds of discoveries. */
    private static void contentBook(SeenStack book, CharacterInfo info) {
        int done = 0, total = 0;
        for (String line : book.lore()) {
            Matcher m = BOOK_LINE.matcher(line);
            if (!m.matches()) continue;
            done += (int) parse(m.group(1));
            total += (int) parse(m.group(2));
        }
        info.bookDone = done;
        info.bookTotal = total;
    }

    /** Adds the item, and the emeralds in it if it is an emerald pouch (its tooltip shows the total). */
    private static void addItem(SeenStack stack, List<TallyItem> items) {
        ItemData data = stack.data();
        if (data.name.isEmpty() || data.name.endsWith(" Slot")) return; // decoration, or an empty accessory slot
        items.add(TallyItem.of(stack.slot, stack.count, data));
        if (!data.name.startsWith("Emerald Pouch")) return;
        for (String line : stack.lore()) {
            Matcher m = EMERALD_POUCH.matcher(line);
            if (!m.matches()) continue;
            long value = parse(m.group(1));
            long[] amounts = {value % 64, value / 64 % 64, value / 4096};
            for (int i = 0; i < amounts.length; i++) {
                if (amounts[i] > 0) items.add(new TallyItem(1000 + stack.slot * 3 + i, Tally.EMERALDS.get(i), amounts[i], null, data.name, null));
            }
            return;
        }
    }

    // -------------------------------------------------------------------------------------------------- pouch

    /** The pouch's tooltip lists what is in it ("43 x Lost Spirit"), so it is known without opening it. */
    private void pouchTooltip(Capture c, CharacterInfo info, SeenStack pouch, List<Section> sections) {
        List<String> lore = pouch.lore();
        for (String line : lore) {
            if (line.contains("Ultimate Ironman")) info.ultimateIronman = true;
        }
        // The tooltip can lag behind what was seen inside; it counts again once it changes.
        if (lore.equals(pouchLoreWhileOpen)) return;
        pouchLoreWhileOpen = null;
        List<TallyItem> items = new ArrayList<>();
        boolean empty = false;
        Section before = tally.sections.get(Section.storageId(StorageKind.POUCH, c.character()));
        for (String line : lore) {
            if (line.toLowerCase(Locale.ROOT).contains("pouch is empty")) empty = true;
            Matcher m = POUCH_LINE.matcher(line);
            if (!m.matches()) continue;
            TallyItem item = TallyItem.named(items.size(), WynnText.itemName(m.group(2)), parse(m.group(1)));
            items.add(item.withData(dataByName(before, item.name())));
        }
        if (!items.isEmpty() || empty) sections.add(new Section(StorageKind.POUCH, c.character(), "", c.now(), items));
    }

    private void pouchMenu(Capture c, List<Section> sections) {
        if (c.character() == null) return;
        List<TallyItem> items = new ArrayList<>();
        for (SeenStack stack : c.contents()) if (stack.slot < 27) addItem(stack, items);
        sections.add(new Section(StorageKind.POUCH, c.character(), "", c.now(), items));
        SeenStack pouch = c.inventory() == null ? null : SeenStack.at(c.inventory(), POUCH_SLOT);
        if (pouch != null) pouchLoreWhileOpen = pouch.lore();
    }

    // -------------------------------------------------------------------------------------------------- banks

    private void bankPage(Capture c, List<Section> sections) {
        StorageKind kind = c.menu().storage;
        if (kind.perCharacter && c.character() == null) return;
        String owner = kind.perCharacter ? c.character() : null;
        int previous = pageNumber(SeenStack.at(c.contents(), PREVIOUS_PAGE_SLOT)), next = pageNumber(SeenStack.at(c.contents(), NEXT_PAGE_SLOT));
        int page = next > 0 ? next - 1 : previous > 0 ? previous + 1 : 1;
        List<TallyItem> items = new ArrayList<>();
        for (SeenStack stack : c.contents()) if (stack.slot <= LAST_STORAGE_SLOT) addItem(stack, items);
        Section section = new Section(kind, owner, String.valueOf(page), c.now(), items);
        // The button to a page that isn't unlocked yet is there too, but offers to buy it.
        boolean last = next <= 0 || SeenStack.at(c.contents(), NEXT_PAGE_SLOT).lore().stream().anyMatch(line -> line.startsWith("Purchase the page"));
        Integer pages = tally.pageCounts.get(section.storage());
        if (last && !Integer.valueOf(page).equals(pages)) {
            tally.pageCounts.put(section.storage(), page);
            tally.dirtyIndex = true;
        } else if (!last && pages != null && pages <= page) { // another page was bought since
            tally.pageCounts.remove(section.storage());
            tally.dirtyIndex = true;
        }
        if (pagesThisOpening.add(section.id())) {
            String difference = tally.unexplainedDifference(section);
            if (difference != null) {
                System.out.println("[AvoMod] Item tally: " + section.id() + " changed while the mod wasn't there (" + difference + ")");
                tally.playedElsewhere(owner, kind.label + " page " + page + " had changed since it was last seen", sessionStart);
            }
        }
        sections.add(section);
    }

    /** N from "Page N >>>>>", or -1. */
    static int pageNumber(SeenStack stack) {
        return stack == null ? -1 : pageNumber(stack.name());
    }

    static int pageNumber(String buttonName) {
        Matcher m = PAGE.matcher(buttonName);
        return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }

    /** Quick stash puts items on any page of the bank: what left the inventory but isn't on the open page went to another. */
    private void finishQuickAction(long now) {
        QuickAction action = quickAction;
        Section inventory = inventorySection(character), page = tally.sections.get(action.page());
        if (inventory == null || page == null) return;
        Map<String, Long> after = inventory.counts();
        if (after.equals(action.inventoryBefore())) return; // nothing happened yet
        quickAction = null;
        action.inventoryBefore().forEach((name, had) -> {
            long left = had - after.getOrDefault(name, 0L);
            long arrived = page.counts().getOrDefault(name, 0L) - action.pageBefore().getOrDefault(name, 0L);
            if (left - Math.max(arrived, 0) > 0) tally.change(action.storage(), name, left - Math.max(arrived, 0), now, "Stashed on a page that hasn't been opened since");
        });
    }

    private void tomes(Capture c, List<Section> sections) {
        if (c.character() == null) return;
        List<TallyItem> items = new ArrayList<>();
        for (SeenStack stack : c.contents()) if (stack.name().contains("Tome ") && !stack.name().endsWith("Slot")) addItem(stack, items);
        sections.add(new Section(StorageKind.TOMES, c.character(), "", c.now(), items));
    }

    // ------------------------------------------------------------------------------------------- trade market

    private Section market() {
        return tally.sections.get(StorageKind.MARKET.id);
    }

    private void trades(Capture c, List<Section> sections) {
        Section before = market();
        List<TallyItem> items = new ArrayList<>();
        Map<Integer, String> trades = new HashMap<>();
        for (SeenStack stack : c.contents()) {
            Matcher m = stack.lore().isEmpty() ? null : TRADE.matcher(stack.lore().getFirst());
            if (m == null || !m.matches()) continue;
            boolean selling = m.group(2).equals("Sold");
            String price = stack.lore().stream().map(PRICE_EACH::matcher).filter(Matcher::matches).map(p -> " for " + p.group(1) + "² each").findFirst().orElse("");
            String name = tieredName(before, WynnText.itemName(stack.name()), stack.slot, price);
            trades.put(stack.slot, name);
            long done = parse(m.group(3)), total = parse(m.group(4));
            // Bought items wait in the order until they are collected.
            long count = selling ? total - done : done;
            if (count <= 0) continue;
            ItemData data = before == null ? null : before.items().stream()
                    .filter(i -> i.name().equals(name) && i.data() != null && i.data().hasTooltip() && (i.slot() == stack.slot || i.slot() == NEW_TRADE || onlyOne(before, name)))
                    .map(TallyItem::data).findFirst().orElse(null);
            String note = selling ? (m.group(1).equals("Pending") ? "Selling" : m.group(1) + ", not collected") + price : "Bought, not collected";
            items.add(new TallyItem(stack.slot, name, count, data != null ? data : ItemData.iconOnly(stack.json()), null, note));
        }
        keepEarned(before, trades, items);
        sections.add(new Section(StorageKind.MARKET, null, "", c.now(), items));
    }

    /** The list doesn't show the tier of a material: it is known if the order was viewed or placed with the mod. */
    private static String tieredName(Section before, String name, int slot, String price) {
        if (before == null) return name;
        List<TallyItem> known = before.items().stream().filter(i -> i.slot() < EARNED_SLOTS && WynnText.withoutVariant(i.name()).equals(name)
                && (i.note() == null || !i.note().contains(" each") || i.note().endsWith(price))).toList();
        if (known.stream().map(TallyItem::name).distinct().count() == 1) return known.getFirst().name();
        return known.stream().filter(i -> i.slot() == slot).map(TallyItem::name).findFirst().orElse(name);
    }

    private static boolean onlyOne(Section section, String name) {
        return section.items().stream().filter(i -> i.name().equals(name)).count() == 1;
    }

    /**
     * One trade, opened from the list or because it was just placed. Unlike the list, it shows the items with their rolls,
     * and the emeralds that were earned but not collected. These come first.
     */
    private void tradeDetails(Capture c, List<Section> sections) {
        int slot = c.tradeSlot() >= 0 ? c.tradeSlot() : NEW_TRADE;
        if (order != null && slot == NEW_TRADE) orderPlaced = true;
        Section before = market();
        TallyItem known = before == null ? null : before.at(slot);
        Map<String, Long> amounts = new LinkedHashMap<>();
        Map<String, ItemData> looks = new HashMap<>();
        for (SeenStack stack : c.contents()) {
            if (!isTradeContent(stack.slot) || stack.data().name.isEmpty()) continue;
            if (stack.name().startsWith("... and more")) {
                for (String line : stack.lore()) {
                    Matcher m = ORDER_LINE.matcher(line);
                    if (m.matches()) amounts.merge(WynnText.itemName(m.group(2)), parse(m.group(1)), Long::sum);
                }
                continue;
            }
            amounts.merge(stack.data().name, (long) stack.count, Long::sum);
            looks.putIfAbsent(stack.data().name, stack.data());
        }
        // What the trade is about, even if nothing of it is left in there.
        SeenStack offer = SeenStack.at(c.contents(), ORDER_PRICE_SLOT);
        String traded = offer != null ? offer.data().name : known != null ? known.name() : "";
        // The "... and more" list leaves out the tier of a material.
        Long untiered = traded.equals(WynnText.withoutVariant(traded)) ? null : amounts.remove(WynnText.withoutVariant(traded));
        if (untiered != null) amounts.merge(traded, untiered, Long::sum);
        List<TallyItem> items = new ArrayList<>(before == null ? List.of() : before.items().stream().filter(i -> tradeSlot(i) != slot).toList());
        int earned = 0;
        for (Map.Entry<String, Long> e : amounts.entrySet()) {
            String name = e.getKey(), note;
            boolean isTraded = name.equals(traded) || traded.isEmpty();
            if (!isTraded) note = EARNED + traded + ", not collected";
            else if (known != null && WynnText.withoutVariant(known.name()).equals(WynnText.withoutVariant(name))) note = known.note();
            else if (order != null && slot == NEW_TRADE) note = order.selling() ? "Selling" : "Bought, not collected";
            else note = "In a trade";
            int itemSlot = isTraded ? slot : EARNED_SLOTS + slot * EARNED_PER_TRADE + Math.min(earned++, EARNED_PER_TRADE - 1);
            items.add(new TallyItem(itemSlot, name, e.getValue(), looks.get(name), null, note));
        }
        if (amounts.isEmpty() && known == null && items.size() == (before == null ? 0 : before.items().size())) return; // nothing in it, and nothing was known to be
        // Only this trade was seen, so keep the time the rest of the list was.
        sections.add(new Section(StorageKind.MARKET, null, "", before == null ? c.now() : before.seenAt(), items));
    }

    private static final String EARNED = "From the trade of ";
    /** Emeralds in a trade have slot numbers of their own, next to the item that is traded. */
    private static final int EARNED_SLOTS = 1000, EARNED_PER_TRADE = 10;

    /** The trade list slot of the trade the item is in. */
    private static int tradeSlot(TallyItem item) {
        return item.slot() >= EARNED_SLOTS ? (item.slot() - EARNED_SLOTS) / EARNED_PER_TRADE : item.slot();
    }

    private static boolean isTradeContent(int slot) {
        return slot >= 21 && slot <= 25 || slot >= 30 && slot <= 34;
    }

    /** The list doesn't show uncollected emeralds, so the ones seen in a trade are kept as long as that trade is there. */
    private static void keepEarned(Section before, Map<Integer, String> trades, List<TallyItem> items) {
        if (before == null) return;
        for (TallyItem item : before.items()) {
            if (item.slot() < EARNED_SLOTS) continue;
            // Other trades move when one is closed.
            List<Integer> slots = trades.entrySet().stream().filter(t -> (EARNED + t.getValue() + ", not collected").equals(item.note())).map(Map.Entry::getKey).toList();
            int slot = slots.contains(tradeSlot(item)) ? tradeSlot(item) : slots.size() == 1 ? slots.getFirst() : -1;
            if (slot >= 0) items.add(item.withSlot(EARNED_SLOTS + slot * EARNED_PER_TRADE + item.slot() % EARNED_PER_TRADE));
        }
    }

    // ------------------------------------------------------------------------------------------------ housing

    /** A build stand only lists the names of its items; how they look is remembered from when they were worn. */
    private void buildStand(Capture c, List<Section> sections) {
        SeenStack build = SeenStack.at(c.contents(), STAND_BUILD_SLOT);
        if (build == null || c.position() == null) return;
        String id = StorageKind.BUILD_STAND.id + "." + c.position();
        // The build may have been placed on it in this same capture.
        Section before = sections.stream().filter(s -> s.id().equals(id)).findFirst().orElse(tally.sections.get(id));
        List<TallyItem> items = new ArrayList<>();
        boolean inBuild = false;
        for (String line : build.lore()) {
            if (line.equals("Build:")) inBuild = true;
            else if (line.equals("Skill Points:")) break;
            else if (inBuild && line.startsWith("- ")) {
                TallyItem item = TallyItem.named(items.size(), WynnText.itemName(line.substring(2)), 1);
                items.add(item.withData(dataByName(before, item.name())));
            }
        }
        if (standSwap != null && items.isEmpty()) return; // still shows the old state
        sections.add(new Section(StorageKind.BUILD_STAND, null, c.position(), c.now(), items));
    }

    private void finishStandSwap(Section inventory, long now, List<Section> sections) {
        if (now - standSwap.at() > STAND_TIMEOUT) {
            standSwap = null;
            return;
        }
        List<TallyItem> placed = new ArrayList<>();
        for (TallyItem worn : standSwap.worn()) {
            boolean stillThere = inventory.items().stream().anyMatch(i -> i.name().equals(worn.name())
                    && (i.data() == null || worn.data() == null || i.data().hashes[0] == worn.data().hashes[0]));
            if (!stillThere) placed.add(worn.withSlot(placed.size()));
        }
        if (placed.isEmpty()) return;
        sections.add(new Section(StorageKind.BUILD_STAND, null, standSwap.position(), now, placed));
        standSwap = null;
    }

    private void pedestal(Capture c, List<Section> sections) {
        if (c.position() == null) return;
        List<TallyItem> items = new ArrayList<>();
        SeenStack stack = SeenStack.at(c.contents(), PEDESTAL_ITEM_SLOT);
        if (stack != null && !stack.name().equals("Place an item here to display")) addItem(stack, items);
        sections.add(new Section(StorageKind.PEDESTAL, null, c.position(), c.now(), items));
    }

    private static ItemData dataByName(Section section, String name) {
        if (section == null) return null;
        return section.items().stream().filter(i -> i.data() != null && i.name().equals(name)).map(TallyItem::data).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------------------------------------- clicks

    /**
     * The player clicked in a menu.
     *
     * @param c            the menu as it was at the click
     * @param heldSlot     the slot of the held item
     */
    void clicked(Capture c, int slot, int button, int heldSlot) {
        switch (c.menu()) {
            case CLASS_MENU -> {
                ClassMenuEntry entry = button != 0 ? null : classes(c).stream().filter(e -> e.slot() == slot).findFirst().orElse(null);
                if (entry == null) return;
                picked = entry;
                pickedAt = c.now();
                character = null; // the same class can be picked again
            }
            case SELL, BUY -> {
                SeenStack item = SeenStack.at(c.contents(), ORDER_ITEM_SLOT), summary = SeenStack.at(c.contents(), PLACE_ORDER_SLOT), price = SeenStack.at(c.contents(), ORDER_PRICE_SLOT);
                if (slot != PLACE_ORDER_SLOT || item == null || summary == null) return;
                long count = summary.lore().stream().map(ORDER_LINE::matcher).filter(Matcher::matches).mapToLong(m -> parse(m.group(1))).findFirst().orElse(1);
                long total = price == null ? 0 : price.lore().stream().map(ORDER_TOTAL::matcher).filter(Matcher::matches).mapToLong(m -> parse(m.group(1))).findFirst().orElse(0);
                order = new Order(item.data().name, count, item.data(), c.menu() == MenuKind.SELL, total, emeralds(c.character()), c.now());
                orderPlaced = false;
            }
            case TRADE_DETAILS -> {
                if (slot != WITHDRAW_SLOT || c.character() == null) return;
                Section market = market();
                TallyItem trade = market == null ? null : market.at(c.tradeSlot() >= 0 ? c.tradeSlot() : NEW_TRADE);
                int slotInList = c.tradeSlot() >= 0 ? c.tradeSlot() : NEW_TRADE;
                boolean emeralds = market != null && market.items().stream().anyMatch(i -> i.slot() >= EARNED_SLOTS && tradeSlot(i) == slotInList);
                if (trade == null) return;
                withdrawal = new Withdrawal(trade.name(), trade.count(), inInventory(c.character(), trade.name()), emeralds, c.now());
                withdrawnInto = null;
            }
            case BUILD_STAND -> {
                Section inventory = inventorySection(c.character());
                if (slot != STAND_BUILD_SLOT || inventory == null || c.position() == null) return;
                standSwap = new StandSwap(c.position(), inventory.items().stream()
                        .filter(i -> i.slot() < POUCH_SLOT || i.slot() == heldSlot).filter(i -> i.slot() < 1000).toList(), c.now());
            }
            case ACCOUNT_BANK, CHARACTER_BANK, MISC_BUCKET, BOOKSHELF -> {
                Section inventory = inventorySection(c.character());
                if (slot != QUICK_ACTIONS_SLOT || inventory == null) return;
                List<Section> open = new ArrayList<>();
                bankPage(c, open);
                if (open.isEmpty()) return;
                Section page = open.getFirst();
                quickAction = new QuickAction(page.storage(), page.kind(), inventory.counts(), page.id(), page.counts());
            }
            default -> {}
        }
    }

    // --------------------------------------------------------------------------------------------------- chat

    /** Whether the message says that a trade used a bank. */
    static boolean isBankMessage(String message) {
        return TAKEN_FROM_BANK.matcher(message).matches() || PUT_IN_BANK.matcher(message).matches();
    }

    void chat(String message, long now) {
        Matcher taken = TAKEN_FROM_BANK.matcher(message);
        if (taken.matches() && order != null && order.selling() && now - order.at() < ORDER_TIMEOUT) {
            tally.change(bank(taken.group(2)), order.name(), -parse(taken.group(1)), now, "A sell order took some of these from the bank");
            return;
        }
        Matcher put = PUT_IN_BANK.matcher(message);
        if (put.matches() && withdrawal != null && now - withdrawal.at() < ORDER_TIMEOUT) {
            withdrawnInto = bank(put.group(1));
        }
    }

    private String bank(String which) {
        return which.equals("Account") ? StorageKind.ACCOUNT_BANK.id : Section.storageId(StorageKind.CHARACTER_BANK, character);
    }

    /** Called a moment after an order or withdrawal, once the inventory has been seen again. */
    void finishTrades(String character, long now) {
        if (character == null) return;
        if (withdrawal != null) {
            if (withdrawnInto != null) {
                long arrived = Math.max(0, inInventory(character, withdrawal.name()) - withdrawal.inventoryBefore());
                long banked = withdrawal.count() - arrived;
                if (banked > 0) tally.change(withdrawnInto, withdrawal.name(), banked, now, "Withdrawn from a trade into the bank");
                if (withdrawal.emeralds()) for (String name : Tally.EMERALDS) tally.change(withdrawnInto, name, 0, now, "Emeralds from a trade may have gone into the bank");
            }
            withdrawal = null;
        }
        if (order != null && orderPlaced) {
            // Nothing in chat says that emeralds came from the bank, but fewer left the inventory than were paid.
            if (!order.selling() && order.emeraldsBefore() - emeralds(character) < order.price()) {
                for (String storage : List.of(StorageKind.ACCOUNT_BANK.id, Section.storageId(StorageKind.CHARACTER_BANK, character))) {
                    if (tally.sections.values().stream().noneMatch(s -> s.storage().equals(storage))) continue;
                    for (String name : Tally.EMERALDS) tally.change(storage, name, 0, now, "An order was paid with emeralds from a bank");
                }
            }
            order = null;
        }
    }

    private Section inventorySection(String character) {
        return character == null ? null : tally.sections.get(Section.storageId(StorageKind.INVENTORY, character));
    }

    private long inInventory(String character, String name) {
        Section inventory = inventorySection(character);
        return inventory == null ? 0 : inventory.counts().getOrDefault(name, 0L);
    }

    private long emeralds(String character) {
        return inInventory(character, "Emerald") + 64 * inInventory(character, "Emerald Block") + 4096 * inInventory(character, "Liquid Emerald");
    }

    // ------------------------------------------------------------------------------------------------- classes

    private static List<ClassMenuEntry> classes(Capture c) {
        List<ClassMenuEntry> entries = new ArrayList<>();
        for (SeenStack stack : c.contents()) {
            ClassMenuEntry entry = ClassMenuEntry.parse(stack.slot, stack.json());
            if (entry != null) entries.add(entry);
        }
        return entries;
    }

    /** The class was played for this long, holding these weapons (name -> seconds). */
    void played(String id, long seconds, Map<String, Long> weapons, String weaponClass, long now) {
        CharacterInfo c = tally.character(id);
        c.trackedSeconds += seconds;
        c.lastPlayed = now;
        c.held(weapons);
        if (c.className.isEmpty() && weaponClass != null) c.className = weaponClass;
        // The inventory is watched all the time, so it is still known at this moment.
        Section inventory = inventorySection(id);
        if (inventory != null) {
            tally.sections.put(inventory.id(), new Section(inventory.kind(), id, "", now, inventory.items()));
            tally.dirtySections.add(inventory.id());
        }
        tally.dirtyIndex = true;
    }

    private static long parse(String number) {
        return Long.parseLong(number.replace(",", ""));
    }
}
