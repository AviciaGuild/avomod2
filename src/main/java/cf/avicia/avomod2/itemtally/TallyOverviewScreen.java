package cf.avicia.avomod2.itemtally;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Which storages have been seen and when, so it's clear what the counts can't include. */
final class TallyOverviewScreen extends TallyListScreen {
    private static final int UNSEEN = 0xFFE08A7B;

    TallyOverviewScreen(Screen parent) {
        super(parent, Component.literal("Scanned storages"));
    }

    @Override
    List<Row> rows(TallyView view) {
        List<Row> rows = new ArrayList<>();
        rows.add(Row.label("Account"));
        for (StorageKind kind : List.of(StorageKind.ACCOUNT_BANK, StorageKind.MISC_BUCKET, StorageKind.BOOKSHELF, StorageKind.MARKET)) rows.add(storage(view, kind, null));
        rows.add(parts(view, StorageKind.BUILD_STAND, "Build stands"));
        rows.add(parts(view, StorageKind.PEDESTAL, "Item pedestals"));
        List<CharacterInfo> classes = view.characters.values().stream()
                .sorted(Comparator.comparing((CharacterInfo c) -> c.state != CharacterInfo.State.ACTIVE).thenComparing(c -> -c.lastPlayed)).toList();
        for (CharacterInfo c : classes) {
            rows.add(Row.label(c.label() + (c.tag().isEmpty() ? "" : " [" + c.tag() + "]")));
            rows.add(storage(view, StorageKind.INVENTORY, c));
            rows.add(storage(view, StorageKind.POUCH, c));
            if (!c.ultimateIronman) rows.add(storage(view, StorageKind.CHARACTER_BANK, c));
            rows.add(storage(view, StorageKind.TOMES, c));
        }
        if (!view.unknownClasses.isEmpty()) {
            rows.add(Row.label("Classes not played with AvoMod yet"));
            for (ClassMenuEntry e : view.unknownClasses) {
                rows.add(Row.text(Component.literal(e.name() + " Lv. " + e.level()), Component.literal(Math.round(e.playtime()) + " hours played. Join it to scan its inventory").withColor(UNSEEN)));
            }
        }
        return rows;
    }

    private Row storage(TallyView view, StorageKind kind, CharacterInfo c) {
        String id = Section.storageId(kind, c == null ? null : c.id);
        List<Section> seen = view.sections.stream().filter(s -> s.storage().equals(id)).sorted(Comparator.comparingInt(Section::page)).toList();
        Component name = Component.literal(kind.label);
        if (seen.isEmpty()) return Row.text(name, Component.literal("Not seen yet").withColor(UNSEEN));
        long now = System.currentTimeMillis(), oldest = seen.stream().mapToLong(Section::seenAt).min().orElse(now);
        StringBuilder text = new StringBuilder();
        boolean complete = true;
        String unseen = "";
        if (kind.hasPages) {
            int total = view.pageCounts.getOrDefault(id, 0);
            complete = seen.size() == total;
            if (complete) text.append(total == 1 ? "The only unlocked page" : "All " + total + " unlocked pages");
            else text.append(seen.size() == 1 ? "Page " : "Pages ").append(ranges(seen.stream().map(Section::page).toList())).append(total > 0 ? " of " + total : "");
            if (!complete) unseen = unseenPages(seen.stream().map(Section::page).toList(), total);
        }
        text.append(text.isEmpty() ? "Seen " : " seen ").append(TallyView.ago(oldest, now));
        if (kind.hasPages && seen.size() > 1) text.append(" or later");
        if (!unseen.isEmpty()) text.append(". ").append(unseen);
        String doubt = seen.stream().map(view::doubt).filter(java.util.Objects::nonNull).findFirst().orElse(null);
        if (doubt != null) return Row.text(name, Component.literal(text + ". May have changed: " + doubt).withColor(WARNING));
        return Row.text(name, Component.literal(text.toString()).withColor(complete ? GOOD : WARNING));
    }

    private Row parts(TallyView view, StorageKind kind, String label) {
        List<Section> seen = view.sections.stream().filter(s -> s.kind() == kind).toList();
        if (seen.isEmpty()) return Row.text(Component.literal(label), Component.literal("None seen yet").withColor(UNSEEN));
        long now = System.currentTimeMillis();
        return Row.text(Component.literal(label), Component.literal(seen.size() + " seen, the longest ago " + TallyView.ago(seen.stream().mapToLong(Section::seenAt).min().orElse(now), now)).withColor(LABEL));
    }

    /** "Not seen: 3-4", for the sorted pages that were seen. The total is 0 until the last unlocked page was seen. */
    static String unseenPages(List<Integer> seen, int total) {
        List<Integer> missing = IntStream.rangeClosed(1, Math.max(total, seen.getLast())).filter(p -> !seen.contains(p)).boxed().toList();
        String later = total > 0 ? "" : "any after " + seen.getLast();
        return "Not seen: " + ranges(missing) + (missing.isEmpty() || later.isEmpty() ? "" : " and ") + later;
    }

    /** 1, 2, 3, 7 becomes "1-3, 7". */
    static String ranges(List<Integer> pages) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < pages.size(); ) {
            int start = i;
            while (i + 1 < pages.size() && pages.get(i + 1) == pages.get(i) + 1) i++;
            parts.add(start == i ? String.valueOf(pages.get(i)) : pages.get(start) + "-" + pages.get(i));
            i++;
        }
        return String.join(", ", parts);
    }

    @Override
    Component heading() {
        return Component.literal("Scanned storages");
    }

    @Override
    Component subheading() {
        return Component.literal("Storages are scanned when you open them");
    }

    @Override
    ItemStack headingIcon() {
        return new ItemStack(Items.CHEST);
    }

    @Override
    Component hint(TallyItem hovered) {
        return Component.literal("Saved only on this PC. Can be turned off in /am configs");
    }
}
