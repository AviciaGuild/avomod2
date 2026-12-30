package cf.avicia.avomod2.test;

import cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay;
import cf.avicia.avomod2.inventoryoverlay.util.ItemStackBuilder;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * End-to-end smoke + performance test for the inventory item overlay.
 * Output: screenshots in build/run/clientGameTest/screenshots, report in build/run/clientGameTest/avomod-test-report.txt,
 * and log lines prefixed with [AVOTEST].
 */
@SuppressWarnings("UnstableApiUsage")
public class AvoModClientGameTest implements FabricClientGameTest {
    private static final long ITEM_LOAD_TIMEOUT_MS = 15 * 60 * 1000L;
    private static final int SAMPLE_FRAMES = 200;
    private final List<String> report = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (Boolean.getBoolean("avotest.chatTabsOnly")) return; // -Pwynntils run: only the chat tab test
        if (Boolean.getBoolean("avotest.tallyOnly")) return; // -PtallyTest run: only the item tally test
        if (Boolean.getBoolean("avotest.hudOnly")) return; // -PhudTest run: only the HUD editor test
        try {
            // On startup the mod loads the cached item backup (if any) and then re-downloads everything in the
            // background. With a cache present we get into the world while that download is still running.
            clearOldScreenshots(ctx);
            // Stable frame pacing: no vsync, uncapped FPS, and no AFK throttling (which otherwise drops to ~30fps
            // after a minute without input, i.e. during the long item-download wait).
            ctx.runOnClient(c -> {
                c.options.enableVsync().set(false);
                c.options.framerateLimit().set(260); // 260 = "Unlimited"
                c.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
            });
            waitForAnyItems(ctx);
            enableLocalResourcePacks(ctx);
            ctx.takeScreenshot("01-title");

            try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
                sp.getConnection().waitForChunksRender();
                ctx.takeScreenshot("02-world");

                // /am commands against the live official API (output checked via chat screenshot)
                for (String command : List.of("am om AVO", "am om avo", "am om Avicia", "am om ZZQX", "am pc EU1", "am ls zzqqxx_nobody_123", "am pg zzqqxx_nobody_123", "am find zzqqxx_nobody_123")) {
                    ctx.runOnClient(c -> c.player.connection.sendCommand(command));
                }
                ctx.waitTicks(100);
                ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
                ctx.waitTicks(5);
                ctx.takeScreenshot("02a-commands");
                ctx.setScreen(() -> null);

                measure(ctx, "baseline (no screen)");

                // --- Inventory while the API download is running (progress bar visible) ---
                boolean simulated = !ItemsDataHandler.isCurrentlyFetchingItemData;
                if (simulated) {
                    // Cold run: download already finished. Fake the flag so the same UI path is exercised.
                    ctx.runOnClient(c -> ItemsDataHandler.isCurrentlyFetchingItemData = true);
                }
                String tag = simulated ? " [simulated]" : " [real]";
                timedOpen(ctx, "LOADING open InventoryScreen" + tag, c -> c.gui.setScreen(new InventoryScreen(c.player)));
                ctx.waitForScreen(InventoryScreen.class);
                waitForItemStacksBuilt(ctx);
                measure(ctx, "LOADING inventory, collapsed" + tag);
                expandOverlay(ctx);
                measure(ctx, "LOADING inventory, expanded" + tag);
                ctx.takeScreenshot("02b-inventory-loading");
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);
                if (simulated) {
                    ctx.runOnClient(c -> ItemsDataHandler.isCurrentlyFetchingItemData = false);
                }
                ctx.runOnClient(c -> InventoryOverlay.isInteractedWith = false);
                waitForFetchDone(ctx);

                // Forced refresh (same as the overlay's retry button) to exercise the real download path
                long refreshStart = System.nanoTime();
                ctx.runOnClient(c -> ItemsDataHandler.updateItemsFromAPI(m -> {}));
                waitForFetchDone(ctx);
                log(String.format("forced refresh took %.1f s, last progress: '%s', items: %d",
                        (System.nanoTime() - refreshStart) / 1e9, ItemsDataHandler.itemFetchProgress, ItemsDataHandler.items.size()));
                if (ItemsDataHandler.items.size() < 1000) throw new AssertionError("Suspiciously few items after refresh");
                measure(ctx, "baseline after load (no screen)");

                // --- Player inventory ---
                timedOpen(ctx, "open InventoryScreen", c -> c.gui.setScreen(new InventoryScreen(c.player)));
                ctx.waitForScreen(InventoryScreen.class);
                measure(ctx, "inventory, overlay collapsed");
                ctx.takeScreenshot("03-inventory-collapsed");

                expandOverlay(ctx);
                measure(ctx, "inventory, overlay expanded");
                ctx.takeScreenshot("04-inventory-expanded");
                // Steady state: re-opening once the item stacks are built must not rebuild anything
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);
                waitForItemStacksBuilt(ctx);
                timedOpen(ctx, "re-open InventoryScreen", c -> c.gui.setScreen(new InventoryScreen(c.player)));
                ctx.waitForScreen(InventoryScreen.class);
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);

                // --- Double chest full of items (closest local stand-in for a Wynncraft container) ---
                sp.getServer().runOnServer(server -> {
                    ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                    ServerLevel world = server.overworld();
                    BlockPos pos = player.blockPosition().offset(2, 0, 0);
                    world.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
                    ChestBlockEntity chest = (ChestBlockEntity) world.getBlockEntity(pos);
                    ItemStack[] samples = {new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.LEATHER_HELMET), new ItemStack(Items.SHEARS), new ItemStack(Items.POTION)};
                    for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, samples[i % samples.length].copy());
                    player.openMenu(chest);
                });
                long t0 = System.nanoTime();
                ctx.waitForScreen(ContainerScreen.class);
                log(String.format("open chest (server round trip + init) took %.1f ms wall", (System.nanoTime() - t0) / 1e6));
                measure(ctx, "chest, overlay collapsed");
                ctx.takeScreenshot("05-chest-collapsed");
                expandOverlay(ctx);
                measure(ctx, "chest, overlay expanded");
                ctx.takeScreenshot("06-chest-expanded");

                // Simulate typing into the search bar (realistic input path, triggers re-filtering)
                ctx.getInput().typeChars("sword");
                ctx.waitTicks(5);
                measure(ctx, "chest, overlay expanded, search 'sword'");
                ctx.takeScreenshot("07-chest-search");

                // Refill the chest with a real Wynncraft item (a Warp captured with Fieldnotes): ~30 tooltip lines full of
                // custom-font glyphs, which is what makes per-frame tooltip work expensive in real containers.
                sp.getServer().runOnServer(server -> {
                    try (var in = AvoModClientGameTest.class.getResourceAsStream("/warp-stack.json")) {
                        var json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                        ItemStack warp = ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), json).getOrThrow();
                        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                        var handler = player.containerMenu;
                        for (int i = 0; i < 54; i++) handler.getSlot(i).setByPlayer(warp.copy());
                        handler.broadcastChanges();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
                ctx.waitTicks(10);
                ctx.runOnClient(c -> log("chest slot 0 now: " + c.player.containerMenu.getSlot(0).getItem().getHoverName().getString()));
                ctx.runOnClient(c -> cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.currentSearchText = "");
                ctx.waitTicks(5);
                measure(ctx, "chest of real Warps, no search");

                // Roll search mode: lore search on + search bar double-clicked (highlights matching container slots).
                ctx.runOnClient(c -> {
                    cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.searchLore = true;
                    cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.highlightSearchedString = true;
                    cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.currentSearchText = "walk speed>80%";
                });
                ctx.waitTicks(5);
                measure(ctx, "chest of real Warps, lore search + highlight, 'walk speed>80%'");
                ctx.takeScreenshot("08-roll-search");

                // Hover a slot the search dims: its tooltip must be drawn over the dimming and the item panel, not under.
                ctx.runOnClient(c -> cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.currentSearchText = "no item has this");
                ctx.waitTicks(5);
                double[] hover = ctx.computeOnClient(c -> {
                    var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.gui.screen();
                    var slot = c.player.containerMenu.getSlot(10);
                    double scale = c.getWindow().getGuiScale();
                    return new double[]{(screen.leftPos + slot.x + 8) * scale, (screen.topPos + slot.y + 8) * scale};
                });
                ctx.getInput().setCursorPos(hover[0], hover[1]);
                ctx.waitTicks(3);
                ctx.takeScreenshot("08b-tooltip-over-dimmed-slots");

                // The player inventory draws through RecipeBookScreen.render, not HandledScreen.render: the highlight
                // must work there too (it silently didn't, 2026-12-05).
                ctx.setScreen(() -> null);
                sp.getServer().runOnServer(server -> {
                    try (var in = AvoModClientGameTest.class.getResourceAsStream("/warp-stack.json")) {
                        var json = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                        ItemStack warp = ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), json).getOrThrow();
                        server.getPlayerList().getPlayers().getFirst().getInventory().setItem(0, warp);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
                ctx.waitTicks(10);
                // Set before opening, so the search field is created with this text.
                ctx.runOnClient(c -> cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.currentSearchText = "walk speed>80%");
                ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
                ctx.waitForScreen(InventoryScreen.class);
                ctx.getInput().setCursorPos(0, 0); // move the mouse off the slots so no tooltip covers them
                ctx.waitTicks(5);
                ctx.takeScreenshot("08c-roll-search-player-inventory");
                // Hotbar slot 0 is slot 36 of the player's screen handler.
                java.util.Set<Integer> highlighted = ctx.computeOnClient(c -> cf.avicia.avomod2.inventoryoverlay.gui.InventoryRenderer.highlightedSlotIds());
                log("player inventory highlighted slots: " + highlighted);
                if (!highlighted.contains(36)) throw new AssertionError("search highlight missing in the player inventory: " + highlighted);
                ctx.runOnClient(c -> {
                    cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.searchLore = false;
                    cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.highlightSearchedString = false;
                });

                // Typing with lore search on: every keystroke re-filters the whole item overlay.
                ctx.runOnClient(c -> cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.searchLore = true);
                for (int i = 0; i < 12; i++) ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE);
                ctx.waitTicks(5);
                long typingStart = System.nanoTime();
                for (char ch : "walk speed".toCharArray()) ctx.getInput().typeChars(String.valueOf(ch));
                ctx.waitTicks(1);
                log(String.format("typed 'walk speed' with lore search on: %.1f ms wall for 10 keystrokes", (System.nanoTime() - typingStart) / 1e6));
                // The work done per keystroke: matching every overlay item against the search with lore search on.
                ctx.runOnClient(c -> {
                    var all = cf.avicia.avomod2.inventoryoverlay.util.ItemStackBuilder.getAllItems(cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler.items);
                    if (all == null) { log("overlay items not built"); return; }
                    for (int round = 1; round <= 3; round++) {
                        long t = System.nanoTime();
                        int hits = 0;
                        for (var pair : all) if (cf.avicia.avomod2.inventoryoverlay.util.InventoryOverlayUtils.itemMatches(pair.getA(), "walk speed", true)) hits++;
                        log(String.format("re-filter %d overlay items with lore search (round %d): %.1f ms, %d matches", all.size(), round, (System.nanoTime() - t) / 1e6, hits));
                    }
                });
                measure(ctx, "chest of real Warps, lore search, overlay filtered by 'walk speed'");
                ctx.runOnClient(c -> cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.searchLore = false);
                ctx.setScreen(() -> null);

                // Filter screen (overlay's filter button). It used to be created when InventoryOverlay loaded, which could
                // be before the game's font existed, and then crashed on its first draw.
                ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
                ctx.waitForScreen(InventoryScreen.class);
                ctx.runOnClient(c -> {
                    try {
                        var getter = cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay.class.getDeclaredMethod("filterScreen");
                        getter.setAccessible(true);
                        ((cf.avicia.avomod2.inventoryoverlay.gui.ItemFilterGuiScreen) getter.invoke(null)).open(c.gui.screen());
                    } catch (ReflectiveOperationException e) {
                        throw new RuntimeException(e);
                    }
                });
                ctx.waitTicks(5);
                ctx.takeScreenshot("11-item-filters");
                ctx.setScreen(() -> null);

                // Item info panel (left-click an overlay item): one screenshot per kind of item.
                ctx.runOnClient(c -> cf.avicia.avomod2.inventoryoverlay.util.LootPools.refreshIfStale());
                ctx.waitFor(c -> cf.avicia.avomod2.inventoryoverlay.util.LootPools.loaded(), 400);
                String[] infoItems = {"Olympic", "Nodguj Warrior Chestplate", "Doom Stone", "Retinal Membrane", "Copper Ingot", "Dernic Ingot"};
                ctx.runOnClient(c -> cf.avicia.avomod2.inventoryoverlay.util.GatheringNodes.refreshIfStale());
                ctx.waitFor(c -> cf.avicia.avomod2.inventoryoverlay.util.GatheringNodes.loaded(), 600);
                for (int i = 0; i < infoItems.length; i++) {
                    String name = infoItems[i];
                    ctx.setScreen(() -> {
                        var wynnItem = cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler.items.get(name);
                        return new cf.avicia.avomod2.inventoryoverlay.gui.ObtainingInfoScreen(null, wynnItem,
                                ItemStackBuilder.buildItem(name, wynnItem));
                    });
                    ctx.waitTicks(3);
                    ctx.takeScreenshot("12-item-info-" + i + "-" + name.replace(' ', '-'));
                }
                ctx.setScreen(() -> null);

                // The item beacon must survive the HUD (the attack menu clears the war compass every frame).
                ctx.runOnClient(c -> {
                    // 30 blocks straight ahead, so the screenshot shows it.
                    var target = c.player.position().add(c.player.getLookAngle().multiply(1, 0, 1).normalize().scale(30));
                    cf.avicia.avomod2.utils.BeaconManager.setItemBeacon(new cf.avicia.avomod2.utils.Coordinates((int) target.x, (int) target.y, (int) target.z), "Test beacon", 0);
                });
                ctx.waitTicks(20);
                ctx.takeScreenshot("13-item-beacon");
                boolean beaconKept = ctx.computeOnClient(c -> cf.avicia.avomod2.utils.BeaconManager.itemBeaconLocation != null);
                if (!beaconKept) throw new AssertionError("item beacon was cleared");
                // Spawn spot heights: a floating stone platform 10 blocks above the ground acts like a roof over a cave.
                var platform = ctx.computeOnClient(c -> c.player.blockPosition().offset(20, 0, 0));
                sp.getServer().runCommand("fill " + (platform.getX() - 3) + " " + (platform.getY() + 9) + " " + (platform.getZ() - 3) + " "
                        + (platform.getX() + 3) + " " + (platform.getY() + 9) + " " + (platform.getZ() + 3) + " minecraft:stone");
                ctx.waitTicks(10);
                String heights = ctx.computeOnClient(c -> {
                    var w = c.level;
                    int x = platform.getX(), z = platform.getZ(), ground = platform.getY();
                    double top = cf.avicia.avomod2.client.renderer.territoryhighlight.SurfaceHeights.topSurfaceY(w, x, z);
                    double nearGround = cf.avicia.avomod2.client.renderer.territoryhighlight.SurfaceHeights.floorNear(w, x, z, ground, 6);
                    double nearPlatform = cf.avicia.avomod2.client.renderer.territoryhighlight.SurfaceHeights.floorNear(w, x, z, ground + 10, 6);
                    double nowhere = cf.avicia.avomod2.client.renderer.territoryhighlight.SurfaceHeights.floorNear(w, x, z, ground - 30, 6);
                    return top + "," + nearGround + "," + nearPlatform + "," + nowhere + "," + ground;
                });
                log("spawn heights (top, near ground, near platform, nowhere, ground y): " + heights);
                String[] h = heights.split(",");
                int groundY = Integer.parseInt(h[4]);
                if (Double.parseDouble(h[0]) != groundY + 10) throw new AssertionError("top surface should be the platform: " + heights);
                if (Double.parseDouble(h[1]) != groundY) throw new AssertionError("floor near the ground should be under the platform: " + heights);
                if (Double.parseDouble(h[2]) != groundY + 10) throw new AssertionError("floor near the platform should be on it: " + heights);
                if (!Double.isNaN(Double.parseDouble(h[3]))) throw new AssertionError("no floor 30 blocks down: " + heights);

                // Totem recommendation: made-up spawn spots in front of the player, drawn on the terrain.
                ctx.runOnClient(c -> {
                    var ahead = c.player.getLookAngle().multiply(1, 0, 1).normalize();
                    var side = new net.minecraft.world.phys.Vec3(-ahead.z, 0, ahead.x);
                    var base = c.player.position().add(ahead.scale(32));
                    java.util.List<cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot> spots = new java.util.ArrayList<>();
                    double[][] offsets = {{0, 0, 6}, {10, 4, 3}, {-8, 8, 8}, {4, -12, 0}, {-14, -6, 4}, {45, 10, 6}};
                    for (double[] o : offsets) {
                        var p = base.add(side.scale(o[0])).add(ahead.scale(o[1]));
                        spots.add(new cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot(p.x, p.z, o[2]));
                    }
                    var plan = cf.avicia.avomod2.client.renderer.totem.TotemPlanner.plan(spots, c.player.getX(), c.player.getZ(), 25);
                    cf.avicia.avomod2.client.renderer.totem.TotemHighlight.set(plan, spots, "Test Mob", 25);
                    log("totem plan: " + plan.covered().size() + " of " + plan.considered() + " at " + Math.round(plan.x()) + ", " + Math.round(plan.z()));
                });
                ctx.getInput().setCursorPos(0, 0);
                ctx.runOnClient(c -> c.player.setXRot(10));
                ctx.waitTicks(20);
                ctx.takeScreenshot("14-totem-highlight");
                ctx.runOnClient(c -> { c.player.setXRot(0); cf.avicia.avomod2.client.renderer.totem.TotemHighlight.clear(); });

                // A plan for spots that aren't loaded yet gets their heights (and is re-planned) once the area loads.
                double[] farSpot = ctx.computeOnClient(c -> new double[]{c.player.getX() + 400, c.player.getZ()});
                ctx.runOnClient(c -> cf.avicia.avomod2.client.renderer.totem.TotemHighlight.start(java.util.List.of(
                        new cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot(farSpot[0], Double.NaN, farSpot[1], 5),
                        new cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot(farSpot[0] + 6, Double.NaN, farSpot[1], 5)), "Far Mob", false));
                boolean unknownFirst = ctx.computeOnClient(c -> Double.isNaN(cf.avicia.avomod2.client.renderer.totem.TotemHighlight.currentPlan().level()));
                sp.getServer().runCommand("tp @a " + (int) farSpot[0] + " ~ " + (int) farSpot[1]);
                ctx.waitFor(c -> c.level.hasChunk((int) farSpot[0] >> 4, (int) farSpot[1] >> 4), 400);
                ctx.waitTicks(60);
                boolean knownLater = ctx.computeOnClient(c -> !Double.isNaN(cf.avicia.avomod2.client.renderer.totem.TotemHighlight.currentPlan().level()));
                log("far totem plan: height unknown at first " + unknownFirst + ", known after loading " + knownLater);
                if (!unknownFirst || !knownLater) throw new AssertionError("totem plan heights weren't filled in after loading");
                ctx.runOnClient(c -> cf.avicia.avomod2.utils.BeaconManager.clearItemBeacon());

                // Totem preview at the player's position, from the real item data: the Muddy Zombie spot near Mount Wynn Inn.
                ctx.runOnClient(c -> cf.avicia.avomod2.client.renderer.totem.TotemPreview.toggle());
                sp.getServer().runCommand("tp @a 113 ~ -1874");
                ctx.waitFor(c -> c.level.hasChunk(113 >> 4, -1874 >> 4), 400);
                ctx.waitFor(c -> cf.avicia.avomod2.client.renderer.totem.TotemPreview.previewShown(), 100);
                ctx.waitTicks(20);
                String previewSummary = ctx.computeOnClient(c -> cf.avicia.avomod2.client.renderer.totem.TotemPreview.previewSummary());
                log("totem preview at the Muddy Zombie spot: " + previewSummary);
                ctx.takeScreenshot("15-totem-preview-hud");
                if (previewSummary == null || !previewSummary.contains("Muddy Zombie")) throw new AssertionError("preview should count Muddy Zombie: " + previewSummary);
                ctx.runOnClient(c -> cf.avicia.avomod2.client.renderer.totem.TotemPreview.toggle());

                ctx.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
                // Territory border styles, from outside and inside a made-up territory in front of the player.
                int[] here = ctx.computeOnClient(c -> new int[]{c.player.getBlockX(), c.player.getBlockZ()});
                ctx.runOnClient(c -> {
                    var territories = new com.google.gson.JsonObject();
                    var location = new com.google.gson.JsonObject();
                    location.add("start", new com.google.gson.Gson().toJsonTree(new int[]{here[0] - 30, here[1] + 12}));
                    location.add("end", new com.google.gson.Gson().toJsonTree(new int[]{here[0] + 30, here[1] + 72}));
                    var territory = new com.google.gson.JsonObject();
                    territory.add("location", location);
                    territories.add("Test Territory", territory);
                    cf.avicia.avomod2.utils.TerritoryData.territoryData = territories;
                    setShowOutline(true);
                });
                for (String style : List.of("Grid", "Cage", "Wall")) {
                    ctx.runOnClient(c -> cf.avicia.avomod2.client.configs.ConfigsHandler.configs.addProperty("territoryBorderStyle", style));
                    sp.getServer().runCommand("tp @a " + here[0] + " ~ " + here[1] + " 0 0");
                    ctx.waitTicks(10);
                    ctx.runOnClient(c -> drawShapesForScreenshot(c, () -> cf.avicia.avomod2.client.renderer.TerritoryOutlineRenderer.renderOutline(null)));
                    ctx.waitTicks(1);
                    ctx.takeScreenshot("17-border-" + style.toLowerCase() + "-outside");
                ctx.waitTicks(30); // let the 1 s screenshot shapes expire
                    sp.getServer().runCommand("tp @a " + here[0] + " ~ " + (here[1] + 42) + " 0 0");
                    ctx.waitTicks(10);
                    ctx.runOnClient(c -> drawShapesForScreenshot(c, () -> cf.avicia.avomod2.client.renderer.TerritoryOutlineRenderer.renderOutline(null)));
                    ctx.waitTicks(1);
                    ctx.takeScreenshot("17-border-" + style.toLowerCase() + "-inside");
                ctx.waitTicks(30); // let the 1 s screenshot shapes expire
                }
                ctx.runOnClient(c -> {
                    setShowOutline(false);
                    cf.avicia.avomod2.client.configs.ConfigsHandler.configs.addProperty("territoryBorderStyle", "Grid");
                });
                sp.getServer().runCommand("tp @a " + here[0] + " ~ " + here[1] + " 0 0");
                ctx.waitTicks(10);

                // Spawn spots: three near (ground circles), five far (beams), some checked a while ago. Spot 1 gets a stone
                // roof 10 blocks up, like a cave: its label should float on the roof with "↓ 10 blocks down".
                int[] base = ctx.computeOnClient(c -> new int[]{c.player.getBlockX(), c.player.getBlockY(), c.player.getBlockZ()});
                sp.getServer().runCommand("fill " + (base[0] - 15 - 11) + " " + (base[1] + 9) + " " + (base[2] + 40 - 11) + " "
                        + (base[0] - 15 + 11) + " " + (base[1] + 9) + " " + (base[2] + 40 + 11) + " minecraft:stone");
                ctx.waitTicks(10);
                ctx.runOnClient(c -> {
                    double px = c.player.getX(), pz = c.player.getZ();
                    double[][] spots = {{0, 25, 6}, {-15, 40, 10}, {18, 55, 4}, {60, 200, 10}, {-120, 300, 10}, {250, 450, 10}, {-30, 600, 10}, {200, -300, 10}};
                    var list = new java.util.ArrayList<cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot>();
                    for (double[] s : spots) list.add(new cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot(px + s[0], c.player.getY(), pz + s[1], s[2]).withMob("Test Mob"));
                    cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.start(list, "Test Mob");
                    cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.setTracking(true); // rare-mob mode
                    long now = System.currentTimeMillis();
                    long[] checked = spawnSpotsCheckedAt();
                    checked[1] = now - 60_000;      // grey
                    checked[2] = now - 3 * 60_000;  // yellow
                    checked[4] = now - 7 * 60_000;  // orange
                });
                ctx.waitTicks(20);
                ctx.runOnClient(c -> drawShapesForScreenshot(c, () -> cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.render(null)));
                ctx.waitTicks(1);
                ctx.takeScreenshot("18-spawn-spots");
                ctx.waitTicks(30); // let the 1 s screenshot shapes expire
                // From above, to see the circles on the ground.
                ctx.runOnClient(c -> { c.player.setXRot(12); c.gui.hud.getChat().clearMessages(false); });
                ctx.waitTicks(2);
                ctx.runOnClient(c -> drawShapesForScreenshot(c, () -> cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.render(null)));
                ctx.waitTicks(1);
                ctx.takeScreenshot("18a-spawn-spots-ground");
                ctx.waitTicks(30); // let the 1 s screenshot shapes expire
                ctx.runOnClient(c -> c.player.setXRot(0));
                ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
                ctx.waitTicks(5);
                ctx.takeScreenshot("18b-spawn-spots-chat");
                ctx.setScreen(() -> null);
                ctx.runOnClient(c -> cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.clear());

                // A real mob's spawn spots (Scared Eye, drops Retinal Membrane): from ~300 blocks away (beams), then
                // flying above the middle of the spots, looking in each direction (areas on the ground).
                double[] centre = ctx.computeOnClient(c -> {
                    var item = cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler.items.get("Retinal Membrane");
                    var mob = item.droppedBy.stream().filter(m -> "Scared Eye".equals(m.name)).findFirst().orElseThrow();
                    var list = mob.coords.stream().filter(s -> s != null && s.size() >= 3).distinct()
                            .map(s -> new cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot(s.get(0), s.get(1), s.get(2), s.size() > 3 ? s.get(3) : 0).withMob(mob.name))
                            .toList();
                    double cx = list.stream().mapToDouble(cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot::x).average().orElse(0);
                    double cz = list.stream().mapToDouble(cf.avicia.avomod2.client.renderer.totem.TotemPlanner.Spot::z).average().orElse(0);
                    double spread = list.stream().mapToDouble(s -> Math.hypot(s.x() - cx, s.z() - cz)).max().orElse(0);
                    log("Scared Eye: " + list.size() + " spots around " + Math.round(cx) + ", " + Math.round(cz) + ", up to " + Math.round(spread) + " blocks from the middle");
                    cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.start(list, mob.name);
                    return new double[]{cx, cz};
                });
                sp.getServer().runCommand("gamemode creative @a");
                sp.getServer().runCommand("tp @a " + (int) centre[0] + " -55 " + (int) (centre[1] - 300) + " 0 -5");
                ctx.waitFor(c -> c.level.hasChunk((int) centre[0] >> 4, ((int) centre[1] - 300) >> 4), 400);
                ctx.waitTicks(40);
                ctx.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
                ctx.waitTicks(2);
                ctx.takeScreenshot("19-real-spots-from-afar");
                // South of the group, looking north (yaw 180): on the ground 60 blocks away, then 25 blocks up, 45 away.
                String[][] views = {{"ground-60m", "-60", "60", "8"}, {"raised-45m", "-35", "45", "30"}};
                for (String[] v : views) {
                    sp.getServer().runCommand("tp @a " + (int) centre[0] + " " + v[1] + " " + (int) (centre[1] + Integer.parseInt(v[2])) + " 180 " + v[3]);
                    ctx.waitFor(c -> c.level.hasChunk((int) centre[0] >> 4, (int) centre[1] >> 4), 400);
                    ctx.runOnClient(c -> { c.player.getAbilities().flying = true; c.player.setDeltaMovement(0, 0, 0); c.gui.hud.getChat().clearMessages(false); });
                    ctx.waitTicks(40);
                    ctx.runOnClient(c -> drawShapesForScreenshot(c, () -> cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.render(null)));
                    ctx.waitTicks(1);
                    ctx.takeScreenshot("19-real-spots-" + v[0]);
                    ctx.waitTicks(30); // let the 1 s screenshot shapes expire
                }
                ctx.runOnClient(c -> { cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.clear(); c.player.getAbilities().flying = false; });
                sp.getServer().runCommand("gamemode survival @a");

                // Arriving at the beacon clears it.
                ctx.runOnClient(c -> {
                    var p = c.player.blockPosition();
                    cf.avicia.avomod2.utils.BeaconManager.setItemBeacon(new cf.avicia.avomod2.utils.Coordinates(p.getX(), p.getY(), p.getZ()), "Here", 0);
                });
                ctx.waitTicks(3);
                boolean clearedOnArrival = ctx.computeOnClient(c -> cf.avicia.avomod2.utils.BeaconManager.itemBeaconLocation == null);
                if (!clearedOnArrival) throw new AssertionError("item beacon was not cleared on arrival");
            }
        } finally {
            writeReport(ctx);
        }
    }

    /**
     * Copies resource packs from <project>/testdata/resourcepacks (gitignored, e.g. the Wynncraft pack) into the
     * test run dir and enables them. Skipped silently if none are present.
     * Override the source folder with -Davomod.test.resourcepacks=/some/path.
     */
    private void enableLocalResourcePacks(ClientGameTestContext ctx) {
        Path runDir = ctx.computeOnClient(c -> c.gameDirectory.toPath().toAbsolutePath());
        Path source = Path.of(System.getProperty("avomod.test.resourcepacks",
                runDir.resolve("../../../testdata/resourcepacks").normalize().toString()));
        List<String> names = new ArrayList<>();
        try {
            if (!Files.isDirectory(source)) {
                log("no local resource packs (" + source + " missing) - running with vanilla textures");
                return;
            }
            Path target = runDir.resolve("resourcepacks");
            Files.createDirectories(target);
            try (var stream = Files.list(source)) {
                for (Path p : stream.filter(p -> p.toString().endsWith(".zip")).toList()) {
                    Files.copy(p, target.resolve(p.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    names.add(p.getFileName().toString());
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to copy resource packs from " + source, e);
        }
        if (names.isEmpty()) {
            log("no .zip resource packs in " + source + " - running with vanilla textures");
            return;
        }
        java.util.concurrent.CompletableFuture<?> reload = ctx.computeOnClient(c -> {
            var manager = c.getResourcePackRepository();
            manager.reload();
            for (String name : names) {
                if (!manager.addPack("file/" + name)) {
                    throw new AssertionError("Resource pack not found by manager: file/" + name + " (available: " + manager.getAvailableIds() + ")");
                }
            }
            return c.reloadResourcePacks();
        });
        ctx.waitFor(c -> reload.isDone(), 20 * 120);
        List<String> enabled = new ArrayList<>(ctx.computeOnClient(c -> c.getResourcePackRepository().getSelectedIds()));
        log("resource packs enabled: " + enabled);
        for (String name : names) {
            if (!enabled.contains("file/" + name)) throw new AssertionError("Resource pack not active after reload: " + name);
        }
    }

    /** The run dir is kept between runs (item cache), so remove screenshots from previous runs. */
    /**
     * Gizmos submitted from the world render events every frame don't show in gametest screenshots (gizmos drawn
     * directly with a lifespan do). For screenshots, run the drawing code once more here with a 1 s lifespan (wait 25+ ticks before the next scene).
     */
    private static void drawShapesForScreenshot(Minecraft c, Runnable draw) {
        try {
            var field = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("renderThreadGizmos");
            field.setAccessible(true);
            var target = (net.minecraft.gizmos.GizmoCollector) field.get(c.levelRenderer);
            net.minecraft.gizmos.GizmoCollector withLifespan = gizmo -> target.add(gizmo).persistForMillis(1000);
            try (var scope = net.minecraft.gizmos.Gizmos.withCollector(withLifespan)) {
                draw.run();
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void setShowOutline(boolean on) {
        try {
            var field = cf.avicia.avomod2.client.renderer.TerritoryOutlineRenderer.class.getDeclaredField("showOutline");
            field.setAccessible(true);
            field.setBoolean(null, on);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static long[] spawnSpotsCheckedAt() {
        try {
            var field = cf.avicia.avomod2.client.renderer.spawnspots.SpawnSpots.class.getDeclaredField("checkedAt");
            field.setAccessible(true);
            return (long[]) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private void clearOldScreenshots(ClientGameTestContext ctx) {
        Path dir = ctx.computeOnClient(c -> c.gameDirectory.toPath().resolve("screenshots"));
        if (!Files.isDirectory(dir)) return;
        try (var stream = Files.list(dir)) {
            for (Path p : stream.filter(p -> p.toString().endsWith(".png")).toList()) Files.delete(p);
        } catch (IOException e) {
            throw new RuntimeException("Failed to clear old screenshots in " + dir, e);
        }
    }

    /** Waits until the background ItemStack build for the current item data has finished. */
    private void waitForItemStacksBuilt(ClientGameTestContext ctx) {
        long t = System.nanoTime();
        ctx.waitFor(c -> ItemStackBuilder.getAllItems(ItemsDataHandler.items) != null && !ItemStackBuilder.isBuilding(), 20 * 60);
        log(String.format("item stacks ready (waited %.0f ms)", (System.nanoTime() - t) / 1e6));
    }

    /** Waits until some item data exists (cached backup or finished download). */
    private void waitForAnyItems(ClientGameTestContext ctx) {
        waitUntil(ctx, () -> ItemsDataHandler.items != null);
    }

    /** Waits until the background API download is finished. */
    private void waitForFetchDone(ClientGameTestContext ctx) {
        waitUntil(ctx, () -> ItemsDataHandler.items != null && !ItemsDataHandler.isCurrentlyFetchingItemData);
    }

    private void waitUntil(ClientGameTestContext ctx, java.util.function.BooleanSupplier done) {
        long start = System.currentTimeMillis();
        String lastProgress = "";
        while (!done.getAsBoolean()) {
            if (System.currentTimeMillis() - start > ITEM_LOAD_TIMEOUT_MS) {
                throw new AssertionError("Item data did not finish loading within " + ITEM_LOAD_TIMEOUT_MS / 1000 + "s. Last progress: " + lastProgress);
            }
            String p = ItemsDataHandler.itemFetchProgress;
            if (!p.equals(lastProgress)) {
                log("item load progress: " + p);
                lastProgress = p;
            }
            ctx.waitTicks(20);
        }
        int count = ItemsDataHandler.items.size();
        log(String.format("items ready: %d items after %.1fs", count, (System.currentTimeMillis() - start) / 1000.0));
        if (count == 0) throw new AssertionError("Item data loaded but is empty");
    }

    private void expandOverlay(ClientGameTestContext ctx) {
        // Click the search bar like a user would (bottom-center, see InventoryOverlay#getSearchField).
        double[] pos = ctx.computeOnClient(c -> {
            double scale = c.getWindow().getGuiScale();
            int w = c.getWindow().getGuiScaledWidth();
            int h = c.getWindow().getGuiScaledHeight();
            return new double[]{(w / 2.0) * scale, (h - 11) * scale};
        });
        ctx.getInput().setCursorPos(pos[0], pos[1]);
        ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(5);
        boolean expanded = ctx.computeOnClient(c -> InventoryOverlay.isInteractedWith);
        if (!expanded) {
            log("WARN: clicking the search bar did not expand the overlay; forcing it via flag");
            ctx.runOnClient(c -> InventoryOverlay.isInteractedWith = true);
            ctx.waitTicks(5);
        }
    }

    private void timedOpen(ClientGameTestContext ctx, String label, java.util.function.Consumer<Minecraft> action) {
        double ms = ctx.computeOnClient(c -> {
            long t = System.nanoTime();
            action.accept(c);
            return (System.nanoTime() - t) / 1e6;
        });
        log(String.format("%s took %.1f ms on client thread", label, ms));
    }

    private void measure(ClientGameTestContext ctx, String label) {
        ctx.waitTicks(10); // settle
        FrameTimer.reset();
        long t = System.nanoTime();
        ctx.waitTicks(SAMPLE_FRAMES);
        double wallPerTick = (System.nanoTime() - t) / 1e6 / SAMPLE_FRAMES;
        log(String.format("%-45s %s  (wall/tick %.2fms)", label, FrameTimer.stats(), wallPerTick));
    }

    private void log(String msg) {
        report.add(msg);
        System.out.println("[AVOTEST] " + msg);
    }

    private void writeReport(ClientGameTestContext ctx) {
        try {
            Path out = ctx.computeOnClient(c -> c.gameDirectory.toPath()).resolve("avomod-test-report.txt");
            Files.write(out, report);
            System.out.println("[AVOTEST] report written to " + out.toAbsolutePath());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
