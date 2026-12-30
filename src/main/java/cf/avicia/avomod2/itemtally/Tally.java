package cf.avicia.avomod2.itemtally;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Everything known about where the account's items are. Storages are kept as they were last seen; what is known to have
 * happened to a storage while it was closed (a trade took items out of the bank) is kept separately in {@link #changes}
 * until the storage is seen again. Not thread safe: only used on the tally thread.
 */
final class Tally {
    static final List<String> EMERALDS = List.of("Emerald", "Emerald Block", "Liquid Emerald");
    /** The class menu counts playtime in steps of 5 minutes; anything above this many hours extra was played elsewhere. */
    private static final double PLAYTIME_TOLERANCE = 0.25;

    /**
     * Something that happened to a storage while it was closed.
     *
     * @param amount how many of the item went in (or out, if negative); 0 if that isn't known
     */
    record Change(long amount, long at, String reason) {}

    final Map<String, Section> sections = new TreeMap<>();
    final Map<String, CharacterInfo> characters = new LinkedHashMap<>();
    /** Storage id -> item name -> change. */
    final Map<String, Map<String, Change>> changes = new HashMap<>();
    /** Storage id -> number of unlocked pages, once the last one has been seen. */
    final Map<String, Integer> pageCounts = new HashMap<>();
    /** Shared storages seen before this may have changed, because the account was used without the mod. */
    long elsewhereAt = 0;
    String elsewhereReason = "";
    /** Class menu slot -> class id, for the last class menu seen. Not saved. */
    final Map<Integer, String> menuSlots = new HashMap<>();
    /** Classes in the class menu that haven't been played with the mod yet. */
    List<ClassMenuEntry> unknownClasses = new ArrayList<>();

    /** Section ids changed since the last save. */
    final Set<String> dirtySections = new HashSet<>();
    boolean dirtyIndex = false;

    CharacterInfo character(String id) {
        return characters.computeIfAbsent(id, CharacterInfo::new);
    }

    // ---------------------------------------------------------------------------------------------- storages

    /**
     * Saves what was seen in several storages at the same moment. Seeing them together matters: an item that moved from
     * the bank to the inventory keeps the tooltip pages that were known about it.
     */
    void see(List<Section> seen) {
        Map<String, List<ItemData>> known = new HashMap<>(), vanished = new HashMap<>();
        for (Section section : sections.values()) collectPaged(section.items(), known);
        for (Section section : seen) {
            Section before = sections.get(section.id());
            if (before == null) continue;
            collectPaged(before.items().stream().filter(item -> {
                TallyItem now = section.at(item.slot());
                return now == null || !now.name().equals(item.name());
            }).toList(), vanished);
        }
        for (Section section : seen) {
            Section before = sections.get(section.id());
            List<TallyItem> items = new ArrayList<>(section.items().size());
            for (TallyItem item : section.items()) items.add(withKnownPages(item, before, known.get(item.name()), vanished.get(item.name())));
            Section completed = new Section(section.kind(), section.character(), section.part(), section.seenAt(), List.copyOf(items));
            settleChanges(before, completed);
            sections.put(section.id(), completed);
            dirtySections.add(section.id());
        }
    }

    private static void collectPaged(List<TallyItem> items, Map<String, List<ItemData>> byName) {
        for (TallyItem item : items) {
            if (item.data() != null && item.data().paged && item.data().hasTooltip()) byName.computeIfAbsent(item.name(), k -> new ArrayList<>()).add(item.data());
        }
    }

    void forget(String sectionId) {
        if (sections.remove(sectionId) != null) dirtySections.add(sectionId);
    }

    private TallyItem withKnownPages(TallyItem item, Section before, List<ItemData> known, List<ItemData> vanished) {
        ItemData data = item.data();
        if (data == null) return item;
        TallyItem last = before == null ? null : before.at(item.slot());
        boolean certain = data.hashes[0] != 0 || before != null && statusOf(before) == Status.SEEN; // other pages are the same for most copies
        if (last != null && last.data() != null && certain && data.isPartOf(last.data())) return item.withData(last.data());
        if (!data.paged) return item;
        // The same slot still holds an item of this name: it's the same one, unless a page known of both differs.
        TallyItem previous = before == null || statusOf(before) != Status.SEEN ? null : before.at(item.slot());
        if (previous != null && previous.data() != null && previous.name().equals(item.name()) && !conflict(data, previous.data())) {
            data = data.withPagesOf(previous.data());
        }
        // Otherwise it may have moved here. The stats page tells copies apart; the other pages are the same for most
        // copies, so an item seen on one of those can only be the one that disappeared somewhere at the same moment.
        long stats = data.hashes[0];
        List<ItemData> sameItem = stats != 0
                ? known == null ? List.of() : known.stream().filter(other -> other.hashes[0] == stats).toList()
                : vanished == null ? List.of() : vanished;
        for (int page = 0; page < ItemData.PAGES; page++) {
            if (data.hasPage(page)) continue;
            ItemData match = null;
            boolean agree = true;
            for (ItemData other : sameItem) {
                if (conflict(data, other) || !other.hasPage(page)) continue;
                agree = agree && (match == null || match.hashes[page] == other.hashes[page]);
                match = other;
            }
            if (match != null && agree) data = data.withPagesOf(match);
        }
        return data == item.data() ? item : item.withData(data);
    }

    private static boolean conflict(ItemData a, ItemData b) {
        for (int i = 0; i < ItemData.PAGES; i++) if (a.hashes[i] != 0 && b.hashes[i] != 0 && a.hashes[i] != b.hashes[i]) return true;
        return false;
    }

    // ---------------------------------------------------------------------------- changes in closed storages

    /** Notes that {@code amount} of an item went into (or out of) a storage that isn't open. 0: an unknown amount. */
    void change(String storage, String item, long amount, long at, String reason) {
        changes.computeIfAbsent(storage, k -> new HashMap<>())
                .merge(item, new Change(amount, at, reason), (a, b) -> new Change(a.amount() + b.amount(), b.at(), b.reason()));
        dirtyIndex = true;
    }

    /** A page was seen again: whatever changed on it is now part of what was seen. */
    private void settleChanges(Section before, Section now) {
        Map<String, Change> open = changes.get(now.storage());
        if (open == null) return;
        Map<String, Long> had = before == null ? Map.of() : before.counts(), has = now.counts();
        for (Iterator<Map.Entry<String, Change>> it = open.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Change> entry = it.next();
            String name = entry.getKey();
            Change change = entry.getValue();
            if (before != null && before.seenAt() <= change.at() && change.amount() != 0) {
                long difference = has.getOrDefault(name, 0L) - had.getOrDefault(name, 0L);
                if (Long.signum(difference) == Long.signum(change.amount())) {
                    long settled = Math.min(Math.abs(difference), Math.abs(change.amount())) * Long.signum(difference);
                    change = new Change(change.amount() - settled, change.at(), change.reason());
                    entry.setValue(change);
                    if (change.amount() == 0) {
                        it.remove();
                        dirtyIndex = true;
                        continue;
                    }
                }
            }
            // Every page of the storage has been seen since: the counts are right again.
            long at = change.at();
            boolean allSeen = sections.values().stream()
                    .filter(s -> s.storage().equals(now.storage()) && !s.id().equals(now.id())).allMatch(s -> s.seenAt() > at);
            if (allSeen && now.seenAt() > at) {
                it.remove();
                dirtyIndex = true;
            }
        }
        if (open.isEmpty()) changes.remove(now.storage());
        dirtyIndex = true;
    }

    /**
     * Whether a storage holds something else than when it was last seen, although nothing is known to have changed it.
     *
     * @return the name of an item that differs, or null
     */
    String unexplainedDifference(Section now) {
        Section before = sections.get(now.id());
        if (before == null || statusOf(before) != Status.SEEN) return null;
        Map<String, Change> open = changes.getOrDefault(now.storage(), Map.of());
        Map<String, Long> had = before.counts(), has = now.counts();
        Set<String> names = new HashSet<>(had.keySet());
        names.addAll(has.keySet());
        for (String name : names) {
            if (open.containsKey(name) || isVolatile(name)) continue;
            if (!had.getOrDefault(name, 0L).equals(has.getOrDefault(name, 0L))) return name;
        }
        return null;
    }

    /** Items that come and go by themselves, so a difference says nothing. */
    private static boolean isVolatile(String name) {
        return EMERALDS.contains(name) || name.contains("Potion") || name.contains("Scroll") || name.startsWith("Emerald Pouch");
    }

    // --------------------------------------------------------------------------------- played without the mod

    /** The account was used without the mod, by this class (or null if it isn't known which). */
    void playedElsewhere(String character, String reason, long now) {
        elsewhereAt = now;
        elsewhereReason = reason;
        if (character != null) character(character).playedElsewhereAt = now;
        dirtyIndex = true;
    }

    enum Status { SEEN, MAY_HAVE_CHANGED }

    Status statusOf(Section section) {
        long since = section.character() == null ? elsewhereAt
                : characters.containsKey(section.character()) ? characters.get(section.character()).playedElsewhereAt : 0;
        return section.seenAt() < since ? Status.MAY_HAVE_CHANGED : Status.SEEN;
    }

    // --------------------------------------------------------------------------------------------- class menu

    /** The class menu was seen: updates the known classes and notices the ones played elsewhere or deleted. */
    void classMenu(List<ClassMenuEntry> entries, long now) {
        if (entries.isEmpty()) return;
        menuSlots.clear();
        Set<ClassMenuEntry> unmatched = new HashSet<>(entries);
        Map<CharacterInfo, ClassMenuEntry> matches = match(entries, characters.values());
        matches.forEach((c, entry) -> {
            unmatched.remove(entry);
            double expected = c.playtime + c.trackedSeconds / 3600.0;
            if (entry.playtime() > expected + PLAYTIME_TOLERANCE) {
                playedElsewhere(c.id, String.format(java.util.Locale.ROOT, "%s was played for %s without the mod", c.shortName(), hours(entry.playtime() - expected)), now);
            }
            entry.applyTo(c);
            c.state = CharacterInfo.State.ACTIVE;
            menuSlots.put(entry.slot(), c.id);
        });
        linkUnseen(unmatched);
        for (CharacterInfo c : characters.values()) {
            if (c.playtime >= 0 && !menuSlots.containsValue(c.id) && !matches.containsKey(c) && c.state == CharacterInfo.State.ACTIVE) c.state = CharacterInfo.State.DELETED;
        }
        unknownClasses = entries.stream().filter(unmatched::contains).toList();
        dirtyIndex = true;
    }

    /** Links classes that were joined without picking them in the menu, if there is only one that each can be. */
    private void linkUnseen(Set<ClassMenuEntry> unmatched) {
        Map<CharacterInfo, List<ClassMenuEntry>> options = new HashMap<>();
        for (CharacterInfo c : characters.values()) {
            if (c.playtime < 0) options.put(c, unmatched.stream().filter(e -> e.couldBe(c)).toList());
        }
        options.forEach((c, entries) -> {
            if (entries.size() != 1) return;
            ClassMenuEntry entry = entries.getFirst();
            if (options.values().stream().filter(other -> other.contains(entry)).count() > 1) return;
            entry.applyTo(c);
            menuSlots.put(entry.slot(), c.id);
            unmatched.remove(entry);
        });
    }

    /** The backups or the pending deletions were seen. */
    void deletedMenu(List<ClassMenuEntry> entries, CharacterInfo.State state) {
        List<CharacterInfo> gone = characters.values().stream().filter(c -> c.state != CharacterInfo.State.ACTIVE).toList();
        Map<CharacterInfo, ClassMenuEntry> matches = match(entries, gone);
        for (CharacterInfo c : gone) {
            if (matches.containsKey(c)) c.state = state;
            else if (c.state == state) c.state = CharacterInfo.State.DELETED;
        }
        dirtyIndex = true;
    }

    /** The player picked this class in the class menu, and it turned out to have this id. */
    void picked(ClassMenuEntry entry, String id) {
        CharacterInfo c = character(id);
        CharacterInfo mistaken = characters.get(menuSlots.getOrDefault(entry.slot(), id));
        if (mistaken != null && mistaken != c) mistaken.playtime = -1; // it was another class after all
        menuSlots.values().remove(id);
        entry.applyTo(c);
        c.state = CharacterInfo.State.ACTIVE;
        menuSlots.put(entry.slot(), id);
        unknownClasses = unknownClasses.stream().filter(e -> e.slot() != entry.slot()).toList();
        dirtyIndex = true;
    }

    /**
     * Finds which class is which in a menu that doesn't show ids. Playtime never goes down and is different for nearly
     * every class, so the closest playtime wins; the slot decides between equals.
     */
    private static Map<CharacterInfo, ClassMenuEntry> match(List<ClassMenuEntry> entries, Collection<CharacterInfo> known) {
        record Pair(CharacterInfo c, ClassMenuEntry entry, double distance) {}
        List<Pair> pairs = new ArrayList<>();
        for (CharacterInfo c : known) {
            if (c.playtime < 0) continue;
            for (ClassMenuEntry entry : entries) {
                if (!entry.className().equals(c.className) || entry.level() < c.level || entry.playtime() < c.playtime - 0.001) continue;
                pairs.add(new Pair(c, entry, entry.playtime() - c.playtime + (entry.slot() == c.menuSlot ? 0 : 1)));
            }
        }
        pairs.sort(java.util.Comparator.comparingDouble(Pair::distance));
        Map<CharacterInfo, ClassMenuEntry> matches = new HashMap<>();
        Set<ClassMenuEntry> taken = new HashSet<>();
        for (Pair pair : pairs) {
            if (matches.containsKey(pair.c()) || !taken.add(pair.entry())) continue;
            matches.put(pair.c(), pair.entry());
        }
        return matches;
    }

    private static String hours(double hours) {
        return hours < 1 ? Math.round(hours * 60) + " min" : Math.round(hours) + " h";
    }

    // -------------------------------------------------------------------------------------------- index file

    /** Everything except the storages themselves, which have a file each. */
    JsonObject indexToJson() {
        JsonObject json = new JsonObject();
        json.addProperty("version", 1);
        json.addProperty("elsewhereAt", elsewhereAt);
        json.addProperty("elsewhereReason", elsewhereReason);
        JsonArray classes = new JsonArray();
        for (CharacterInfo c : characters.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", c.id);
            o.addProperty("class", c.className);
            o.addProperty("nickname", c.nickname);
            o.addProperty("level", c.level);
            o.addProperty("ironman", c.ironman);
            o.addProperty("ultimateIronman", c.ultimateIronman);
            o.addProperty("hunted", c.hunted);
            o.addProperty("hardcore", c.hardcore);
            o.addProperty("craftsman", c.craftsman);
            o.addProperty("playtime", c.playtime);
            o.addProperty("trackedSeconds", c.trackedSeconds);
            o.addProperty("menuSlot", c.menuSlot);
            o.addProperty("bookDone", c.bookDone);
            o.addProperty("bookTotal", c.bookTotal);
            o.addProperty("state", c.state.name());
            o.addProperty("lastPlayed", c.lastPlayed);
            o.addProperty("playedElsewhereAt", c.playedElsewhereAt);
            JsonObject weapons = new JsonObject();
            c.weaponSeconds.forEach(weapons::addProperty);
            o.add("weapons", weapons);
            o.addProperty("mainWeapon", c.mainWeapon());
            classes.add(o);
        }
        json.add("classes", classes);
        JsonArray unknown = new JsonArray();
        for (ClassMenuEntry e : unknownClasses) {
            JsonObject o = new JsonObject();
            o.addProperty("slot", e.slot());
            o.addProperty("name", e.name());
            o.addProperty("class", e.className());
            o.addProperty("level", e.level());
            o.addProperty("playtime", e.playtime());
            o.addProperty("icons", e.icons());
            o.addProperty("contentDone", e.contentDone());
            o.addProperty("contentTotal", e.contentTotal());
            unknown.add(o);
        }
        json.add("unknownClasses", unknown);
        JsonObject pages = new JsonObject();
        pageCounts.forEach(pages::addProperty);
        json.add("pageCounts", pages);
        JsonArray open = new JsonArray();
        changes.forEach((storage, byItem) -> byItem.forEach((item, change) -> {
            JsonObject o = new JsonObject();
            o.addProperty("storage", storage);
            o.addProperty("item", item);
            o.addProperty("amount", change.amount());
            o.addProperty("at", change.at());
            o.addProperty("reason", change.reason());
            open.add(o);
        }));
        json.add("changes", open);
        return json;
    }

    void indexFromJson(JsonObject json) {
        if (!json.has("version")) return;
        elsewhereAt = json.get("elsewhereAt").getAsLong();
        elsewhereReason = json.get("elsewhereReason").getAsString();
        for (JsonElement e : json.getAsJsonArray("classes")) {
            JsonObject o = e.getAsJsonObject();
            CharacterInfo c = character(o.get("id").getAsString());
            c.className = o.get("class").getAsString();
            c.nickname = o.get("nickname").getAsString();
            c.level = o.get("level").getAsInt();
            c.ironman = o.get("ironman").getAsBoolean();
            c.ultimateIronman = o.get("ultimateIronman").getAsBoolean();
            c.hunted = o.get("hunted").getAsBoolean();
            c.hardcore = o.get("hardcore").getAsBoolean();
            c.craftsman = o.get("craftsman").getAsBoolean();
            c.playtime = o.get("playtime").getAsDouble();
            c.trackedSeconds = o.get("trackedSeconds").getAsLong();
            c.menuSlot = o.get("menuSlot").getAsInt();
            c.bookDone = o.has("bookDone") ? o.get("bookDone").getAsInt() : 0;
            c.bookTotal = o.has("bookTotal") ? o.get("bookTotal").getAsInt() : 0;
            c.state = CharacterInfo.State.valueOf(o.get("state").getAsString());
            c.lastPlayed = o.get("lastPlayed").getAsLong();
            c.playedElsewhereAt = o.get("playedElsewhereAt").getAsLong();
            Map<String, Double> weapons = new HashMap<>();
            o.getAsJsonObject("weapons").asMap().forEach((name, seconds) -> weapons.put(name, seconds.getAsDouble()));
            c.restoreWeapons(weapons, o.has("mainWeapon") ? o.get("mainWeapon").getAsString() : "");
        }
        List<ClassMenuEntry> unknown = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("unknownClasses")) {
            JsonObject o = e.getAsJsonObject();
            unknown.add(new ClassMenuEntry(o.get("slot").getAsInt(), o.get("name").getAsString(), o.get("class").getAsString(),
                    o.get("level").getAsInt(), o.get("playtime").getAsDouble(), o.get("icons").getAsString(),
                    o.has("contentDone") ? o.get("contentDone").getAsInt() : 0, o.has("contentTotal") ? o.get("contentTotal").getAsInt() : 0));
        }
        unknownClasses = unknown;
        json.getAsJsonObject("pageCounts").asMap().forEach((storage, count) -> pageCounts.put(storage, count.getAsInt()));
        for (JsonElement e : json.getAsJsonArray("changes")) {
            JsonObject o = e.getAsJsonObject();
            changes.computeIfAbsent(o.get("storage").getAsString(), k -> new HashMap<>())
                    .put(o.get("item").getAsString(), new Change(o.get("amount").getAsLong(), o.get("at").getAsLong(), o.get("reason").getAsString()));
        }
    }
}
