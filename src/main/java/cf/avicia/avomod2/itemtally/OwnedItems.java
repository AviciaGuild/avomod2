package cf.avicia.avomod2.itemtally;

import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.ItemStackBuilder;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import cf.avicia.avomod2.inventoryoverlay.util.RollSearch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What the item overlay needs to know about the player's own items. Game thread only. */
public final class OwnedItems {
    public static final List<String> SORTINGS = List.of("Amount", "A-Z", "Level");
    private static final int GREY = 0xA0A0A0, YELLOW = 0xFFE066, AQUA = 0x55FFFF;

    private OwnedItems() {}

    /** The names of the owned items that match the search bar, sorted. */
    public static List<String> search(String query, boolean searchLore, int sorting) {
        List<TallyView.Owned> found = new ArrayList<>();
        for (TallyView.Owned owned : ItemTally.view().owned.values()) if (matches(owned, query, searchLore)) found.add(owned);
        Comparator<TallyView.Owned> byName = Comparator.comparing(o -> o.name);
        found.sort(switch (SORTINGS.get(sorting)) {
            case "Amount" -> Comparator.comparingLong((TallyView.Owned o) -> -o.all()).thenComparing(byName);
            case "Level" -> Comparator.comparingInt((TallyView.Owned o) -> -level(o.name)).thenComparing(byName);
            default -> byName;
        });
        return found.stream().map(o -> o.name).toList();
    }

    private static int level(String name) {
        WynnItem item = wynnItem(name);
        return item == null || item.requirements == null ? 0 : item.requirements.level;
    }

    /** The search bar's syntax: "|" for or, "," for and. With lore search, every copy's own tooltip is searched. */
    static boolean matches(TallyView.Owned owned, String query, boolean searchLore) {
        if (query.isBlank()) return true;
        String name = owned.name.toLowerCase(Locale.ROOT);
        for (String option : query.split("\\|")) {
            List<String> terms = new ArrayList<>();
            for (String term : option.split(",")) {
                terms.add(RollSearch.parse(term).map(RollSearch.Condition::stat).orElse(term.trim().toLowerCase(Locale.ROOT)));
            }
            if (terms.stream().allMatch(name::contains)) return true;
            if (!searchLore) continue;
            for (TallyView.Holding holding : owned.holdings) {
                String text = holding.item().data() == null ? name : holding.item().data().text;
                if (terms.stream().allMatch(text::contains)) return true;
            }
        }
        return false;
    }

    public static WynnItem wynnItem(String name) {
        return ItemsDataHandler.items == null ? null : ItemsDataHandler.items.get(WynnText.withoutVariant(name));
    }

    public static boolean owns(String name) {
        return ItemTally.enabled() && !variants(WynnText.itemName(name)).isEmpty();
    }

    /** The item's saved look, else what the item database says it looks like. */
    public static ItemStack icon(String name) {
        TallyView.Owned owned = ItemTally.view().get(name);
        ItemData data = owned == null ? null : owned.appearance();
        ItemStack stack = data == null ? null : ItemTally.stack(data, 0);
        return stack != null ? stack : databaseIcon(name);
    }

    /**
     * The name in the item's own colour. The name of the real item can't be shown by itself: it starts with a space that
     * moves it off the screen, as Wynncraft draws the name again in the lore.
     */
    public static Component title(String name, ItemStack look) {
        int color = look.getHoverName().<Integer>visitUnbounded((style, text) -> style.getColor() == null || WynnText.plain(text).isEmpty()
                ? Optional.empty() : Optional.of(style.getColor().getValue()), Style.EMPTY).orElse(0xFFFFFF);
        return Component.literal(name).withColor(color);
    }

    private static final Map<String, ItemStack> DATABASE_ICONS = new HashMap<>();

    static ItemStack databaseIcon(String name) {
        WynnItem item = wynnItem(name);
        if (item != null) return DATABASE_ICONS.computeIfAbsent(name, n -> ItemStackBuilder.buildItem(n, item));
        return new ItemStack(switch (name) {
            case "Emerald" -> Items.EMERALD;
            case "Emerald Block" -> Items.EMERALD_BLOCK;
            case "Liquid Emerald" -> Items.EXPERIENCE_BOTTLE;
            default -> Items.PAPER;
        });
    }

    public static long amount(String name) {
        TallyView.Owned owned = ItemTally.view().get(name);
        return owned == null ? 0 : owned.all();
    }

    /** What the player has of the item. Variants, like the tiers of a material, are counted apart, unless the name says which one. */
    static List<TallyView.Owned> variants(String name) {
        return ItemTally.view().variants(name);
    }

    /** "You have 27" and where, for a tooltip. Empty if the tally is off or the item has never been seen. */
    public static List<Component> tooltipLines(String itemName) {
        if (!ItemTally.enabled() || itemName == null) return List.of();
        List<TallyView.Owned> variants = variants(WynnText.itemName(itemName));
        List<Component> lines = new ArrayList<>();
        for (TallyView.Owned owned : variants) {
            if (lines.isEmpty()) lines.add(Component.empty());
            String tier = WynnText.variantOf(owned.name);
            lines.add(Component.literal("You have ").withColor(GREY).append(Component.literal(owned.countText()).withColor(AQUA))
                    .append(Component.literal(!tier.isEmpty() ? tier : tierUnknown(owned.name) ? " of an unknown tier" : "").withColor(YELLOW)));
            for (String location : owned.topLocations(variants.size() > 1 ? 2 : 4)) lines.add(Component.literal("  " + location).withColor(GREY));
            owned.adjustments.forEach((storage, amount) -> lines.add(Component.literal("  " + adjustment(storage, amount)).withColor(YELLOW)));
        }
        return lines;
    }

    /** The trade list doesn't show a material's tier or a box's rarity. */
    static boolean tierUnknown(String name) {
        WynnItem item = wynnItem(name);
        return (name.startsWith(WynnText.UNIDENTIFIED) || item != null && "material".equals(item.type)) && WynnText.withoutVariant(name).equals(name);
    }

    static String adjustment(String storage, long amount) {
        return (amount > 0 ? "+" : "−") + TallyView.number(Math.abs(amount)) + "  " + storage + ", not seen since";
    }

    /** All copies of the item and where they are. */
    public static void openDetails(String itemName, Screen parent) {
        Minecraft.getInstance().gui.setScreen(new OwnedItemScreen(parent, WynnText.itemName(itemName)));
    }

    /** What has been scanned, and when. */
    public static void openOverview(Screen parent) {
        Minecraft.getInstance().gui.setScreen(new TallyOverviewScreen(parent));
    }

    /** Changes whenever anything about the items does. */
    public static Object version() {
        return ItemTally.view();
    }

    public static boolean loaded() {
        return ItemTally.view().loaded;
    }
}
