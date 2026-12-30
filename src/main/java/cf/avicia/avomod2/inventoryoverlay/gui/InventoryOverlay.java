package cf.avicia.avomod2.inventoryoverlay.gui;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.inventoryoverlay.item.WynnItem;
import cf.avicia.avomod2.inventoryoverlay.util.Filter;
import cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils;
import cf.avicia.avomod2.inventoryoverlay.util.ItemStackBuilder;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import cf.avicia.avomod2.itemtally.ItemTally;
import cf.avicia.avomod2.itemtally.OwnedItems;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import oshi.util.tuples.Pair;

import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public class InventoryOverlay {
    public static boolean highlightSearchedString = false;
    public static boolean isInteractedWith = false;
    private static int currentPage = 1;
    private static int totalPages = 1;
    private static int sortingIndex = 0;
    /** Whether the overlay lists the player's own items instead of all items in the game. */
    public static boolean showOwned = false;
    private static int ownedSortingIndex = 0;
    private Object shownOwnedVersion = null;
    public static boolean searchLore = false;
    public static String currentSearchText = "";
    @Nullable
    private List<Pair<ItemStack, WynnItem>> items;
    private final Screen screen;
    private final int scaledWidth;
    private final int scaledHeight;
    private final int startX;
    private final Consumer<String> onSearchFieldChange;
    private final SearchTextFieldWidget searchTextFieldWidget;
    private final Checkbox searchLoreCheckbox;
    private volatile boolean hasChanged = true; // also set from the item download thread (retry callback)
    private boolean wasFetching;
    private boolean wasRenderingItems;
    @Nullable
    private RegularButtonWidget progressBarButton;
    private String shownProgress = "";
    private final int slotSize = 20;
    private final int pageControlHeight = 40;
    private static final int TAB_HEIGHT = 20;
    private final int filterHeight = 40;
    private final int overlayWidth;
    private final int overlayHeight;
    private final List<AbstractWidget> preExistingButtons;
    private final List<Pair<String, String>> sortings;
    // Created on first use, not when this class loads: a Screen captures the game's font when it is constructed, and
    // this class can load before the font exists (the filter screen then crashed on its first draw).
    private static ItemFilterGuiScreen itemFilterGuiScreen;

    private static ItemFilterGuiScreen filterScreen() {
        if (itemFilterGuiScreen == null) itemFilterGuiScreen = new ItemFilterGuiScreen();
        return itemFilterGuiScreen;
    }


    InventoryOverlay(@Nullable List<Pair<ItemStack, WynnItem>> items, Screen screen, int scaledWidth, int scaledHeight, Consumer<String> onSearchFieldChange) {
        this.items = items;
        this.screen = screen;
        this.onSearchFieldChange = onSearchFieldChange;
        this.scaledWidth = scaledWidth;
        this.scaledHeight = scaledHeight;
        this.startX = Math.max(scaledWidth / 2 + 119, 3 * scaledWidth / 4);
        this.overlayWidth = (scaledWidth - startX);
        this.overlayHeight = scaledHeight - pageControlHeight - filterHeight;
        this.searchTextFieldWidget = getSearchField(screen, scaledWidth, scaledHeight);
        this.searchLoreCheckbox = Checkbox.builder(Component.nullToEmpty(""), Minecraft.getInstance().font).pos((scaledWidth / 2) + 90, scaledHeight - 19).selected(searchLore).onValueChange((checkbox, checked) -> {
            searchLore = checked;
            hasChanged = true;
        }).build();
        this.searchLoreCheckbox.setTooltip(Tooltip.create(Component.nullToEmpty("Search Lore")));
        preExistingButtons = new ArrayList<>(Screens.getWidgets(screen));
        wasFetching = ItemsDataHandler.isCurrentlyFetchingItemData;
        sortings = List.of(new Pair<>("Rarity", "By Rarity"), new Pair<>("A-Z", "Alphabetically"), new Pair<>("Lvl↑", "By Level Ascending"), new Pair<>("Lvl↓", "By Level Descending"), new Pair<>("Type", "By Type"), new Pair<>("Filter", "By Active Filter"));
        if (items != null) {
            ensureSorted();
            updatePageCounts(items.size());
        }
    }

    public void redraw() {
        // Called every frame. Only rebuild the widgets when something actually changed; while items are loading,
        // just update the progress bar text in place instead of rebuilding everything each frame.
        // Item stacks are built in the background; pick up a newly built list (first build, or new API data) when ready.
        List<Pair<ItemStack, WynnItem>> latestItems = ItemStackBuilder.getAllItems(ItemsDataHandler.items);
        if (latestItems != items) {
            items = latestItems;
            ensureSorted();
            hasChanged = true;
        }
        boolean fetching = ItemsDataHandler.isCurrentlyFetchingItemData || (items == null && ItemStackBuilder.isBuilding());
        if (fetching != wasFetching) {
            wasFetching = fetching;
            hasChanged = true;
        }
        // Expanding (clicking the search bar) or collapsing only flips a flag, so rebuild the widgets when it changes.
        boolean renderingItems = shouldRenderItems();
        if (renderingItems != wasRenderingItems) {
            wasRenderingItems = renderingItems;
            hasChanged = true;
        }
        if (renderingItems && isShowingOwned() && OwnedItems.version() != shownOwnedVersion) {
            hasChanged = true;
        }
        if (!hasChanged) {
            if (progressBarButton != null && !shownProgress.equals(getProgressText())) {
                shownProgress = getProgressText();
                progressBarButton.setMessage(Component.nullToEmpty(shownProgress));
            }
            return;
        }
        hasChanged = false;
        progressBarButton = null;
        Screens.getWidgets(screen).clear();
        Screens.getWidgets(screen).addAll(preExistingButtons);
        Screens.getWidgets(screen).add(searchTextFieldWidget);
        Screens.getWidgets(screen).add(searchLoreCheckbox);
        if (shouldRenderItems() && ItemTally.enabled()) {
            Screens.getWidgets(screen).add(getTab("All items", "Every item in the game", false));
            Screens.getWidgets(screen).add(getTab("My items", "Items you have, in every storage AvoMod has seen", true));
        }
        if (shouldRenderItems() && isShowingOwned()) {
            addOwnedItems();
        } else if (shouldRenderItems()) {
            if (fetching) {
                shownProgress = getProgressText();
                progressBarButton = new RegularButtonWidget(scaledWidth / 2 - overlayWidth / 2, 0, overlayWidth, 20, Component.nullToEmpty(shownProgress), Component.nullToEmpty("The first load takes a while due to API limitations."), button -> {});
                Screens.getWidgets(screen).add(progressBarButton);
            }
            if (items == null) {
                if (!fetching) {
                    Screens.getWidgets(screen).add(new RegularButtonWidget(startX, ItemTally.enabled() ? TAB_HEIGHT : 0, overlayWidth, 20, Component.nullToEmpty("Error fetching items"), Component.nullToEmpty("Click here to retry"), button -> {
                        button.setMessage(Component.nullToEmpty("Retrying..."));
                        // The new data is picked up by the item check at the top of redraw() once it's built
                        ItemsDataHandler.updateItemsFromAPI(stringWynnItemMap -> hasChanged = true);
                    }));
                }
                return;
            }
            final int itemsPerRow = overlayWidth / slotSize;
            List<Pair<ItemStack, WynnItem>> filteredItems = getFilteredItems();
            updatePageCounts(filteredItems.size());
            Screens.getWidgets(screen).add(getCollapseButton());
            Screens.getWidgets(screen).add(getPrevButton());
            Screens.getWidgets(screen).add(getPageDisplayButton());
            Screens.getWidgets(screen).add(getNextButton());
            Screens.getWidgets(screen).addAll(getFilterButtons());
            final int itemsPerPage = getItemsPerPage();
            List<Pair<ItemStack, WynnItem>> currentPageItems = filteredItems.subList((currentPage - 1) * itemsPerPage, Math.min(currentPage * itemsPerPage, filteredItems.size()));
            for (int i = 0; i < currentPageItems.size(); i++) {
                ItemStack itemStack = currentPageItems.get(i).getA();
                WynnItem wynnItem = currentPageItems.get(i).getB();
                int x = startX + slotSize * (i % itemsPerRow);
                int y = pageControlHeight + (i / itemsPerRow) * slotSize;
                Screens.getWidgets(screen).add(new ItemButtonWidget(x, y, slotSize, itemStack, wynnItem));
            }
        } else if (items != null) {
            updatePageCounts(items.size());
        }
    }

    private static boolean isShowingOwned() {
        return showOwned && ItemTally.enabled();
    }

    /** Under the tabs, if there are any. */
    private int getPageButtonsY() {
        return ItemTally.enabled() ? TAB_HEIGHT : pageControlHeight / 4;
    }

    private RegularButtonWidget getTab(String name, String tooltip, boolean owned) {
        boolean active = isShowingOwned() == owned;
        return new RegularButtonWidget(owned ? startX + overlayWidth / 2 : startX, 0, overlayWidth / 2, TAB_HEIGHT, Component.nullToEmpty(active ? "§e§n" + name : "§7" + name), Component.nullToEmpty(tooltip), button -> {
            showOwned = owned;
            currentPage = 1;
            hasChanged = true;
        });
    }

    /** The "My items" tab: everything the player has that matches the search bar. */
    private void addOwnedItems() {
        shownOwnedVersion = OwnedItems.version();
        List<String> names = OwnedItems.search(currentSearchText, searchLore, ownedSortingIndex);
        updatePageCounts(names.size());
        List<AbstractWidget> widgets = Screens.getWidgets(screen);
        widgets.add(getCollapseButton());
        widgets.add(getPrevButton());
        widgets.add(getPageDisplayButton());
        widgets.add(getNextButton());
        final int y = scaledHeight - 3 * filterHeight / 4;
        String sorting = OwnedItems.SORTINGS.get(ownedSortingIndex);
        widgets.add(new RegularButtonWidget(startX, y, overlayWidth / 2, 20, Component.nullToEmpty(sorting), Component.nullToEmpty("Sorted by " + (sorting.equals("A-Z") ? "name" : sorting.toLowerCase()) + ". Click to change"), button -> {
            ownedSortingIndex = (ownedSortingIndex + 1) % OwnedItems.SORTINGS.size();
            hasChanged = true;
        }));
        widgets.add(new RegularButtonWidget(startX + overlayWidth / 2, y, overlayWidth - overlayWidth / 2, 20, Component.nullToEmpty("Scanned"), Component.nullToEmpty("Which storages have been scanned, and when"), button -> OwnedItems.openOverview(screen)));
        if (names.isEmpty()) {
            String text = !OwnedItems.loaded() ? "Loading..." : currentSearchText.isBlank() ? "Nothing scanned yet" : "None found";
            widgets.add(new RegularButtonWidget(startX, pageControlHeight + 4, overlayWidth, 20, Component.nullToEmpty("§7" + text), Component.nullToEmpty("Items are scanned while you play: your inventory by itself, storages when you open them. Click to see what has been scanned."), button -> OwnedItems.openOverview(screen)));
            return;
        }
        final int itemsPerRow = overlayWidth / slotSize, itemsPerPage = getItemsPerPage();
        List<String> page = names.subList((currentPage - 1) * itemsPerPage, Math.min(currentPage * itemsPerPage, names.size()));
        for (int i = 0; i < page.size(); i++) {
            widgets.add(new OwnedItemWidget(startX + slotSize * (i % itemsPerRow), pageControlHeight + (i / itemsPerRow) * slotSize, slotSize, page.get(i)));
        }
    }

    private String getProgressText() {
        String progress = ItemsDataHandler.itemFetchProgress;
        if (!ItemsDataHandler.isCurrentlyFetchingItemData) {
            return "Preparing items...";
        }
        return progress == null || progress.isBlank() ? "Loading items..." : progress; // never show an empty bar
    }

    public InteractionResult onMouseScroll(double mouseX, double mouseY, double verticalAmount) {
        if (Minecraft.getInstance().gui.screen() != screen) return InteractionResult.SUCCESS; // a panel is open on top of it
        if (mouseX > startX && mouseX < scaledWidth && mouseY > 0 && mouseY < scaledHeight) {
            if (verticalAmount < 0) {
                nextPage();
            } else {
                previousPage();
            }
            AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
            return InteractionResult.FAIL; // Prevent other scroll events from triggering
        }
        return InteractionResult.SUCCESS;
    }

    public void renderBackground(GuiGraphicsExtractor drawContext) {
        final int backgroundColor = new Color(0, 0, 0, 150).getRGB();
        drawContext.fill(startX, 0, scaledWidth, scaledHeight, backgroundColor);
    }

    public boolean shouldRenderItems() {
        return isInteractedWith && !ConfigsHandler.getConfigBoolean("onlySearchBar");
    }

    private int getItemsPerPage() {
        final int itemsPerRow = overlayWidth / slotSize;
        final int itemsPerColumn = overlayHeight / slotSize;
        return itemsPerRow * itemsPerColumn;
    }

    private void nextSorting() {
        sortingIndex = (sortingIndex + 1) % sortings.size();
        updateSort();
    }
    private void previousSorting() {
        sortingIndex--;
        if (sortingIndex < 0) {
            sortingIndex = sortings.size() - 1;
        }
        updateSort();
    }

    private List<Pair<ItemStack, WynnItem>> getFilteredItems() {
        List<Pair<ItemStack, WynnItem>> filteredItems = new ArrayList<>();
        if (items == null) {
            return filteredItems;
        }
        filteredItems = items.stream().filter(itemStack -> itemStack.getB().requirements.level >= filterScreen().levelMin && itemStack.getB().requirements.level <= filterScreen().levelMax).toList();
        filteredItems = filteredItems.stream().filter(itemStack -> InventoryOverlayUtils.itemMatches(itemStack.getA(), InventoryOverlay.currentSearchText, InventoryOverlay.searchLore)).toList();
        for (Filter filter : filterScreen().getItemFilters()) {
            if (filter.value.isEmpty()) {
                continue;
            }
            switch (filter.getOption()) {
                case "type" -> {
                    switch (filter.comparator) {
                        case EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().isOfType(filter.value)).toList();
                        case NOT_EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> !itemStackWynnItemPair.getB().isOfType(filter.value)).toList();
                    }
                }
                case "tier" -> {
                    switch (filter.comparator) {
                        case EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().tier != null && itemStackWynnItemPair.getB().tier.equals(filter.value)).toList();
                        case NOT_EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().tier != null && !itemStackWynnItemPair.getB().tier.equals(filter.value)).toList();
                    }
                }
                case "restriction" -> {
                    switch (filter.comparator) {
                        case EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().restrictions != null && itemStackWynnItemPair.getB().restrictions.equals(filter.value)).toList();
                        case NOT_EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().restrictions != null && !itemStackWynnItemPair.getB().restrictions.equals(filter.value)).toList();
                    }
                }
                case "majorId" -> {
                    switch (filter.comparator) {
                        case EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().hasMajorId(filter.value)).toList();
                        case NOT_EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> !itemStackWynnItemPair.getB().hasMajorId(filter.value)).toList();
                    }
                }
                case "profession" -> {
                    switch (filter.comparator) {
                        case EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().getProfessions().contains(filter.value)).toList();
                        case NOT_EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> !itemStackWynnItemPair.getB().getProfessions().contains(filter.value)).toList();
                    }
                }
                case "identification", "base" -> {
                    switch (filter.comparator) {
                        case EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().hasIdentification(filter.value)).toList();
                        case NOT_EXISTS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> !itemStackWynnItemPair.getB().hasIdentification(filter.value)).toList();
                        case LT ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().hasIdentification(filter.value) && itemStackWynnItemPair.getB().getMaxIdentificationValue(filter.value) < filter.constant).toList();
                        case LTE ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().hasIdentification(filter.value) && itemStackWynnItemPair.getB().getMaxIdentificationValue(filter.value) <= filter.constant).toList();
                        case GT ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().hasIdentification(filter.value) && itemStackWynnItemPair.getB().getMaxIdentificationValue(filter.value) > filter.constant).toList();
                        case GTE ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().hasIdentification(filter.value) && itemStackWynnItemPair.getB().getMaxIdentificationValue(filter.value) >= filter.constant).toList();
                        case EQUALS ->
                                filteredItems = filteredItems.stream().filter(itemStackWynnItemPair -> itemStackWynnItemPair.getB().hasIdentification(filter.value) && itemStackWynnItemPair.getB().getMaxIdentificationValue(filter.value) == filter.constant).toList();
                    }
                    if (filter.comparator != cf.avicia.avomod2.inventoryoverlay.util.Comparator.NOT_EXISTS) {
                        filteredItems = filteredItems.stream().sorted((o1, o2) -> o2.getB().getMaxIdentificationValue(filter.value) - o1.getB().getMaxIdentificationValue(filter.value)).toList();
                        sortingIndex = 5;
                    }
                }
            }
        }
        return filteredItems;
    }

    // The item list is shared between screens (cached in ItemStackBuilder) and sorted in place, so remember which list
    // is already in which order. Sorting ~6800 items from scratch is the slowest part of opening a screen.
    private static List<Pair<ItemStack, WynnItem>> sortedList = null;
    private static int sortedIndex = -1;

    /** Sorts {@code items} for the currently selected sorting. Also called on the item builder thread for new data. */
    public static synchronized void sortForCurrentSorting(List<Pair<ItemStack, WynnItem>> items) {
        sortItems(items, sortingIndex);
        sortedList = items;
        sortedIndex = sortingIndex;
    }

    private static synchronized boolean isSortedForCurrentSorting(List<Pair<ItemStack, WynnItem>> items) {
        return items == sortedList && sortingIndex == sortedIndex;
    }

    private void ensureSorted() {
        if (items != null && !isSortedForCurrentSorting(items)) {
            updateSort();
        }
    }

    private void updateSort() {
        if (items == null) {
            return;
        }
        sortForCurrentSorting(items);
        hasChanged = true;
    }

    private static void sortItems(List<Pair<ItemStack, WynnItem>> items, int sortingIndex) {
        // Always make sure items are secondarily sorted by level
        items.sort(Comparator.comparing(o -> -o.getB().requirements.level));
        switch (sortingIndex) {
            case 0 -> {
                items.sort(Comparator.comparing(itemStackWynnItemPair -> itemStackWynnItemPair.getB().getItemTypeValue()));
                items.sort(Comparator.comparing(itemStackWynnItemPair -> itemStackWynnItemPair.getB().getRarityValue()));
            }
            case 1 ->
                    items.sort(Comparator.comparing(itemStackWynnItemPair -> itemStackWynnItemPair.getA().getHoverName().getString()));
            case 2 ->
                    items.sort(Comparator.comparing(itemStackWynnItemPair -> itemStackWynnItemPair.getB().requirements.level));
            case 3 ->
                    items.sort(Comparator.comparing(itemStackWynnItemPair -> -itemStackWynnItemPair.getB().requirements.level));
            case 4 ->
                    items.sort(Comparator.comparing(itemStackWynnItemPair -> itemStackWynnItemPair.getB().getItemTypeValue()));
        }
    }

    private void updatePageCounts(int itemAmount) {
        totalPages = itemAmount / getItemsPerPage() + 1;
        if (currentPage > totalPages) {
            currentPage = 1;
        }
    }

    private RegularButtonWidget getCollapseButton() {
        return new RegularButtonWidget(startX - 20, pageControlHeight / 4, 20, 20, Component.nullToEmpty("§c→|"), Component.nullToEmpty("Collapse Overlay"), button -> {
            isInteractedWith = false;
            hasChanged = true;
            redraw();
        });
    }
    private RegularButtonWidget getPrevButton() {
        return new RegularButtonWidget(startX, getPageButtonsY(), overlayWidth / 4, pageControlHeight / 2, Component.nullToEmpty("< Prev"), button -> {
            previousPage();
        });
    }

    private void previousPage() {
        currentPage--;
        if (currentPage < 1) {
            currentPage = totalPages;
        }
        hasChanged = true;
    }

    private RegularButtonWidget getNextButton() {
        return new RegularButtonWidget(startX + 3 * overlayWidth / 4, getPageButtonsY(), overlayWidth / 4, pageControlHeight / 2, Component.nullToEmpty("Next >"), button -> {
            nextPage();
        });
    }

    private void nextPage() {
        currentPage++;
        if (currentPage > totalPages) {
            currentPage = 1;
        }
        hasChanged = true;
    }

    private RegularButtonWidget getPageDisplayButton() {
        return new RegularButtonWidget(startX + overlayWidth / 4, getPageButtonsY(), overlayWidth / 2, pageControlHeight / 2, Component.nullToEmpty(String.format("Page %d/%d", currentPage, totalPages)), button -> {
        });
    }

    private List<RegularButtonWidget> getFilterButtons() {
        List<RegularButtonWidget> filterButtons = new ArrayList<>();
        final int y = scaledHeight - 3 * filterHeight / 4;
        filterButtons.add(new RegularButtonWidget(startX, y, overlayWidth / 4, 20, Component.nullToEmpty(sortings.get(sortingIndex).getA()), Component.nullToEmpty("Sort " + sortings.get(sortingIndex).getB()), button -> {
            nextSorting();
        }, button -> {
            previousSorting();
        }));
        filterButtons.add(new RegularButtonWidget(startX + overlayWidth / 4, y, overlayWidth / 2, 20, Component.nullToEmpty("Clear Filters"), Component.nullToEmpty("Clear Filters"), button -> {
            filterScreen().clearFilters();
            hasChanged = true;
        }));
        filterButtons.add(new RegularButtonWidget(scaledWidth - overlayWidth / 4, y, overlayWidth / 4, 20, Component.nullToEmpty("Filters"), Component.nullToEmpty("Open Filter Menu"), button -> {
            filterScreen().open(screen);
        }));
        return filterButtons;
    }

    private SearchTextFieldWidget getSearchField(Screen screen, int scaledWidth, int scaledHeight) {
        final int HEIGHT = 20;
        final int WIDTH = 180;
        SearchTextFieldWidget searchTextFieldWidget;
        searchTextFieldWidget = new SearchTextFieldWidget(screen.getFont(), (scaledWidth / 2) - WIDTH / 2, scaledHeight - HEIGHT - 1, WIDTH, HEIGHT, Component.nullToEmpty(currentSearchText));
        searchTextFieldWidget.setMaxLength(1000);
        searchTextFieldWidget.setValue(currentSearchText);
        searchTextFieldWidget.setResponder(s -> {
            hasChanged = true;
            onSearchFieldChange.accept(s);
        });
        ScreenKeyboardEvents.beforeKeyPress(screen).register((screen1, keyInput) -> {
            if (searchTextFieldWidget.canConsumeInput() && Minecraft.getInstance().options.keyInventory.matches(keyInput)) {
                AvoMod2Client.cancelContainerClose = true;
            }
        });
        ScreenMouseEvents.beforeMouseClick(screen).register((screen1, click) -> {
            if (searchTextFieldWidget.canConsumeInput() && !searchTextFieldWidget.isMouseOver(click.x(), click.y())) {
                searchTextFieldWidget.setFocused(false);
            }
        });
        return searchTextFieldWidget;
    }
}
