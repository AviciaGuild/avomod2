package cf.avicia.avomod2.itemtally;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Every copy of one item: where it is, when it was last seen there, and its own tooltip with its rolls. */
final class OwnedItemScreen extends TallyListScreen {
    private static final List<String> PAGE_NAMES = List.of("stats", "powders", "lore");

    private final String name;

    OwnedItemScreen(Screen parent, String name) {
        super(parent, Component.literal(name));
        this.name = name;
    }

    private record Group(String item, String section, String inside, String note, long stats) {}

    @Override
    List<Row> rows(TallyView view) {
        List<Row> rows = new ArrayList<>();
        List<TallyView.Owned> variants = OwnedItems.variants(name);
        if (variants.isEmpty()) {
            rows.add(Row.text(Component.literal("None seen yet"), Component.literal("Open the storages that may have it to scan them")));
            return rows;
        }
        // Identical ones in the same place are one row; copies with different rolls get their own.
        Map<Group, List<TallyView.Holding>> groups = new LinkedHashMap<>();
        for (TallyView.Holding h : variants.stream().flatMap(o -> o.holdings.stream()).toList()) {
            ItemData data = h.item().data();
            long stats = data == null || !data.hasTooltip() ? 0 : data.hashes[0] != 0 ? data.hashes[0] : ~h.item().slot();
            groups.computeIfAbsent(new Group(h.item().name(), h.section().id(), h.item().inside(), h.item().note(), stats), k -> new ArrayList<>()).add(h);
        }
        List<List<TallyView.Holding>> sorted = new ArrayList<>(groups.values());
        sorted.sort(Comparator.comparingLong(OwnedItemScreen::count).reversed());
        long now = System.currentTimeMillis();
        for (List<TallyView.Holding> group : sorted) {
            TallyView.Holding first = group.getFirst();
            ItemStack look = first.item().data() == null ? null : ItemTally.stack(first.item().data(), 0);
            String seen = "Seen " + TallyView.ago(first.section().seenAt(), now);
            String note = first.item().note() == null ? "" : first.item().note() + " · ";
            String copy = first.item().data() == null ? "" : first.item().data().detail();
            if (!copy.isEmpty() && !first.item().name().startsWith(copy)) note = copy + " · " + note;
            if (OwnedItems.tierUnknown(first.item().name())) note = "View the order to see its tier · " + note;
            String tier = WynnText.variantOf(first.item().name());
            Component detail = first.doubt() == null ? Component.literal(note + seen).withColor(LABEL)
                    : Component.literal(note + "May have changed: " + first.doubt() + " · " + seen).withColor(WARNING);
            boolean looking = ItemFinder.isTarget(first.item().name(), first.section().id());
            rows.add(new Row(look != null ? look : OwnedItems.databaseIcon(name), count(group) == 1 || count(group) >= 1000 ? null : TallyView.number(count(group)), Component.literal((count(group) >= 1000 ? TallyView.number(count(group)) + "  " : "") + (variants.size() > 1 && !tier.isEmpty() ? tier.trim() + "  " + first.location() : first.location())), detail,
                    ItemFinder.canPointTo(first.section()) ? looking ? "Stop looking" : "Show me where" : null, () -> {
                if (looking) ItemFinder.stop();
                else {
                    ItemFinder.start(first.item().name(), first.section());
                    closeToGame();
                }
                rebuildWidgets();
            }, first.item()));
        }
        for (TallyView.Owned owned : variants) owned.adjustments.forEach((storage, amount) -> rows.add(Row.text(Component.literal(OwnedItems.adjustment(storage, amount)).withColor(WARNING),
                Component.literal("Because of a trade or quick stash. Open its pages to update them."))));
        return rows;
    }

    private static long count(List<TallyView.Holding> group) {
        return group.stream().mapToLong(h -> h.item().count()).sum();
    }

    private void closeToGame() {
        Minecraft.getInstance().gui.setScreen(parent instanceof TallyListScreen list ? list.parent : parent);
    }

    @Override
    Component heading() {
        return OwnedItems.title(name, headingIcon());
    }

    @Override
    Component subheading() {
        List<TallyView.Owned> variants = OwnedItems.variants(name);
        if (variants.isEmpty()) return Component.literal("You have none that AvoMod has seen");
        return Component.literal("You have " + variants.stream().map(o -> o.countText() + (variants.size() == 1 ? ""
                : o.name.equals(name) ? " of an unknown tier" : o.name.substring(name.length()))).collect(java.util.stream.Collectors.joining(", ")));
    }

    @Override
    ItemStack headingIcon() {
        return OwnedItems.icon(name);
    }

    @Override
    Component hint(TallyItem hovered) {
        if (hovered == null) return Component.literal("Hover an item to see its tooltip as it was last seen");
        ItemData data = hovered.data();
        if (data == null || !data.hasTooltip()) return Component.literal("Only the name is known: its tooltip hasn't been seen yet");
        if (!data.paged) return Component.empty();
        String key = Minecraft.getInstance().options.keySwapOffhand.getTranslatedKeyMessage().getString();
        String page = "Page " + (tooltipPage + 1) + " of 3 (" + PAGE_NAMES.get(tooltipPage) + ")";
        if (data.hasPage(tooltipPage)) return Component.literal(page + ". Press " + key + " for the next page");
        return Component.literal(page + " not seen yet. Turn to it with " + key + " where it is").withColor(WARNING);
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (Minecraft.getInstance().options.keySwapOffhand.matches(key)) {
            tooltipPage = (tooltipPage + 1) % ItemData.PAGES;
            return true;
        }
        return super.keyPressed(key);
    }
}
