package cf.avicia.avomod2.itemtally;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Replaces the class symbols in the class menu by each class's main weapon, on the tile in the colour the player picked for the class. */
public final class ClassIcons {
    private static final int FIRST_HOTBAR_SLOT = 36;

    private static TallyView iconsFor = null;
    private static Map<Integer, ItemStack> icons = Map.of();
    /** The class icons of the menu that is being drawn, with where their tile is once the symbol has been taken off. */
    private static final Map<ItemStack, Optional<FlatQuads.Bounds>> tiles = new IdentityHashMap<>();
    private static final Map<ItemQuads, ItemQuads> plainTiles = new IdentityHashMap<>();
    /** Pixels between the edge of a tile and its weapon: the border, which isn't quite straight. */
    private static final float MARGIN = 1.5f;

    private ClassIcons() {}

    public static void beforeSlots(AbstractContainerScreen<?> screen) {
        tiles.clear();
        if (!ItemTally.enabled() || !ConfigsHandler.getConfigBoolean("classWeaponIcons") || !ItemTally.inClassMenu()) return;
        TallyView view = ItemTally.view();
        if (view != iconsFor) {
            icons = icons(view);
            iconsFor = view;
        }
        for (Slot slot : screen.getMenu().slots) if (hasWeapon(slot)) tiles.put(slot.getItem(), Optional.empty());
    }

    /** Keeps only the tile of a class icon: the part that is tinted with the colour of the class. */
    public static void onItemResolved(ItemStack stack, ItemStackRenderState state) {
        if (tiles.isEmpty() || !tiles.containsKey(stack)) return;
        if (plainTiles.size() > 100) plainTiles.clear(); // left over from before a resource pack was reloaded
        List<ItemQuads> tile = new ArrayList<>();
        for (int i = 0; i < state.activeLayerCount; i++) {
            ItemStackRenderState.LayerRenderState layer = state.layers[i];
            tile.add(layer.tintLayers().isEmpty() ? ItemQuads.EMPTY : plainTiles.computeIfAbsent(layer.quads, ClassIcons::plainTile));
        }
        // An icon that looks different than expected is better left alone.
        if (tile.stream().allMatch(ItemQuads::isEmpty)) return;
        for (int i = 0; i < tile.size(); i++) state.layers[i].quads = tile.get(i);
        // Otherwise the game would reuse its image of the whole icon.
        state.appendModelIdentityElement(ClassIcons.class);
        tiles.put(stack, Optional.ofNullable(FlatQuads.visibleBounds(state)));
    }

    /** Without the class symbol and without its shadow, which is part of the texture of the tile. */
    private static ItemQuads plainTile(ItemQuads icon) {
        List<BakedQuad> tile = new ArrayList<>();
        for (BakedQuad quad : icon.all()) {
            // Every layer of a flat icon counts as tinted, but only the first has a colour.
            if (quad.materialInfo().tintIndex() != 0) continue;
            tile.add(quad);
            if (quad.direction() == Direction.SOUTH) tile.addAll(FlatQuads.withoutShadow(quad));
        }
        return ItemQuads.split(tile);
    }

    /** After all tiles, so that no tile covers a part of a weapon. */
    public static void afterSlots(AbstractContainerScreen<?> screen, GuiGraphicsExtractor context) {
        if (tiles.isEmpty()) return;
        for (Slot slot : screen.getMenu().slots) {
            FlatQuads.Bounds tile = hasWeapon(slot) ? tiles.getOrDefault(slot.getItem(), Optional.empty()).orElse(null) : null;
            if (tile == null) continue;
            ItemStack weapon = icons.get(slot.index);
            FlatQuads.Bounds bounds = bounds(weapon);
            float scale = scale(bounds, tile);
            context.pose().pushMatrix();
            context.pose().translate(screen.leftPos + slot.x + tile.centerX() - scale * bounds.centerX(), screen.topPos + slot.y + tile.centerY() - scale * bounds.centerY());
            context.pose().scale(scale);
            context.item(weapon, 0, 0);
            context.pose().popMatrix();
        }
        tiles.clear();
    }

    /** Weapon skins come in all sizes: the ones that stick out of the tile are made to fit, the others keep their size. */
    static float scale(FlatQuads.Bounds weapon, FlatQuads.Bounds tile) {
        return Math.min(1, Math.min((tile.width() - 2 * MARGIN) / weapon.width(), (tile.height() - 2 * MARGIN) / weapon.height()));
    }

    static FlatQuads.Bounds bounds(ItemStack stack) {
        Minecraft client = Minecraft.getInstance();
        ItemStackRenderState state = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, client.level, client.player, 0);
        FlatQuads.Bounds bounds = FlatQuads.visibleBounds(state);
        return bounds != null ? bounds : new FlatQuads.Bounds(0, 0, 16, 16);
    }

    private static boolean hasWeapon(Slot slot) {
        return icons.containsKey(slot.index) && slot.hasItem() && slot.container != Minecraft.getInstance().player.getInventory();
    }

    private static Map<Integer, ItemStack> icons(TallyView view) {
        Map<Integer, ItemStack> icons = new HashMap<>();
        classSlots(view).forEach((slot, id) -> {
            CharacterInfo c = view.characters.get(id);
            String weapon = c == null ? "" : mainWeapon(view, c);
            ItemStack icon = weapon.isEmpty() ? null : icon(view, id, weapon);
            if (icon != null) icons.put(slot, icon);
        });
        return icons;
    }

    /** Until the menu has been read for the first time since the game started, the classes are probably where they were last time. */
    static Map<Integer, String> classSlots(TallyView view) {
        if (!view.menuSlots.isEmpty()) return view.menuSlots;
        Map<Integer, String> slots = new HashMap<>();
        for (CharacterInfo c : view.characters.values()) if (c.state == CharacterInfo.State.ACTIVE && c.menuSlot >= 0) slots.put(c.menuSlot, c.id);
        return slots;
    }

    /** The weapon that was held the most lately, else the first one in the hotbar. "" if there is none. */
    static String mainWeapon(TallyView view, CharacterInfo c) {
        if (!c.mainWeapon().isEmpty()) return c.mainWeapon();
        return view.sections.stream().filter(s -> s.kind() == StorageKind.INVENTORY && c.id.equals(s.character())).flatMap(s -> s.items().stream())
                .filter(i -> i.slot() >= FIRST_HOTBAR_SLOT && isWeapon(i.name())).min(Comparator.comparingInt(TallyItem::slot))
                .map(i -> WynnText.withoutVariant(i.name())).orElse("");
    }

    private static boolean isWeapon(String name) {
        WynnItem item = OwnedItems.wynnItem(name);
        return item != null && "weapon".equals(item.type);
    }

    /** The weapon as this class has it, else another copy, else as the item database has it. Null if it isn't known. */
    private static ItemStack icon(TallyView view, String character, String weapon) {
        List<TallyView.Holding> holdings = view.variants(weapon).stream().flatMap(o -> o.holdings.stream()).filter(h -> h.item().data() != null).toList();
        Optional<TallyView.Holding> own = holdings.stream().filter(h -> character.equals(h.section().character())).findFirst();
        ItemStack stack = own.or(() -> holdings.stream().findFirst()).map(h -> ItemTally.stack(h.item().data(), 0)).orElse(null);
        return stack != null ? stack : OwnedItems.wynnItem(weapon) != null ? OwnedItems.databaseIcon(weapon) : null;
    }
}
