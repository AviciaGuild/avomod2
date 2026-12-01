package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay;
import cf.avicia.avomod2.inventoryoverlay.item.IconValue;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import net.minecraft.component.ComponentChanges;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import oshi.util.tuples.Pair;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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

    /** Starts building item stacks for {@code items} in the background, unless already built or being built. */
    public static synchronized void prebuild(@Nullable Map<String, WynnItem> items) {
        if (items == null || items == cachedSource || items == buildingSource) {
            return;
        }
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

    public static boolean isBuilding() {
        return buildingSource != null;
    }

    public static ItemStack buildItem(String name, WynnItem wynnItem) {
        ComponentChanges.Builder builder = ComponentChanges.builder();
        builder.add(DataComponentTypes.CUSTOM_NAME, wynnItem.getFormattedDisplayName(name));
        builder.add(DataComponentTypes.LORE, new LoreComponent(wynnItem.getLore()));
//        builder.add(DataComponentTypes.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        try {
            ItemStack result = getBaseItem(wynnItem);
            result.applyChanges(builder.build());
            return result;
        } catch (Exception e) {
            e.printStackTrace();
            ItemStack placeholderItemStack = new ItemStack(RegistryEntry.of(Item.byRawId(2)));
            placeholderItemStack.applyChanges(builder.build());
            return placeholderItemStack;
        }
    }

    private static ItemStack getBaseItem(WynnItem wynnItem) {
        ItemStack result = new ItemStack(RegistryEntry.of(Item.byRawId(1)));
        if (wynnItem.icon != null) {
            switch (wynnItem.icon.format) {
                case "attribute" -> {
                    IconValue value = wynnItem.icon.getMap();
                    result = new ItemStack(Registries.ITEM.get(Identifier.of(value.id)));
                    try {
                        result.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(value.customModelData.rangeDispatch, List.of(), List.of(), List.of()));
                    } catch (Exception ignored) {
                        // If the model breaks it should not break the rest of the features, the api seems broken atm
                    }
                }
                case "legacy" -> {
                    result = new ItemStack(Registries.ITEM.get(Identifier.of("minecraft:" + InventoryOverlayUtils.legacyNameMap.getOrDefault(wynnItem.icon.getString(), "stone"))));
                }
                case "skin" -> {
                    result = new ItemStack(Registries.ITEM.get(Identifier.of("minecraft:player_head")));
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
                result = new ItemStack(Registries.ITEM.get(Identifier.of("minecraft:" + itemId)));
                if (wynnItem.armourColor != null) {
                    try {
                        result.set(DataComponentTypes.DYED_COLOR, new DyedColorComponent(InventoryOverlayUtils.parseRGB(wynnItem.armourColor).getRGB()));
                    } catch (Exception e) {
                        // Skip dye if parsing fails
                    }
                }
            } catch (Exception e) {
                result = new ItemStack(Registries.ITEM.get(Identifier.of("minecraft:diamond_chestplate")));
            }
        }
        if (result.toString().contains("minecraft:air")) {
            result = new ItemStack(RegistryEntry.of(Item.byRawId(1)));
        }
        return result;
    }
}
