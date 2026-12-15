package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay;
import cf.avicia.avomod2.inventoryoverlay.item.IconValue;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import oshi.util.tuples.Pair;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;

public class ItemStackBuilder {

    // Building ItemStacks for every Wynncraft item takes ~300-500ms, so it is done on a background thread as soon as
    // item data is available (see prebuild) instead of on the render thread when a screen opens.
    private static volatile List<Pair<ItemStack, WynnItem>> cachedItems = null;
    private static volatile Map<String, WynnItem> cachedSource = null;
    private static volatile Map<String, WynnItem> buildingSource = null;
    private static final ExecutorService BUILDER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "AvoMod2 item builder");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * Non-blocking. Returns the most recently built item list (possibly for older data, or null if nothing has been
     * built yet) and starts a background build for {@code items} if it isn't built yet.
     */
    @Nullable
    public static List<Pair<ItemStack, WynnItem>> getAllItems(@Nullable Map<String, WynnItem> items) {
        prebuild(items);
        return cachedItems;
    }

    // Item data that arrived before a world was loaded. Item stacks can only be created once the item components are
    // bound, which 26.x does when a world's registries load, so the build waits for that (see onTick).
    private static volatile Map<String, WynnItem> pendingSource = null;

    /** Starts building item stacks for {@code items} in the background, unless already built or being built. */
    public static synchronized void prebuild(@Nullable Map<String, WynnItem> items) {
        if (items == null || items == cachedSource || items == buildingSource) {
            return;
        }
        if (!Items.STONE.builtInRegistryHolder().areComponentsBound()) {
            pendingSource = items;
            return;
        }
        pendingSource = null;
        buildingSource = items;
        BUILDER.execute(() -> {
            List<Pair<ItemStack, WynnItem>> itemStacks = new ArrayList<>();
            try {
                for (Map.Entry<String, WynnItem> wynnItem : items.entrySet()) {
                    itemStacks.add(new Pair<>(ItemStackBuilder.buildItem(wynnItem.getKey(), wynnItem.getValue()), wynnItem.getValue()));
                }
                // Sort here too, so the first screen opened with this data doesn't have to
                InventoryOverlay.sortForCurrentSorting(itemStacks);
            } catch (Exception e) {
                e.printStackTrace();
            }
            synchronized (ItemStackBuilder.class) {
                // Publish unless newer data was queued meanwhile (that build runs next and will publish instead)
                if (buildingSource == items || cachedItems == null) {
                    cachedItems = itemStacks;
                    cachedSource = items;
                }
                if (buildingSource == items) {
                    buildingSource = null;
                }
            }
        });
    }

    /** Called every client tick: starts a build that was waiting for the item components to be bound. */
    public static void onTick() {
        Map<String, WynnItem> pending = pendingSource;
        if (pending != null) prebuild(pending);
    }

    public static boolean isBuilding() {
        return buildingSource != null;
    }

    public static ItemStack buildItem(String name, WynnItem wynnItem) {
        DataComponentPatch.Builder builder = DataComponentPatch.builder();
        builder.set(DataComponents.CUSTOM_NAME, wynnItem.getFormattedDisplayName(name));
        builder.set(DataComponents.LORE, new ItemLore(wynnItem.getLore()));
//        builder.add(DataComponentTypes.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        try {
            ItemStack result = getBaseItem(wynnItem);
            result.applyComponentsAndValidate(builder.build());
            return result;
        } catch (Exception e) {
            e.printStackTrace();
            ItemStack placeholderItemStack = new ItemStack(Holder.direct(Item.byId(2)));
            placeholderItemStack.applyComponentsAndValidate(builder.build());
            return placeholderItemStack;
        }
    }

    private static ItemStack getBaseItem(WynnItem wynnItem) {
        ItemStack result = new ItemStack(Holder.direct(Item.byId(1)));
        if (wynnItem.icon != null) {
            switch (wynnItem.icon.format) {
                case "attribute" -> {
                    IconValue value = wynnItem.icon.getMap();
                    result = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(value.id)));
                    try {
                        result.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(value.customModelData.rangeDispatch, List.of(), List.of(), List.of()));
                    } catch (Exception ignored) {
                        // If the model breaks it should not break the rest of the features, the api seems broken atm
                    }
                }
                case "legacy" -> {
                    result = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:" + InventoryOverlayUtils.legacyNameMap.getOrDefault(wynnItem.icon.getString(), "stone"))));
                }
                case "skin" -> {
                    result = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:player_head")));
                    SkinUtils.setPlayerHeadFromUUID(result, wynnItem.icon.getString());
                }
            }
        } else if (wynnItem.type != null && wynnItem.type.equals("armour")) {
            try {
                String itemId;
                if (wynnItem.armourMaterial != null && wynnItem.subType != null) {
                    String material = wynnItem.armourMaterial.equals("chain") ? "chainmail" : wynnItem.armourMaterial;
                    itemId = material + "_" + wynnItem.subType;
                } else {
                    itemId = "diamond_chestplate"; // Safe fallback
                }
                result = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:" + itemId)));
                if (wynnItem.armourColor != null) {
                    try {
                        result.set(DataComponents.DYED_COLOR, new DyedItemColor(InventoryOverlayUtils.parseRGB(wynnItem.armourColor).getRGB()));
                    } catch (Exception e) {
                        // Skip dye if parsing fails
                    }
                }
            } catch (Exception e) {
                result = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:diamond_chestplate")));
            }
        }
        if (result.toString().contains("minecraft:air")) {
            result = new ItemStack(Holder.direct(Item.byId(1)));
        }
        return result;
    }
}
