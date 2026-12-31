package cf.avicia.avomod2.itemtally;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost.WynnClass;
import cf.avicia.avomod2.utils.WynnChat;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Keeps track of every item the account has, from what the player sees while playing: the inventory, and storages when
 * they are opened. It never opens or clicks anything itself. Saved in avomod/&lt;account&gt;/items, never sent anywhere.
 * <p>
 * The game thread only notices changes and hands over the stacks; reading, comparing and saving them happens on a
 * thread of its own, which publishes a {@link TallyView} for the UI.
 */
public final class ItemTally {
    private static final int TOP_ROWS_END_FROM_BOTTOM = 36; // a menu's own slots come before the player's 36
    private static final int PAGE_ITEMS = 45, PREVIOUS_PAGE_SLOT = 51, NEXT_PAGE_SLOT = 52;
    private static final int MENU_SETTLE_TICKS = 3, INVENTORY_SETTLE_TICKS = 10, SAME_ITEMS_TICKS = 20, PAGE_SET_TICKS = 4, JOIN_SETTLE_TICKS = 30;
    private static final int TICKS_PER_SECOND = 20, PLAYED_REPORT_SECONDS = 60, FINISH_TRADE_TICKS = 40;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "AvoMod2 item tally");
        thread.setDaemon(true);
        return thread;
    });

    // Only touched on the worker thread
    private static TallyRecorder recorder = null;
    private static TallyStore store = null;
    private static long lastSave = 0;

    private static volatile TallyView view = TallyView.EMPTY;
    /** Stacks are replaced, not changed, when their item changes, so each has to be read only once. */
    private static final Map<ItemStack, ItemData> READ = Collections.synchronizedMap(new WeakHashMap<>());

    // Only touched on the game thread
    private static boolean started = false;
    private static boolean inWorld = false;
    private static String character = null;
    private static int characterTicks = 0;
    private static final Watch inventoryWatch = new Watch(), menuWatch = new Watch();
    private static AbstractContainerMenu openMenu = null;
    private static MenuKind menuKind = null;
    private static int openedId = -1;
    private static int opening = 0;
    private static String position = null;
    private static int tradeSlot = -1;
    private static int nextTradeSlot = -1;
    private static String shownPage = "", capturedPage = "";
    private static int lastSlotSet = -1, beforeLastSlotSet = -1;
    /** Ticks since a page was completed without any items in between, or -1. */
    private static int pageSetTicks = -1;
    private static ItemStack[] capturedItems = new ItemStack[0];
    /** The open menu as it was before any click: a click takes the item out of its slot before it is sent. */
    private static List<SeenStack> capturedContents = null;
    private static int finishTradesIn = -1;
    private static int ticks = 0;
    private static int secondsPlayed = 0;
    private static final Map<String, Long> weapons = new HashMap<>();
    private static String weaponClass = null;
    private static boolean classReported = false;
    private static final Map<ItemStack, String[]> WEAPONS = new WeakHashMap<>();

    /** Notices when a set of slots stops changing. */
    private static final class Watch {
        private long signature = 0, captured = 0;
        private int stableTicks = 0;

        void update(long now) {
            if (now == signature) {
                stableTicks++;
            } else {
                signature = now;
                stableTicks = 0;
            }
        }

        boolean changed() {
            return signature != captured;
        }

        void markCaptured() {
            captured = signature;
        }

        void reset() {
            signature = captured = 0;
            stableTicks = 0;
        }
    }

    private ItemTally() {}

    public static boolean enabled() {
        return ConfigsHandler.getConfigBoolean("itemTally") && !ConfigsHandler.getConfigBoolean("disableAll");
    }

    public static TallyView view() {
        return view;
    }

    private static void run(Runnable task) {
        WORKER.execute(() -> {
            try {
                task.run();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private static void start() {
        started = true;
        Path folder = Minecraft.getInstance().gameDirectory.toPath().resolve(ConfigsHandler.getConfigPath("items").replace(".json", ""));
        run(() -> {
            store = new TallyStore(folder);
            recorder = new TallyRecorder(store.load(), System.currentTimeMillis());
            publish();
        });
    }

    private static void publish() {
        view = new TallyView(recorder.tally, true);
    }

    // --------------------------------------------------------------------------------------------- game thread

    public static void onTick() {
        Minecraft client = Minecraft.getInstance();
        if (!enabled() || client.player == null || client.level == null || onBetaServer(client)) {
            if (inWorld) left();
            return;
        }
        if (!started) start();
        if (!inWorld) {
            inWorld = true;
            long now = System.currentTimeMillis();
            run(() -> recorder.joined(now));
        }
        ticks++;
        watchCharacter(client);
        watchMenu(client);
        if (ticks % TICKS_PER_SECOND == 0) everySecond(client);
        if (finishTradesIn >= 0 && finishTradesIn-- == 0) {
            capture(client, false);
            String id = character;
            long now = System.currentTimeMillis();
            run(() -> {
                recorder.finishTrades(id, now);
                publish();
            });
        }
    }

    /** The beta server has items of its own. */
    private static boolean onBetaServer(Minecraft client) {
        return client.getCurrentServer() != null && client.getCurrentServer().ip.toLowerCase(Locale.ROOT).contains("beta");
    }

    private static void left() {
        reportPlayed();
        inWorld = false;
        character = null;
        openMenu = null;
        menuKind = null;
        openedId = -1;
        finishTradesIn = -1;
        inventoryWatch.reset();
        menuWatch.reset();
        run(() -> store.save(recorder.tally));
    }

    /** The class being played, from the first line of the Character Info compass. */
    private static void watchCharacter(Minecraft client) {
        List<Slot> slots = client.player.inventoryMenu.slots;
        String id = characterId(slots.get(TallyRecorder.COMPASS_SLOT).getItem());
        if (id == null ? character != null : !id.equals(character)) {
            reportPlayed();
            character = id;
            characterTicks = 0;
            classReported = false;
            inventoryWatch.reset();
        }
        if (id == null) return;
        characterTicks++;
        long signature = 1;
        for (int i = TallyRecorder.FIRST_INVENTORY_SLOT; i <= TallyRecorder.CONTENT_BOOK_SLOT; i++) signature = add(signature, slots.get(i).getItem());
        inventoryWatch.update(signature);
        boolean settled = inventoryWatch.stableTicks >= INVENTORY_SETTLE_TICKS && characterTicks >= JOIN_SETTLE_TICKS;
        if (inventoryWatch.changed() && settled && client.player.containerMenu.getCarried().isEmpty()) capture(client, false);
    }

    private static String characterId(ItemStack compass) {
        ItemLore lore = compass.get(DataComponents.LORE);
        if (lore == null || lore.lines().isEmpty()) return null;
        String id = WynnText.plain(lore.lines().getFirst().getString());
        return id.matches("[a-z0-9]{8}") ? id : null;
    }

    private static void watchMenu(Minecraft client) {
        AbstractContainerMenu menu = client.player.containerMenu;
        if (openMenu != null && menu != openMenu) {
            // Closed. The last change may not have settled yet, but if the page was already known it is safe to keep.
            boolean samePage = pageButtons().equals(capturedPage) && capturedItems.length > 0;
            // A click on a button puts it on the cursor for a moment, until the server answers. Only in a storage that
            // items can be taken from has one on the cursor really left its slot.
            boolean clicked = !openMenu.getCarried().isEmpty() && !holdsLooseItems(menuKind);
            if (menuWatch.changed() && samePage && !clicked && menu.getCarried().isEmpty()) capture(client, true);
            openMenu = null;
            menuKind = null;
        }
        if (openMenu == null) {
            if (menu.containerId == 0 || menu.containerId != openedId || pendingKind == null) return;
            openMenu = menu;
            menuKind = pendingKind;
            opening = pendingOpening;
            position = pendingPosition;
            tradeSlot = pendingTradeSlot;
            menuWatch.reset();
            shownPage = capturedPage = "";
            capturedItems = new ItemStack[0];
            capturedContents = null;
            lastSlotSet = beforeLastSlotSet = pageSetTicks = -1;
        }
        menuWatch.update(menuSignature());
        if (pageSetTicks >= 0 && ++pageSetTicks > PAGE_SET_TICKS) capturePage(client);
        // A storage opens with everything in it, and the player may scroll on right away.
        int settleTicks = capturedItems.length == 0 && lastSlotSet < 0 && pageButtons().contains("Page ") ? 1 : MENU_SETTLE_TICKS;
        if (!menuWatch.changed() || menuWatch.stableTicks < settleTicks || !menu.getCarried().isEmpty()) return;
        // When turning a page, the page buttons change a moment before the items do.
        shownPage = pageButtons();
        boolean oldItems = !shownPage.equals(capturedPage) && capturedItems.length > 0 && Arrays.equals(capturedItems, storedItems());
        if (oldItems && menuWatch.stableTicks < SAME_ITEMS_TICKS) return;
        capture(client, true);
    }

    private static long menuSignature() {
        long signature = 1;
        int top = topSlots(openMenu);
        for (int i = 0; i < top; i++) signature = add(signature, openMenu.slots.get(i).getItem());
        return signature;
    }

    /**
     * The server changed a slot. Scrolling with Wynntils sends several clicks per page, which keep a button on the cursor
     * and get answered with the same button again, so a page may never settle before the next one comes. But the server
     * always sends a page in this order: its items (those that differ), the previous button, the next button. After that
     * the page is complete.
     */
    public static void onSlotSet(int containerId, int slot) {
        if (!enabled() || !inWorld || openMenu == null || menuKind == null || openMenu.containerId != containerId) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.player.containerMenu != openMenu || menuKind.storage == null || !menuKind.storage.hasPages) return;
        boolean lastOfPage = slot == NEXT_PAGE_SLOT && lastSlotSet == PREVIOUS_PAGE_SLOT, hadItems = beforeLastSlotSet >= 0 && beforeLastSlotSet < PAGE_ITEMS;
        beforeLastSlotSet = lastSlotSet;
        lastSlotSet = slot;
        if (slot < PAGE_ITEMS) pageSetTicks = -1;
        if (!lastOfPage) return;
        if (hadItems) capturePage(client);
        else pageSetTicks = 0; // The same items as the page before, or only two buttons and the items are yet to come.
    }

    private static void capturePage(Minecraft client) {
        pageSetTicks = -1;
        // An item on the cursor is missing from its slot, so wait until it's put down. A page button there is fine.
        ItemStack carried = openMenu.getCarried();
        if (!carried.isEmpty() && !WynnText.plain(carried.getHoverName().getString()).startsWith("Page ")) return;
        // Turning around while a page is on its way can leave the buttons of two different pages.
        int previous = pageNumber(PREVIOUS_PAGE_SLOT), next = pageNumber(NEXT_PAGE_SLOT);
        if (previous < 0 && next < 0 || previous > 0 && next > 0 && next != previous + 2) return;
        shownPage = pageButtons();
        // Also if this page was recorded already: what is complete now replaces what may not have been.
        menuWatch.update(menuSignature());
        if (menuWatch.changed()) capture(client, true);
    }

    private static boolean holdsLooseItems(MenuKind kind) {
        return switch (kind) {
            case ACCOUNT_BANK, CHARACTER_BANK, MISC_BUCKET, BOOKSHELF, POUCH -> true;
            default -> false;
        };
    }

    private static int topSlots(AbstractContainerMenu menu) {
        return Math.max(0, menu.slots.size() - TOP_ROWS_END_FROM_BOTTOM);
    }

    private static String pageButtons() {
        if (menuKind.storage == null || !menuKind.storage.hasPages || openMenu.slots.size() < 53) return "";
        return openMenu.slots.get(PREVIOUS_PAGE_SLOT).getItem().getHoverName().getString() + "|" + openMenu.slots.get(NEXT_PAGE_SLOT).getItem().getHoverName().getString();
    }

    /** The page a button leads to, or -1. */
    private static int pageNumber(int slot) {
        return TallyRecorder.pageNumber(WynnText.plain(openMenu.slots.get(slot).getItem().getHoverName().getString()));
    }

    private static ItemStack[] storedItems() {
        ItemStack[] items = new ItemStack[Math.min(PAGE_ITEMS, topSlots(openMenu))];
        for (int i = 0; i < items.length; i++) items[i] = openMenu.slots.get(i).getItem();
        return items;
    }

    private static long add(long signature, ItemStack stack) {
        return signature * 31 + (stack.isEmpty() ? 7 : System.identityHashCode(stack) * 101L + stack.getCount());
    }

    /** Hands what is visible now to the worker thread: always the inventory, so an item that moved is seen in both places. */
    private static void capture(Minecraft client, boolean withMenu) {
        TallyRecorder.Capture capture = read(client, withMenu);
        if (withMenu) {
            menuWatch.markCaptured();
            capturedPage = shownPage;
            capturedItems = storedItems();
            capturedContents = capture.contents();
        }
        if (capture.inventory() != null) inventoryWatch.markCaptured();
        run(() -> {
            recorder.capture(capture);
            publish();
            saveSometimes();
        });
    }

    private static TallyRecorder.Capture read(Minecraft client, boolean withMenu) {
        RegistryOps<com.google.gson.JsonElement> ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        List<SeenStack> inventory = null;
        if (character != null && characterTicks >= JOIN_SETTLE_TICKS) {
            inventory = read(client.player.inventoryMenu.slots, TallyRecorder.FIRST_INVENTORY_SLOT, TallyRecorder.CONTENT_BOOK_SLOT + 1, ops);
        }
        List<SeenStack> contents = withMenu && openMenu != null ? read(openMenu.slots, 0, topSlots(openMenu), ops) : null;
        return new TallyRecorder.Capture(character, inventory, withMenu ? menuKind : null, opening, position, tradeSlot, contents, System.currentTimeMillis());
    }

    private static List<SeenStack> read(List<Slot> slots, int from, int to, RegistryOps<com.google.gson.JsonElement> ops) {
        List<SeenStack> stacks = new ArrayList<>();
        for (int i = from; i < to; i++) {
            ItemStack stack = slots.get(i).getItem();
            if (stack.isEmpty()) continue;
            // A copy, as the game changes the count of the original when the player moves items.
            ItemStack copy = stack.copyWithCount(1);
            java.util.function.Supplier<JsonObject> encoder = () -> ItemStack.CODEC.encodeStart(ops, copy).getOrThrow().getAsJsonObject();
            stacks.add(new SeenStack(i, stack.getCount(), encoder, () -> READ.computeIfAbsent(stack, s -> ItemData.fromStack(encoder.get()))));
        }
        return stacks;
    }

    private static void everySecond(Minecraft client) {
        if (character == null) return;
        secondsPlayed++;
        String[] weapon = WEAPONS.computeIfAbsent(client.player.getMainHandItem(), ItemTally::readWeapon);
        if (weapon.length > 0) {
            weapons.merge(weapon[0], 1L, Long::sum);
            weaponClass = weapon[1];
        }
        // The first weapon right away: until then nothing says which class this is, unless the class menu was seen.
        if (secondsPlayed >= PLAYED_REPORT_SECONDS || weaponClass != null && !classReported) {
            classReported |= weaponClass != null;
            reportPlayed();
        }
    }

    /** {name, class} of a weapon, or nothing for another item. */
    private static String[] readWeapon(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return new String[0];
        for (Component line : lore.lines()) {
            var weaponClass = WynnClass.fromClassTypeText(line.getString());
            if (weaponClass.isPresent()) return new String[]{WynnText.withoutVariant(WynnText.itemName(stack.getHoverName().getString())), weaponClass.get().loreName};
        }
        return new String[0];
    }

    private static void reportPlayed() {
        if (character != null && secondsPlayed > 0) {
            String id = character, className = weaponClass;
            long seconds = secondsPlayed, now = System.currentTimeMillis();
            Map<String, Long> held = Map.copyOf(weapons);
            run(() -> {
                recorder.played(id, seconds, held, className, now);
                publish();
                saveSometimes();
            });
        }
        secondsPlayed = 0;
        weapons.clear();
        weaponClass = null;
    }

    // --------------------------------------------------------------------------------------------- what happens

    /** About the menu that is being opened. Kept apart, as the one before it may still have to be captured. */
    private static MenuKind pendingKind = null;
    private static int pendingOpening = 0;
    private static String pendingPosition = null;
    private static int pendingTradeSlot = -1;

    /** The server opened a menu (the packet, so it also works when another mod shows its own screen for it). */
    public static void onMenuOpened(int containerId, Component title) {
        if (!enabled()) return;
        pendingKind = MenuKind.of(title.getString());
        openedId = containerId;
        pendingOpening++;
        pendingTradeSlot = pendingKind == MenuKind.TRADE_DETAILS ? nextTradeSlot : -1;
        nextTradeSlot = -1;
        pendingPosition = lookedAt();
    }

    /** The block or entity the player just used, e.g. "120_64_-33". Build stands and pedestals have no other identity. */
    private static String lookedAt() {
        HitResult hit = Minecraft.getInstance().hitResult;
        BlockPos pos = hit instanceof EntityHitResult entity ? entity.getEntity().blockPosition()
                : hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null;
        return pos == null ? null : pos.getX() + "_" + pos.getY() + "_" + pos.getZ();
    }

    /** A click is about to be sent to the server. */
    public static void onClickSent(int containerId, int slot, int button) {
        if (!enabled() || !inWorld || openMenu == null || menuKind == null || openMenu.containerId != containerId) return;
        if (menuKind == MenuKind.TRADES) nextTradeSlot = slot;
        boolean matters = switch (menuKind) {
            case CLASS_MENU, SELL, BUY, TRADE_DETAILS, BUILD_STAND -> true;
            case ACCOUNT_BANK, CHARACTER_BANK, MISC_BUCKET, BOOKSHELF -> slot == TallyRecorder.QUICK_ACTIONS_SLOT;
            default -> false;
        };
        if (!matters || slot < 0 || capturedContents == null) return;
        TallyRecorder.Capture capture = new TallyRecorder.Capture(character, null, menuKind, opening, position, tradeSlot, capturedContents, System.currentTimeMillis());
        int heldSlot = 36 + Minecraft.getInstance().player.getInventory().getSelectedSlot();
        run(() -> recorder.clicked(capture, slot, button, heldSlot));
        if (menuKind == MenuKind.SELL || menuKind == MenuKind.BUY || menuKind == MenuKind.TRADE_DETAILS) finishTradesIn = FINISH_TRADE_TICKS;
    }

    public static void onChatMessage(Component message) {
        // Only while trading: other players can write anything in chat.
        if (!enabled() || !inWorld || finishTradesIn < 0) return;
        String text = WynnText.plain(WynnChat.clean(message));
        long now = System.currentTimeMillis();
        if (!TallyRecorder.isBankMessage(text)) return;
        finishTradesIn = FINISH_TRADE_TICKS;
        run(() -> {
            recorder.chat(text, now);
            publish();
        });
    }

    // -------------------------------------------------------------------------------------------------- saving

    private static final long SAVE_INTERVAL = 5000;
    private static boolean saveQueued = false;

    /** Saves at most every few seconds; the last change is always saved. Worker thread only. */
    private static void saveSometimes() {
        if (saveQueued) return;
        long wait = lastSave + SAVE_INTERVAL - System.currentTimeMillis();
        if (wait <= 0) {
            store.save(recorder.tally);
            lastSave = System.currentTimeMillis();
            return;
        }
        saveQueued = true;
        java.util.concurrent.CompletableFuture.delayedExecutor(wait, TimeUnit.MILLISECONDS, WORKER).execute(() -> {
            saveQueued = false;
            store.save(recorder.tally);
            lastSave = System.currentTimeMillis();
        });
    }

    public static void onClientStopping() {
        if (!started) return;
        reportPlayed();
        run(() -> store.save(recorder.tally));
        WORKER.shutdown();
        try {
            WORKER.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------------------------------------------ for the UI

    private static final int MAX_SHOWN = 500;
    /** Recently shown items. Limited, as unpacked items are large. */
    private static final Map<ItemData, ItemStack[]> SHOWN = new java.util.LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ItemData, ItemStack[]> eldest) {
            return size() > MAX_SHOWN;
        }
    };

    /** The saved item as a stack showing the given tooltip page. Game thread only; null if it can't be read. */
    static ItemStack stack(ItemData data, int page) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return null;
        ItemStack[] pages = SHOWN.computeIfAbsent(data, d -> new ItemStack[ItemData.PAGES]);
        if (pages[page] == null) {
            RegistryOps<com.google.gson.JsonElement> ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            pages[page] = ItemStack.CODEC.parse(ops, data.stackJson(page)).result().orElse(ItemStack.EMPTY);
        }
        return pages[page].isEmpty() ? null : pages[page];
    }

    /** The name the stack is counted under. */
    static String itemName(ItemStack stack) {
        var model = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        ItemLore lore = stack.get(DataComponents.LORE);
        String name = WynnText.itemName(stack.getHoverName().getString());
        return name + WynnText.variant(name, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), model == null ? List.of() : model.strings(),
                lore == null ? List.of() : lore.lines().stream().map(line -> WynnText.plain(line.getString())).toList());
    }

    static MenuKind openMenuKind() {
        return openMenu == null ? null : menuKind;
    }

    /** Also right after it opened, when it isn't being watched yet. */
    static boolean inClassMenu() {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (player.containerMenu == openMenu) return menuKind == MenuKind.CLASS_MENU;
        return player.containerMenu.containerId == openedId && pendingKind == MenuKind.CLASS_MENU;
    }

    static String currentCharacter() {
        return character;
    }

    /** For tests: waits until everything seen so far has been processed. */
    static void awaitIdle() {
        try {
            WORKER.submit(() -> {}).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
