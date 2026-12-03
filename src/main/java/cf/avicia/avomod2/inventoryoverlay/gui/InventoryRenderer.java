package cf.avicia.avomod2.inventoryoverlay.gui;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import cf.avicia.avomod2.inventoryoverlay.util.ItemStackBuilder;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.ActionResult;
import net.minecraft.util.collection.DefaultedList;

import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class InventoryRenderer {
    private static InventoryOverlay inventoryOverlay;

    public static void init(Screen screen, int scaledWidth, int scaledHeight) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("itemOverlay")) return;
        try {
            inventoryOverlay = new InventoryOverlay(ItemStackBuilder.getAllItems(ItemsDataHandler.items), screen, scaledWidth, scaledHeight, s -> {
                InventoryOverlay.currentSearchText = s;
                updateHighlightedSlots();
            });
            inventoryOverlay.redraw();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static final Set<Integer> highlightedSlots = new HashSet<>();

    /** Slot ids the current search highlights (for tests). */
    public static Set<Integer> highlightedSlotIds() {
        return Set.copyOf(highlightedSlots);
    }

    public static void render(Screen screen1, MinecraftClient client, DrawContext drawContext, int scaledWidth, int scaledHeight) {
        if (ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("itemOverlay")) return;
        if (client.player == null) {
            return;
        }
        updateHighlightedSlots();
        List<Slot> slots = client.player.currentScreenHandler.slots;
        final int slotSize = 18;

        final int searchMissColor = new Color(0, 0, 0, 150).getRGB();
        drawContext.getMatrices().pushMatrix();
//        drawContext.getMatrices().translate(0.0, 0.0, 358F);
        int screenX = ((HandledScreen<?>) screen1).x;
        int screenY = ((HandledScreen<?>) screen1).y;
        highlightMatchingSLots(drawContext, slots, screenX, screenY, slotSize, searchMissColor);
        drawContext.getMatrices().popMatrix();
        if (inventoryOverlay.shouldRenderItems()) {
//            inventoryOverlay.renderBackground(drawContext);
            inventoryOverlay.redraw();
        }
    }

    public static ActionResult onMouseScroll(double mouseX, double mouseY, double verticalAmount) {
        if (inventoryOverlay != null && inventoryOverlay.shouldRenderItems()) {
            return inventoryOverlay.onMouseScroll(mouseX, mouseY, verticalAmount);
        }
        return ActionResult.SUCCESS;
    }

    private static void highlightMatchingSLots(DrawContext drawContext, List<Slot> slots, int screenX, int screenY, int slotSize, int searchMissColor) {
        if (!InventoryOverlay.highlightSearchedString) {
            return;
        }
        for (Slot slot : slots) {
            int x = slot.x + screenX - 1;
            int y = slot.y + screenY - 1;
            if (!highlightedSlots.contains(slot.id)) {
                drawContext.fill(x, y, x + slotSize, y + slotSize, searchMissColor);
            }
        }
    }

    // Which stack each slot had when it was last checked. Matching can build the item's full tooltip (lore search,
    // roll search), which is far too slow to redo for every slot on every frame, so a slot is only re-checked when
    // its stack is replaced or the search changes.
    private static final Map<Integer, ItemStack> checkedStacks = new HashMap<>();
    private static String checkedSearchKey = "";

    public static void updateHighlightedSlots() {
        if (MinecraftClient.getInstance().player == null) return;
        ScreenHandler handler = MinecraftClient.getInstance().player.currentScreenHandler;
        String searchKey = InventoryOverlay.currentSearchText + '\u0000' + InventoryOverlay.searchLore + '\u0000'
                + InventoryOverlay.highlightSearchedString + '\u0000' + System.identityHashCode(handler);
        if (!searchKey.equals(checkedSearchKey)) {
            checkedSearchKey = searchKey;
            checkedStacks.clear();
            highlightedSlots.clear();
        }
        if (InventoryOverlay.currentSearchText.isEmpty()) return;
        for (Slot slot : handler.slots) {
            ItemStack stack = slot.getStack();
            if (checkedStacks.get(slot.id) == stack) continue; // same stack object as last check: result unchanged
            checkedStacks.put(slot.id, stack);
            boolean matches = InventoryOverlayUtils.itemMatches(stack, InventoryOverlay.currentSearchText, InventoryOverlay.searchLore,
                    // Roll terms like "walk speed>80%" only apply with lore search on and the search bar double-clicked
                    InventoryOverlay.searchLore && InventoryOverlay.highlightSearchedString);
            if (matches) highlightedSlots.add(slot.id);
            else highlightedSlots.remove(slot.id);
        }
    }
}
