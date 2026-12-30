package cf.avicia.avomod2.inventoryoverlay.gui;

import com.mojang.blaze3d.platform.InputConstants;
import cf.avicia.avomod2.client.commands.subcommands.BeaconCommand;
import cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots;
import cf.avicia.avomod2.client.renderer.totem.TotemHighlight;
import cf.avicia.avomod2.client.renderer.totem.TotemPlanner;
import cf.avicia.avomod2.inventoryoverlay.item.DroppedBy;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.GatheringNodes;
import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import cf.avicia.avomod2.inventoryoverlay.util.LocationNames;
import cf.avicia.avomod2.inventoryoverlay.util.LootPools;
import cf.avicia.avomod2.itemtally.OwnedItems;
import cf.avicia.avomod2.utils.BeaconManager;
import cf.avicia.avomod2.utils.Coordinates;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Item info panel, opened by left-clicking an item in the inventory overlay: a short summary, where to get the item
 * (with map and compass-beacon links), this week's loot pools it is in, and its drop rules in plain words.
 * Only sections with something to say are shown.
 */
public class ObtainingInfoScreen extends Screen {
    private static final int PANEL_WIDTH = 350;
    private static final int PADDING = 8;
    private static final int HEADER_HEIGHT = 36;
    private static final int ROW_HEIGHT = 12;
    private static final int SECTION_GAP = 6;
    private static final int BACKGROUND = 0xF0100A14;
    private static final int LABEL_COLOR = 0xFF8A8A9A;
    private static final int TEXT_COLOR = 0xFFE0E0E0;
    private static final int LINK_COLOR = 0xFF55FFFF;
    private static final int LINK_HOVER_COLOR = 0xFFFFFFFF;
    private static final int DISTANCE_COLOR = 0xFFD8C47A;

    private static final Map<String, String> SOURCE_LABELS = Map.ofEntries(
            Map.entry("merchant", "Merchant"), Map.entry("dungeonMerchant", "Dungeon merchant"), Map.entry("raid", "Raid"),
            Map.entry("challenge", "Challenge"), Map.entry("miniboss", "Miniboss"), Map.entry("lootrun", "Lootrun"),
            Map.entry("quest", "Quest"), Map.entry("altar", "Boss altar"), Map.entry("dungeon", "Dungeon"),
            Map.entry("event", "Event"), Map.entry("guild", "Guild reward"));

    private final Screen parentScreen;
    private final WynnItem wynnItem;
    private final ItemStack itemStack;

    /** A clickable word on a row, e.g. "Map". */
    private record Link(String label, Runnable action) {}

    /** One line of content: a grey section label, or text with optional links on the right. */
    private record Row(Component text, boolean label, List<Link> links, Component trailing) {
        Row(Component text, boolean label, List<Link> links) {
            this(text, label, links, Component.empty());
        }
    }

    /** Where a link was drawn this frame, for clicks. */
    private record Hitbox(int x1, int y1, int x2, int y2, Runnable action) {}

    private final List<Row> rows = new ArrayList<>();
    private final List<Hitbox> hitboxes = new ArrayList<>();
    private int panelX, panelY, panelHeight, contentTop, contentBottom;
    private int scroll = 0;
    private int lootPoolsVersion = -1;
    private int gatheringNodesVersion = -1;

    public ObtainingInfoScreen(Screen parentScreen, WynnItem wynnItem, ItemStack itemStack) {
        super(itemStack.getHoverName());
        this.parentScreen = parentScreen;
        this.wynnItem = wynnItem;
        this.itemStack = itemStack;
    }

    @Override
    public void init() {
        super.init();
        LootPools.refreshIfStale();
        if ("material".equals(wynnItem.type)) GatheringNodes.refreshIfStale();
        buildRows();
        int contentHeight = rows.stream().mapToInt(r -> r.label() ? ROW_HEIGHT + SECTION_GAP : ROW_HEIGHT).sum();
        panelHeight = Math.min(HEADER_HEIGHT + contentHeight + PADDING * 2, height - 20);
        panelX = (width - PANEL_WIDTH) / 2;
        panelY = (height - panelHeight) / 2;
        contentTop = panelY + HEADER_HEIGHT + PADDING;
        contentBottom = panelY + panelHeight - PADDING;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    @Override
    public void tick() {
        // Loot pools and gathering nodes are fetched in the background; rebuild once they arrive.
        if (LootPools.version() != lootPoolsVersion || GatheringNodes.version() != gatheringNodesVersion) {
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------------------------------------- content

    private void buildRows() {
        rows.clear();
        lootPoolsVersion = LootPools.version();
        gatheringNodesVersion = GatheringNodes.version();

        // How many the player has
        List<Component> owned = OwnedItems.tooltipLines(wynnItem.name);
        if (!owned.isEmpty()) {
            List<Row> ownedRows = new ArrayList<>();
            for (int i = 1; i < owned.size(); i++) { // the first line is empty
                ownedRows.add(new Row(owned.get(i), false, i > 1 ? List.of() : List.of(new Link("Show all", () -> OwnedItems.openDetails(wynnItem.name, this)))));
            }
            addSection("Your items", ownedRows);
        }

        // How to get
        List<Row> sources = new ArrayList<>();
        if (wynnItem.dropMeta != null && wynnItem.dropMeta.name != null) {
            String label = SOURCE_LABELS.getOrDefault(wynnItem.dropMeta.getType(), capitalize(wynnItem.dropMeta.getType().replace(", ", " / ")));
            MutableComponent text = Component.literal(label + ": ").withColor(LABEL_COLOR).append(Component.literal(wynnItem.dropMeta.name).withColor(TEXT_COLOR));
            List<Integer> c = wynnItem.dropMeta.coordinates;
            List<Link> links = new ArrayList<>();
            Component trailing = Component.empty();
            if (c != null && c.size() >= 3 && Math.abs(c.get(0)) < 99999) {
                trailing = distanceSuffix(List.of(c));
                links.add(beaconLink(List.of(c), wynnItem.dropMeta.name));
            }
            sources.add(new Row(text, false, links, trailing));
        }
        addSection("How to get", sources);

        List<Row> mobs = new ArrayList<>();
        if (wynnItem.droppedBy != null) {
            Set<String> seen = new LinkedHashSet<>();
            for (DroppedBy mob : wynnItem.droppedBy) {
                if (mob.name == null || !seen.add(mob.name)) continue;
                // The API lists some spots twice (332 of ~2,500 mobs): drop duplicates so counts and totem coverage are real.
                List<List<Integer>> spots = mob.coords == null ? List.of() : mob.coords.stream().filter(s -> s != null && s.size() >= 3).distinct().toList();
                MutableComponent text = Component.literal(mob.name).withColor(TEXT_COLOR);
                if (spots.size() > 1) text.append(Component.literal("  " + spots.size() + " spots").withColor(LABEL_COLOR));
                List<Link> links = new ArrayList<>();
                Component trailing = Component.empty();
                if (!spots.isEmpty()) {
                    trailing = distanceSuffix(spots);
                    // Spots also covers "beacon to the nearest spot" (its strongest beam is the nearest one); coordinates
                    // and the web map are in the chat message it sends.
                    links.add(spotsLink(spots.stream().map(sp -> toSpot(sp).withMob(mob.name)).toList(), mob.name));
                    links.add(totemLink(spots, mob.name));
                }
                mobs.add(new Row(text, false, links, trailing));
            }
        }
        // Several mobs drop it: plan one totem for all of them together (their spawn areas can overlap).
        List<TotemPlanner.Spot> allMobSpots = new ArrayList<>();
        int mobsWithSpots = 0;
        if (wynnItem.droppedBy != null) {
            Set<String> seenMobs = new LinkedHashSet<>();
            for (DroppedBy mob : wynnItem.droppedBy) {
                if (mob.name == null || mob.coords == null || !seenMobs.add(mob.name)) continue;
                List<List<Integer>> spots = mob.coords.stream().filter(s -> s != null && s.size() >= 3).distinct().toList();
                if (!spots.isEmpty()) mobsWithSpots++;
                for (List<Integer> s : spots) allMobSpots.add(new TotemPlanner.Spot(s.get(0), s.get(1), s.get(2), s.size() > 3 ? s.get(3) : 0).withMob(mob.name));
            }
        }
        if (mobsWithSpots > 1) {
            String title = wynnItem.name != null ? wynnItem.name : wynnItem.internalName;
            boolean active = TotemHighlight.isActiveFor(title);
            mobs.addFirst(new Row(Component.literal("All " + mobsWithSpots + " mobs together").withColor(TEXT_COLOR), false, List.of(spotsLink(allMobSpots, title), new Link(active ? "Clear totem" : "Totem", () -> {
                if (TotemHighlight.isActiveFor(title)) {
                    BeaconManager.clearItemBeacon();
                    chat(Component.literal("Totem spot cleared").withColor(LABEL_COLOR));
                } else {
                    TotemHighlight.start(allMobSpots, title, false);
                }
                rebuildWidgets();
            }))));
        }
        addSection("Dropped by", mobs);

        // Gathered from (materials): the profession nodes of the material's resource.
        String[] gathering = "material".equals(wynnItem.type) ? GatheringNodes.resourceAndProfession(wynnItem.name) : null;
        if (gathering != null) {
            String resource = gathering[0], profession = gathering[1];
            String nodeName = capitalize(resource.toLowerCase(Locale.ROOT));
            List<Row> nodeRows = new ArrayList<>();
            if (!GatheringNodes.loaded()) {
                nodeRows.add(new Row(Component.literal("Loading gathering nodes…").withColor(LABEL_COLOR), false, List.of()));
            } else {
                List<GatheringNodes.Node> nodes = GatheringNodes.forResource(resource);
                if (nodes.isEmpty()) {
                    nodeRows.add(new Row(Component.literal("No " + nodeName + " nodes found").withColor(LABEL_COLOR), false, List.of()));
                } else {
                    List<List<Integer>> spots = nodes.stream().map(n -> List.of(n.x(), n.y(), n.z())).toList();
                    int level = nodes.stream().mapToInt(GatheringNodes.Node::level).min().orElse(0);
                    MutableComponent text = Component.literal(nodes.size() + " " + nodeName + " nodes").withColor(TEXT_COLOR);
                    if (level > 0) text.append(Component.literal("  Lv. " + level).withColor(LABEL_COLOR));
                    String title = nodeName + " node";
                    nodeRows.add(new Row(text, false, List.of(beaconLink(spots, title)), distanceSuffix(spots)));
                    // Some resources exist for several professions (Dernic: all four, Molten: mining and fishing). The API
                    // labels all their nodes the same, so the list mixes e.g. Dernic ores and trees.
                    java.util.Set<String> shared = ItemsDataHandler.items == null ? java.util.Set.of()
                            : GatheringNodes.professionsOf(resource, ItemsDataHandler.items.keySet());
                    List<String> others = shared.stream().filter(p -> !p.equals(profession)).map(p -> p.toLowerCase(Locale.ROOT)).toList();
                    if (!others.isEmpty()) {
                        String list = others.size() == 1 ? others.getFirst()
                                : String.join(", ", others.subList(0, others.size() - 1)) + " & " + others.getLast();
                        nodeRows.add(new Row(Component.literal("Mixed with " + list + " nodes").withColor(LABEL_COLOR), false, List.of()));
                    }
                }
            }
            addSection("Gathered from", nodeRows);
        }

        // This week's loot pools
        List<Row> pools = new ArrayList<>();
        for (LootPools.Entry entry : LootPools.forItem(wynnItem.name != null ? wynnItem.name : wynnItem.internalName)) {
            MutableComponent text = Component.literal(entry.poolName()).withColor(TEXT_COLOR);
            String type = entry.poolType().equalsIgnoreCase("CAMP") ? "Lootrun" : capitalize(entry.poolType().toLowerCase(Locale.ROOT));
            if (!type.isEmpty()) text.append(Component.literal("  " + type).withColor(LABEL_COLOR));
            if (entry.shiny()) text.append(Component.literal("  ★ Shiny").withStyle(ChatFormatting.GOLD));
            pools.add(new Row(text, false, List.of()));
        }
        addSection("In this week's loot pools", pools);

        // Drop rules
        String rule = dropRule(wynnItem.dropRestriction);
        if (rule != null) addSection("Drops", List.of(new Row(Component.literal(rule).withColor(TEXT_COLOR), false, List.of())));

        if (rows.isEmpty()) {
            rows.add(new Row(Component.literal("No information about obtaining this item.").withColor(LABEL_COLOR), false, List.of()));
        }
    }

    private void addSection(String title, List<Row> content) {
        if (content.isEmpty()) return;
        rows.add(new Row(Component.literal(title.toUpperCase(Locale.ROOT)).withColor(LABEL_COLOR), true, List.of()));
        rows.addAll(content);
    }

    private static String dropRule(String restriction) {
        if (restriction == null) return null;
        return switch (restriction) {
            case "normal" -> "Can drop from any mob or loot chest in its level range.";
            case "lootchest" -> "Only drops from loot chests in its level range.";
            case "never" -> "Doesn't drop randomly from mobs or loot chests.";
            case "dungeon" -> "Drops in dungeons.";
            default -> null;
        };
    }

    /** "Legendary Wand · Lv. 105 · Mage · 3 powder slots" (only the parts the item has). */
    private Component subtitle() {
        List<String> parts = new ArrayList<>();
        String kind = wynnItem.subType != null ? wynnItem.subType : wynnItem.type;
        String tier = wynnItem.tier != null && !wynnItem.tier.startsWith("TIER_") ? capitalize(wynnItem.tier) + " " : "";
        if (kind != null) parts.add(tier + capitalize(kind));
        if (wynnItem.requirements != null) {
            if (wynnItem.requirements.level > 0) parts.add("Lv. " + wynnItem.requirements.level);
            if (wynnItem.requirements.classRequirement != null) parts.add(capitalize(wynnItem.requirements.classRequirement));
        }
        List<String> professions = wynnItem.getProfessions();
        if (professions != null && !professions.isEmpty() && ("ingredient".equals(wynnItem.type) || "material".equals(wynnItem.type))) {
            String joined = professions.stream().map(ObtainingInfoScreen::capitalize).collect(Collectors.joining(", "));
            if (parts.isEmpty() || !parts.getFirst().endsWith(joined)) parts.add(joined);
        }
        if (wynnItem.powderSlots != null && wynnItem.powderSlots > 0) {
            parts.add(wynnItem.powderSlots + (wynnItem.powderSlots == 1 ? " powder slot" : " powder slots"));
        }
        return Component.literal(String.join(" · ", parts)).withColor(LABEL_COLOR);
    }

    /** "  1.9km" to the nearest spot, or nothing without a player. */
    private static Component distanceSuffix(List<List<Integer>> spots) {
        double distance = distanceTo(nearest(spots));
        if (distance == Double.MAX_VALUE) return Component.empty();
        return Component.literal("  " + LocationNames.formatDistance(distance)).withColor(DISTANCE_COLOR);
    }

    /** A clickable "[Map]" for chat that opens the web map with the (at most 50) nearest spots marked. */
    private static Component mapChatLink(List<List<Integer>> spots) {
        // At most the 50 nearest spots, so the link stays a sane length (some resources have thousands of nodes).
        List<List<Integer>> sorted = new ArrayList<>(spots);
        sorted.sort(java.util.Comparator.comparingDouble(ObtainingInfoScreen::distanceTo));
        String coords = sorted.stream().limit(50).map(s -> s.get(0) + "," + s.get(1) + "," + s.get(2)).collect(Collectors.joining(","));
        try {
            URI uri = new URI("https://map.wynncraft.com/?coords=" + coords);
            return Component.literal("[Map]").withStyle(style -> style.withColor(ChatFormatting.GREEN).withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenUrl(uri)));
        } catch (Exception e) {
            return Component.empty();
        }
    }

    /** Lists up to 5 more spots after the first one in chat, nearest first: "x, y, z" (clickable for Wynntils users). */
    private static void chatMoreSpots(List<List<Integer>> sorted) {
        int shown = Math.min(sorted.size(), 6);
        for (int i = 1; i < shown; i++) chat(Component.literal("  ").append(describe(sorted.get(i))));
        if (sorted.size() > shown) chat(Component.literal("  … and " + (sorted.size() - shown) + " more (see [Map])").withColor(LABEL_COLOR));
    }

    /**
     * Sets the item beacon to the nearest spot (and says so in chat, with a [Clear] link). Shows "Clear beacon" while
     * this row's beacon is active, even after the player moved and another spot became the nearest.
     */
    private Link beaconLink(List<List<Integer>> spots, String title) {
        boolean active = BeaconManager.itemBeaconLocation != null && title.equals(BeaconManager.itemBeaconTitle);
        return new Link(active ? "Clear beacon" : "Beacon", () -> {
            if (BeaconManager.itemBeaconLocation != null && title.equals(BeaconManager.itemBeaconTitle)) {
                BeaconManager.clearItemBeacon();
                chat(Component.literal("Beacon cleared").withColor(LABEL_COLOR));
            } else {
                List<Integer> spot = nearest(spots);
                BeaconManager.setItemBeacon(new Coordinates(spot.get(0), spot.get(1), spot.get(2)), title, spot.size() > 3 ? spot.get(3) : 0);
                MutableComponent message = Component.literal("Beacon set: ").withColor(LABEL_COLOR).append(Component.literal(title + "  ").withColor(TEXT_COLOR))
                        .append(describe(spot));
                if (spots.size() > 1) message.append(Component.literal("  nearest of " + spots.size()).withColor(LABEL_COLOR));
                chat(message.append(Component.literal("  ")).append(mapChatLink(spots)).append(Component.literal(" "))
                        .append(BeaconCommand.clearLink("/am beacon clear")));
            }
            rebuildWidgets();
        });
    }

    /**
     * Recommends where to place a Mob Totem for this mob (the spot whose ~20-block range covers the most spawn spots),
     * shows it in the world with the spawn spots on the ground, and points the item beacon at it.
     */
    private Link totemLink(List<List<Integer>> spots, String mob) {
        boolean active = TotemHighlight.isActiveFor(mob);
        return new Link(active ? "Clear totem" : "Totem", () -> {
            if (TotemHighlight.isActiveFor(mob)) {
                BeaconManager.clearItemBeacon();
                chat(Component.literal("Totem spot cleared").withColor(LABEL_COLOR));
            } else {
                TotemHighlight.start(spots.stream().map(s -> new TotemPlanner.Spot(s.get(0), s.get(1), s.get(2), s.size() > 3 ? s.get(3) : 0)).toList(), mob, false);
            }
            rebuildWidgets();
        });
    }

    /**
     * Shows all spawn spots in the world (beams from afar, areas up close), e.g. to find a mob or check a rare mob's
     * spots one by one; see {@link SpawnSpots}.
     */
    private Link spotsLink(List<TotemPlanner.Spot> spots, String name) {
        boolean active = SpawnSpots.isActiveFor(name);
        return new Link(active ? "Clear spots" : "Spots", () -> {
            if (SpawnSpots.isActiveFor(name)) {
                SpawnSpots.clear();
                chat(Component.literal("Spawn spots cleared").withColor(LABEL_COLOR));
            } else {
                SpawnSpots.start(spots, name);
                // The coordinates, nearest first, and the web map (these used to be their own links).
                List<List<Integer>> sorted = spots.stream()
                        .map(s -> List.of((int) Math.floor(s.x()), (int) Math.round(Double.isNaN(s.y()) ? 0 : s.y()), (int) Math.floor(s.z()), (int) Math.round(s.radius())))
                        .sorted(java.util.Comparator.comparingDouble(ObtainingInfoScreen::distanceTo)).toList();
                chat(Component.literal("Nearest: ").withColor(LABEL_COLOR).append(describe(sorted.getFirst()))
                        .append(Component.literal("  ")).append(mapChatLink(sorted)));
                chatMoreSpots(sorted);
            }
            rebuildWidgets();
        });
    }

    private static TotemPlanner.Spot toSpot(List<Integer> s) {
        return new TotemPlanner.Spot(s.get(0), s.get(1), s.get(2), s.size() > 3 ? s.get(3) : 0);
    }

    /** "869, 123, -616  within 10 blocks  in Thesead  245m away" */
    private static Component describe(List<Integer> spot) {
        MutableComponent text = Component.literal(spot.get(0) + ", " + spot.get(1) + ", " + spot.get(2)).withStyle(ChatFormatting.AQUA);
        if (spot.size() > 3 && spot.get(3) > 0) text.append(Component.literal("  within " + spot.get(3) + " blocks").withColor(LABEL_COLOR));
        String place = LocationNames.describe(spot.get(0), spot.get(2));
        if (place != null) text.append(Component.literal("  " + place).withColor(TEXT_COLOR));
        double distance = distanceTo(spot);
        if (distance < Double.MAX_VALUE) text.append(Component.literal("  " + LocationNames.formatDistance(distance) + " away").withStyle(ChatFormatting.YELLOW));
        return text;
    }

    private static void chat(Component message) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[AvoMod] ").withStyle(ChatFormatting.DARK_AQUA).append(message));
        }
    }

    private static double distanceTo(List<Integer> spot) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return Double.MAX_VALUE;
        double dx = spot.get(0) - client.player.getX(), dz = spot.get(2) - client.player.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static List<Integer> nearest(List<List<Integer>> spots) {
        return spots.stream().min(java.util.Comparator.comparingDouble(ObtainingInfoScreen::distanceTo)).orElse(spots.getFirst());
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ------------------------------------------------------------------------------------------------- drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        super.extractBackground(context);
        // Drawn here, on its own layer below render(), so text and links can never end up underneath it.
        int border = 0xFF000000 | wynnItem.getBackgroundColor();
        context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + panelHeight, BACKGROUND);
        context.outline(panelX, panelY, PANEL_WIDTH, panelHeight, border);
        context.horizontalLine(panelX + PADDING, panelX + PANEL_WIDTH - PADDING - 1, panelY + HEADER_HEIGHT, 0x40FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        super.extractRenderState(context);
        hitboxes.clear();

        // Header: icon, name, summary, and links on the right.
        context.item(itemStack, panelX + PADDING, panelY + PADDING + 2);
        int textX = panelX + PADDING + 22;
        context.text(font, wynnItem.getFormattedDisplayName(wynnItem.name), textX, panelY + PADDING, 0xFFFFFFFF);
        context.text(font, fitted(subtitle(), panelX + PANEL_WIDTH - PADDING - textX), textX, panelY + PADDING + 12, LABEL_COLOR);
        int right = panelX + PANEL_WIDTH - PADDING;
        right = drawLink(context, new Link("×", this::onClose), right, panelY + PADDING, mouseX, mouseY) - 8;
        drawLink(context, new Link("Wiki", () -> InventoryOverlayUtils.openWikiURL(wynnItem, this)), right, panelY + PADDING, mouseX, mouseY);

        // Content, clipped to the panel and scrollable.
        context.enableScissor(panelX, contentTop, panelX + PANEL_WIDTH, contentBottom);
        int y = contentTop - scroll;
        boolean first = true;
        for (Row row : rows) {
            if (row.label() && !first) y += SECTION_GAP;
            first = false;
            if (y + ROW_HEIGHT > contentTop && y < contentBottom) {
                int linkRight = panelX + PANEL_WIDTH - PADDING;
                for (int i = row.links().size() - 1; i >= 0; i--) {
                    linkRight = drawLink(context, row.links().get(i), linkRight, y + 2, mouseX, mouseY) - 8;
                }
                // Shorten the text with "…" so it never runs into the links; the trailing part (distance) always stays.
                int available = (row.links().isEmpty() ? panelX + PANEL_WIDTH - PADDING : linkRight) - (panelX + PADDING);
                int trailingWidth = font.width(row.trailing());
                FormattedCharSequence main = fitted(row.text(), available - trailingWidth);
                int x = panelX + PADDING;
                context.text(font, main, x, y + 2, TEXT_COLOR);
                if (trailingWidth > 0) context.text(font, row.trailing(), x + font.width(main), y + 2, TEXT_COLOR);
            }
            y += ROW_HEIGHT;
        }
        context.disableScissor();

        if (maxScroll() > 0) {
            // Thin scrollbar so it's clear there is more.
            int trackHeight = contentBottom - contentTop;
            int thumbHeight = Math.max(10, trackHeight * trackHeight / (trackHeight + maxScroll()));
            int thumbY = contentTop + (trackHeight - thumbHeight) * scroll / maxScroll();
            context.fill(panelX + PANEL_WIDTH - 3, thumbY, panelX + PANEL_WIDTH - 1, thumbY + thumbHeight, 0x80FFFFFF);
        }
    }

    /** Draws a link right-aligned at {@code right}, returns its left edge. Only clickable inside the visible area. */
    private int drawLink(GuiGraphicsExtractor context, Link link, int right, int y, int mouseX, int mouseY) {
        int w = font.width(link.label());
        int x = right - w;
        boolean visible = y >= panelY && y + 9 <= panelY + panelHeight
                && (y < contentTop || (y + 9 > contentTop && y < contentBottom));
        boolean hovered = visible && mouseX >= x - 1 && mouseX <= right + 1 && mouseY >= y - 1 && mouseY <= y + 9;
        MutableComponent text = Component.literal(link.label());
        if (hovered) text.withStyle(ChatFormatting.UNDERLINE);
        context.text(font, text, x, y, hovered ? LINK_HOVER_COLOR : LINK_COLOR);
        if (visible) hitboxes.add(new Hitbox(x - 1, y - 1, right + 1, y + 9, link.action()));
        return x;
    }

    private FormattedCharSequence fitted(Component text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text.getVisualOrderText();
        FormattedText trimmed = font.substrByWidth(text, maxWidth - font.width("…"));
        return Language.getInstance().getVisualOrder(FormattedText.composite(trimmed, Component.literal("…").withColor(LABEL_COLOR)));
    }

    private int maxScroll() {
        int contentHeight = 0;
        boolean first = true;
        for (Row row : rows) {
            if (row.label() && !first) contentHeight += SECTION_GAP;
            first = false;
            contentHeight += ROW_HEIGHT;
        }
        return Math.max(0, contentHeight - (contentBottom - contentTop));
    }

    // ------------------------------------------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (Hitbox h : hitboxes) {
                if (click.x() >= h.x1() && click.x() <= h.x2() && click.y() >= h.y1() && click.y() <= h.y2()) {
                    h.action().run();
                    return true;
                }
            }
            boolean outside = click.x() < panelX || click.x() > panelX + PANEL_WIDTH || click.y() < panelY || click.y() > panelY + panelHeight;
            if (outside) {
                onClose();
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.round(verticalAmount * ROW_HEIGHT * 2)));
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parentScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
