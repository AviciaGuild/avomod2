package cf.avicia.avomod2.itemtally;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** An unchanging copy of the tally for the UI, made on the tally thread after every change. */
public final class TallyView {
    static final TallyView EMPTY = new TallyView(new Tally(), false);

    /** One stack somewhere, and how sure that is. */
    record Holding(Section section, TallyItem item, String location, String doubt) {}

    /** All of one item. */
    static final class Owned {
        final String name;
        final List<Holding> holdings = new ArrayList<>();
        /** What trades and the like took from or added to closed storages, per storage label. */
        final Map<String, Long> adjustments = new LinkedHashMap<>();
        /** Usable by ordinary classes; stuck on an ironman; on a deleted class. */
        long count, ironman, deleted;

        Owned(String name) {
            this.name = name;
        }

        long all() {
            return count + ironman + deleted;
        }

        /** "27", "27 + 3 on an ironman". */
        String countText() {
            StringBuilder sb = new StringBuilder(count > 0 || ironman + deleted == 0 ? number(count) : "");
            if (ironman > 0) sb.append(sb.isEmpty() ? "" : " + ").append(number(ironman)).append(" on an ironman");
            if (deleted > 0) sb.append(sb.isEmpty() ? "" : " + ").append(number(deleted)).append(" on a deleted class");
            return sb.toString();
        }

        /** The first sighting that shows what the item looks like. */
        ItemData appearance() {
            for (Holding h : holdings) if (h.item().data() != null) return h.item().data();
            return null;
        }

        /** Where most of it is: "12  Account bank, page 4". */
        List<String> topLocations(int limit) {
            Map<String, Long> byLocation = new LinkedHashMap<>();
            for (Holding h : holdings) byLocation.merge(h.location() + (h.doubt() == null ? "" : " (may have changed)"), h.item().count(), Long::sum);
            List<Map.Entry<String, Long>> sorted = new ArrayList<>(byLocation.entrySet());
            sorted.sort(Map.Entry.<String, Long>comparingByValue().reversed());
            List<String> lines = new ArrayList<>();
            for (Map.Entry<String, Long> e : sorted.subList(0, Math.min(limit, sorted.size()))) lines.add(number(e.getValue()) + "  " + e.getKey());
            if (sorted.size() > limit) lines.add("and " + (sorted.size() - limit) + " more places");
            return lines;
        }
    }

    final Map<String, Owned> owned = new HashMap<>();
    private final Map<String, List<Owned>> byBaseName = new HashMap<>();
    final List<Section> sections;
    final Map<String, CharacterInfo> characters = new LinkedHashMap<>();
    final Map<Integer, String> menuSlots;
    final List<ClassMenuEntry> unknownClasses;
    final Map<String, Integer> pageCounts;
    final String elsewhereReason;
    final long elsewhereAt;
    final boolean loaded;
    private final Map<String, String> doubts = new HashMap<>();

    TallyView(Tally tally, boolean loaded) {
        this.loaded = loaded;
        this.sections = List.copyOf(tally.sections.values());
        tally.characters.forEach((id, c) -> characters.put(id, c.copy()));
        this.menuSlots = Map.copyOf(tally.menuSlots);
        this.unknownClasses = List.copyOf(tally.unknownClasses);
        this.pageCounts = Map.copyOf(tally.pageCounts);
        this.elsewhereAt = tally.elsewhereAt;
        this.elsewhereReason = tally.elsewhereReason;

        for (Section section : sections) {
            String doubt = tally.statusOf(section) == Tally.Status.SEEN ? null
                    : tally.elsewhereReason.isEmpty() ? "Your account was used without the mod" : tally.elsewhereReason;
            if (doubt != null) doubts.put(section.id(), doubt);
            Map<String, Tally.Change> changes = tally.changes.getOrDefault(section.storage(), Map.of());
            CharacterInfo c = section.character() == null ? null : characters.get(section.character());
            for (TallyItem item : section.items()) {
                if (item.count() <= 0) continue;
                Tally.Change change = changes.get(item.name());
                String itemDoubt = doubt != null ? doubt : change != null && section.seenAt() <= change.at() ? change.reason() : null;
                String location = location(section) + (item.inside() == null ? "" : ", in an " + item.inside());
                Owned o = owned.computeIfAbsent(item.name(), Owned::new);
                o.holdings.add(new Holding(section, item, location, itemDoubt));
                if (c != null && c.state != CharacterInfo.State.ACTIVE) o.deleted += item.count();
                else if (c != null && c.isIronman()) o.ironman += item.count();
                else o.count += item.count();
            }
        }
        // Trades that used a closed bank: the total is right even though the pages haven't been seen since.
        tally.changes.forEach((storage, byItem) -> byItem.forEach((name, change) -> {
            Owned o = owned.get(name);
            if (change.amount() == 0 || o == null) return;
            long there = o.holdings.stream().filter(h -> h.section().storage().equals(storage)).mapToLong(h -> h.item().count()).sum();
            if (there == 0) return;
            long amount = Math.max(change.amount(), -there);
            o.count = Math.max(0, o.count + amount);
            o.adjustments.merge(storageLabel(storage), amount, Long::sum);
        }));
        owned.values().forEach(o -> o.holdings.sort(Comparator.comparing((Holding h) -> h.section().id()).thenComparing(h -> h.item().slot())));
        owned.values().stream().sorted((a, b) -> WynnText.compareVariants(a.name, b.name))
                .forEach(o -> byBaseName.computeIfAbsent(WynnText.withoutVariant(o.name), k -> new ArrayList<>()).add(o));
    }

    /** What there is of the item: its variants are counted apart, unless the name says which one. */
    List<Owned> variants(String name) {
        if (!WynnText.withoutVariant(name).equals(name)) return owned.containsKey(name) ? List.of(owned.get(name)) : List.of();
        return byBaseName.getOrDefault(name, List.of());
    }

    Owned get(String name) {
        return owned.get(name);
    }

    CharacterInfo characterOf(Section section) {
        return section.character() == null ? null : characters.get(section.character());
    }

    /** Why this storage may have changed since it was seen, or null. */
    String doubt(Section section) {
        return doubts.get(section.id());
    }

    /** "Mage Lv. 121 (Warp), character bank, page 3". */
    String location(Section section) {
        String place = section.kind().label;
        if (section.kind().hasPages) place += ", page " + section.part();
        CharacterInfo c = characterOf(section);
        if (c == null) return place;
        String tag = c.tag();
        return c.label() + (tag.isEmpty() ? "" : " [" + tag + "]") + ", " + place.substring(0, 1).toLowerCase(Locale.ROOT) + place.substring(1);
    }

    private String storageLabel(String storage) {
        for (Section s : sections) {
            if (!s.storage().equals(storage)) continue;
            CharacterInfo c = characterOf(s);
            return (c == null ? "" : c.label() + ", ") + s.kind().label;
        }
        return storage;
    }

    static String number(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    /** "just now", "5 min ago", "3 h ago", "2 days ago". */
    static String ago(long then, long now) {
        long minutes = Math.max(0, now - then) / 60_000;
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + " min ago";
        long hours = minutes / 60;
        if (hours < 48) return hours + " h ago";
        return hours / 24 + " days ago";
    }
}
