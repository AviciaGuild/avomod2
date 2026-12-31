package cf.avicia.avomod2.itemtally;

import cf.avicia.avomod2.inventoryoverlay.gui.InventoryOverlay;
import cf.avicia.avomod2.inventoryoverlay.util.ItemsDataHandler;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/**
 * The item tally with real Wynncraft menus, opened by the test's own server. Only runs with
 * ./gradlew runClientGameTest -PtallyTest. Screenshots: build/run/clientGameTest/screenshots/*tally-*
 */
@SuppressWarnings("UnstableApiUsage")
public class ItemTallyGameTest implements FabricClientGameTest {
    private final Map<String, JsonObject> menus = new HashMap<>();

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (!Boolean.getBoolean("avotest.tallyOnly")) return;
        try {
            for (String line : Files.readAllLines(Path.of(System.getProperty("avotest.menuFixtures")))) {
                JsonObject menu = JsonParser.parseString(line).getAsJsonObject();
                menus.put(menu.get("name").getAsString(), menu);
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        while (!ctx.computeOnClient(c -> ItemsDataHandler.items != null)) ctx.waitTicks(20);
        ctx.runOnClient(c -> { // what an earlier run of this test left in the test's own game folder
            Path old = folder(c);
            if (Files.isDirectory(old)) try (var files = Files.list(old)) {
                for (Path file : files.toList()) Files.delete(file);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getConnection().waitForChunksRender();
            // The class menu first, as on Wynncraft. Then the third class is picked: a mage.
            open(ctx, sp, "class_menu");
            settle(ctx);
            clickSlot(ctx, 9);
            ctx.waitTicks(5);
            sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().closeContainer());
            fillInventory(sp, "stats");
            ctx.waitTicks(60);
            settle(ctx);
            check(count(ctx, "Warp") == 1, "the inventory is recorded without opening it");
            check(count(ctx, "Lost Spirit") == 43, "so is what's in the pouch");
            fillInventory(sp, "powders");
            settle(ctx);
            for (String menu : new String[]{"account_bank", "character_bank", "misc_bucket", "bookshelf", "tomes", "trades", "pouch"}) {
                open(ctx, sp, menu);
                settle(ctx);
            }
            check(count(ctx, "Glacial Anomaly") == 48, "storages are recorded when they are opened");
            check(ctx.computeOnClient(c -> ItemTally.view().get("Unidentified Boots (Mythic)").holdings.size()) == 4, "every copy is kept apart");
            check(ctx.computeOnClient(c -> ItemTally.view().get("Warp").appearance().hasPage(0) && ItemTally.view().get("Warp").appearance().hasPage(1)), "tooltip pages add up");
            check(ctx.computeOnClient(c -> ItemTally.view().elsewhereAt == 0), "nothing looks like it was changed elsewhere");

            check(ctx.computeOnClient(c -> OwnedItems.title("Warp", OwnedItems.icon("Warp"))).getString().equals("Warp"), "titles have no invisible spacing");
            check(!ctx.computeOnClient(c -> ItemTally.view().characters.get("aaaaaaa1").weaponSeconds.isEmpty()), "the weapon is known right away");

            // Scrolling through a bank with Wynntils, as captured on Wynncraft: every page is on screen for 5 ticks, with a
            // button on the cursor and the server answering another click with the same button every tick.
            open(ctx, sp, "character_bank");
            settle(ctx);
            for (int page = 2; page <= 9; page++) {
                int current = page;
                for (int tick = 0; tick < 5; tick++) {
                    boolean first = tick == 0;
                    sp.getServer().runOnServer(server -> sendPage(server, current, first));
                    ctx.runOnClient(c -> c.player.containerMenu.setCarried(named(c.player.containerMenu.getSlot(52).getItem(), "Page " + (current + 1) + " >>>>>")));
                    ctx.waitTicks(1);
                }
            }
            ItemTally.awaitIdle();
            for (int page = 2; page <= 9; page++) {
                int current = page;
                Section seen = ctx.computeOnClient(c -> ItemTally.view().sections.stream().filter(x -> x.id().equals("aaaaaaa1.character_bank." + current)).findFirst().orElse(null));
                boolean empty = page == 5 || page == 6;
                check(seen != null && seen.items().size() == (empty ? 0 : 1) && (empty || seen.items().getFirst().name().equals("Thing " + page)), "page " + page + " is recorded while scrolling past it");
            }
            check(ctx.computeOnClient(c -> ItemTally.view().elsewhereAt == 0), "and nothing looks changed");
            // Back to page 8, but the items come late: first the buttons of two pages, then both of page 8.
            for (String[] late : new String[][]{{"Page 7 <<<<<", "Page 10 >>>>>"}, {"Page 7 <<<<<", "Page 9 >>>>>"}}) {
                sp.getServer().runOnServer(server -> {
                    ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                    sendSlot(player, 51, named(ItemStack.EMPTY, late[0]));
                    sendSlot(player, 52, named(ItemStack.EMPTY, late[1]));
                });
                ctx.waitTicks(late[1].contains("10") ? 8 : 3);
                ItemTally.awaitIdle();
                check(thingsOnPage(ctx, 8).equals("Thing 8") && thingsOnPage(ctx, 9).equals("Thing 9"), "a page without its items isn't recorded");
            }
            ctx.waitTicks(10); // far later than on Wynncraft: now page 9's item is taken for page 8's
            sp.getServer().runOnServer(server -> sendPage(server, 8, true));
            ctx.waitTicks(1);
            ItemTally.awaitIdle();
            check(thingsOnPage(ctx, 8).equals("Thing 8"), "and is right as soon as they arrive");
            check(ctx.computeOnClient(c -> ItemTally.view().elsewhereAt == 0), "without a false alarm");
            ctx.runOnClient(c -> c.player.containerMenu.setCarried(ItemStack.EMPTY));

            // Clicking a trade puts it on the cursor until the server opens it
            open(ctx, sp, "trades");
            settle(ctx);
            // Without sending the click: this server would answer at once, Wynncraft only after a few ticks.
            ctx.runOnClient(c -> {
                ItemTally.onClickSent(c.player.containerMenu.containerId, 12, 0);
                c.player.containerMenu.clicked(12, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, c.player);
                check(!c.player.containerMenu.getCarried().isEmpty(), "the trade is on the cursor");
            });
            ctx.waitTicks(2);
            open(ctx, sp, "details_8000");
            settle(ctx);
            System.out.println("[AVOTEST] hemp: " + count(ctx, "Hemp String ★"));
            check(count(ctx, "Hemp String ★") == 8000, "looking at a trade doesn't change it");
            check(ctx.computeOnClient(c -> ItemTally.view().get("Hemp String ★").holdings.getFirst().item().note()).startsWith("Expired"), "and it's still known from the list");

            // Three tiers of the same material
            sp.getServer().runOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                JsonObject ingot = menus.get("details_sold").getAsJsonArray("slots").asList().stream().filter(e -> e.getAsJsonObject().get("slot").getAsInt() == 28).findFirst().orElseThrow().getAsJsonObject();
                for (int tier = 1; tier <= 3; tier++) {
                    JsonElement tiered = JsonParser.parseString(ingot.toString().replace("profession_tier_1", "profession_tier_" + tier));
                    player.getInventory().setItem(22 + tier, stack(server, tiered));
                }
                player.inventoryMenu.broadcastChanges();
            });
            ctx.waitTicks(20);
            settle(ctx);
            check(count(ctx, "Dernic Ingot ★") == 1 && count(ctx, "Dernic Ingot ★★") == 1 && count(ctx, "Dernic Ingot ★★★") == 1, "tiers are counted apart");

            // Moving an item from the bank to the inventory
            open(ctx, sp, "account_bank");
            settle(ctx);
            sp.getServer().runOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                ItemStack boots = player.containerMenu.getSlot(0).getItem().copy();
                player.containerMenu.getSlot(0).setByPlayer(ItemStack.EMPTY);
                player.getInventory().setItem(20, boots);
                player.containerMenu.broadcastChanges();
            });
            settle(ctx);
            check(count(ctx, "Unidentified Boots (Mythic)") == 4, "a moved item is counted once");
            ctx.takeScreenshot("tally-01-bank");

            // The overlay
            ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
            ctx.runOnClient(c -> { InventoryOverlay.isInteractedWith = true; InventoryOverlay.showOwned = false; });
            ctx.waitTicks(10);
            ctx.takeScreenshot("tally-02-all-items");
            click(ctx, "My items");
            ctx.waitTicks(5);
            ctx.takeScreenshot("tally-03-my-items");
            hover(ctx, "Unidentified Boots (Mythic)");
            ctx.takeScreenshot("tally-04-hovered");
            click(ctx, "Unidentified Boots (Mythic)");
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-05-copies");
            check(ctx.computeOnClient(c -> c.gui.screen() instanceof OwnedItemScreen), "clicking an item lists its copies");
            escape(ctx);
            ctx.runOnClient(c -> OwnedItems.openDetails("Syndicate's Tome of Hospitality I֎", c.gui.screen()));
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-05b-tomes");
            escape(ctx);
            click(ctx, "Scanned");
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-06-scanned");
            ctx.getInput().scroll(-6);
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-06b-scanned-classes");
            escape(ctx);
            ctx.runOnClient(c -> OwnedItems.openDetails("Warp", c.gui.screen()));
            ctx.waitTicks(2);
            moveTo(ctx, ctx.computeOnClient(c -> c.gui.screen().width / 2 - 60), ctx.computeOnClient(c -> c.gui.screen().height / 2 + 12));
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-07-warp-stats");
            ctx.getInput().pressKey(InputConstants.KEY_F);
            ctx.getInput().pressKey(InputConstants.KEY_F);
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-08-warp-lore-unseen");
            ctx.runOnClient(c -> c.gui.setScreen(new cf.avicia.avomod2.inventoryoverlay.gui.ObtainingInfoScreen(c.gui.screen(), ItemsDataHandler.items.get("Warp"), OwnedItems.icon("Warp"))));
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-09-item-info");

            for (String name : new String[]{"Hemp String", "Dernic Ingot"}) {
                ctx.runOnClient(c -> c.gui.setScreen(new OwnedItemScreen(null, name)));
                ctx.waitTicks(3);
                ctx.takeScreenshot("tally-09b-" + name.replace(" ", "-").toLowerCase());
            }

            // Show me where: the class, then the page, then the item
            ctx.runOnClient(c -> {
                Section bank = ItemTally.view().sections.stream().filter(s -> s.id().equals("aaaaaaa1.character_bank.1")).findFirst().orElseThrow();
                ItemFinder.start("Dernic Axe T12", bank);
                InventoryOverlay.isInteractedWith = false;
            });
            ctx.runOnClient(c -> cf.avicia.avomod2.client.configs.ConfigsHandler.configs.addProperty("classWeaponIcons", "Enabled")); // off by default
            open(ctx, sp, "class_menu");
            settle(ctx);
            ctx.takeScreenshot("tally-10-find-class");
            java.util.List<ItemStack> drawn = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
            cf.avicia.avomod2.client.customevents.RenderItemCallback.EVENT.register(drawn::add);
            ctx.waitTicks(2);
            check(ctx.computeOnClient(c -> {
                var menu = c.player.containerMenu;
                return drawn.stream().filter(s -> s != menu.getSlot(9).getItem() && ItemTally.itemName(s).equals("Warp")).distinct().count() >= 1
                        && drawn.stream().anyMatch(s -> s == menu.getSlot(9).getItem()) && drawn.stream().anyMatch(s -> s == menu.getSlot(10).getItem());
            }), "a known class has its main weapon drawn on its icon");
            // Wynncraft's textures aren't here, so with something that looks like them
            ctx.runOnClient(c -> {
                var menu = c.player.containerMenu;
                for (int slot : new int[]{9, 10}) menu.getSlot(slot).getItem().set(net.minecraft.core.component.DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse("avomod2-test:class_icon"));
                drawn.stream().filter(i -> menu.slots.stream().noneMatch(slot -> slot.getItem() == i) && ItemTally.itemName(i).equals("Warp"))
                        .forEach(i -> i.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse("avomod2-test:weapon")));
            });
            ctx.waitTicks(3);
            ctx.takeScreenshot("tally-10b-class-icons");
            check(ctx.computeOnClient(c -> {
                ItemStack icon = c.player.containerMenu.getSlot(9).getItem();
                var state = new net.minecraft.client.renderer.item.TrackingItemStackRenderState();
                c.getItemModelResolver().updateForTopItem(state, icon, net.minecraft.world.item.ItemDisplayContext.GUI, c.level, c.player, 0);
                boolean hadSymbol = quads(state).anyMatch(q -> q.materialInfo().tintIndex() != 0);
                ClassIcons.beforeSlots((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.gui.screen());
                ClassIcons.onItemResolved(icon, state);
                FlatQuads.Bounds tile = FlatQuads.visibleBounds(state);
                ItemStack w = icon.copy();
                w.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse("avomod2-test:weapon"));
                FlatQuads.Bounds weapon = ClassIcons.bounds(w);
                System.out.println("[AVOTEST] tile " + tile + ", weapon " + weapon + ", scale " + ClassIcons.scale(weapon, tile));
                return hadSymbol && quads(state).count() > 0 && quads(state).allMatch(q -> q.materialInfo().tintIndex() == 0)
                        && weapon.width() > tile.width() && weapon.width() * ClassIcons.scale(weapon, tile) < tile.width() - 2;
            }), "only the plain tile of the class icon is left, and the weapon fits in it");
            open(ctx, sp, "character_bank");
            settle(ctx);
            ctx.takeScreenshot("tally-11-find-item");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(c -> !ItemFinder.isTarget("Dernic Axe T12", "aaaaaaa1.character_bank.1")), "found, so no longer looking");

            ctx.runOnClient(c -> {
                Section tomes = ItemTally.view().sections.stream().filter(s -> s.kind() == StorageKind.TOMES).findFirst().orElseThrow();
                check(ItemFinder.canPointTo(tomes), "equipped tomes can be pointed to");
                ItemFinder.start("Tome of Triage Expertise I", tomes);
            });
            open(ctx, sp, "tomes");
            settle(ctx);
            ctx.takeScreenshot("tally-12-find-tome");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);

            Path folder = ctx.computeOnClient(ItemTallyGameTest::folder);
            ctx.waitTicks(120);
            check(Files.exists(folder.resolve("index.json")) && Files.exists(folder.resolve("account_bank.1.json.gz")), "saved in " + folder);
        } finally {
            ctx.runOnClient(c -> { InventoryOverlay.showOwned = false; InventoryOverlay.isInteractedWith = false; });
        }
    }

    private static Path folder(net.minecraft.client.Minecraft client) {
        return client.gameDirectory.toPath().resolve(cf.avicia.avomod2.client.configs.ConfigsHandler.getConfigPath("items").replace(".json", ""));
    }

    private void open(ClientGameTestContext ctx, TestSingleplayerContext sp, String name) {
        JsonObject menu = menus.get(name);
        sp.getServer().runOnServer(server -> {
            SimpleContainer contents = new SimpleContainer(54);
            for (JsonElement e : menu.getAsJsonArray("slots")) {
                int slot = e.getAsJsonObject().get("slot").getAsInt();
                if (slot < 54) contents.setItem(slot, stack(server, e));
            }
            server.getPlayerList().getPlayers().getFirst().openMenu(new SimpleMenuProvider((id, inventory, player) -> new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x6, id, inventory, contents, 6) {
                @Override
                public void clicked(int slot, int button, net.minecraft.world.inventory.ContainerInput input, net.minecraft.world.entity.player.Player who) {} // clicks never take anything, as in Wynncraft's menus
            }, Component.literal(menu.get("title").getAsString())));
        });
        ctx.waitTicks(3);
    }

    private static String thingsOnPage(ClientGameTestContext ctx, int page) {
        return ctx.computeOnClient(c -> ItemTally.view().sections.stream().filter(s -> s.id().equals("aaaaaaa1.character_bank." + page)).findFirst().orElseThrow()
                .items().stream().map(TallyItem::name).collect(java.util.stream.Collectors.joining(", ")));
    }

    /** Pages 5 and 6 are empty, the others have one item. */
    private static void sendPage(MinecraftServer server, int page, boolean turned) {
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        ItemStack paper = new ItemStack(net.minecraft.world.item.Items.PAPER);
        ItemStack next = named(paper, "Page " + (page + 1) + " >>>>>");
        sendSlot(player, 52, next);
        if (!turned) return;
        if (page == 2) for (int slot = 1; slot < 45; slot++) sendSlot(player, slot, ItemStack.EMPTY);
        if (page != 6) sendSlot(player, 0, page == 5 ? ItemStack.EMPTY : named(paper, "Thing " + page));
        sendSlot(player, 51, named(paper, "Page " + (page - 1) + " <<<<<"));
        sendSlot(player, 52, next);
    }

    private static void sendSlot(ServerPlayer player, int slot, ItemStack stack) {
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(player.containerMenu.containerId, player.containerMenu.incrementStateId(), slot, stack));
    }

    private static ItemStack named(ItemStack like, String name) {
        ItemStack stack = like.isEmpty() ? new ItemStack(net.minecraft.world.item.Items.PAPER) : like.copyWithCount(1);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private void fillInventory(TestSingleplayerContext sp, String name) {
        JsonArray slots = menus.get(name).getAsJsonArray("slots");
        sp.getServer().runOnServer(server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            for (JsonElement e : slots) player.inventoryMenu.getSlot(e.getAsJsonObject().get("slot").getAsInt()).setByPlayer(stack(server, e));
            player.inventoryMenu.broadcastChanges();
        });
    }

    private static ItemStack stack(MinecraftServer server, JsonElement slot) {
        return ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), slot.getAsJsonObject().get("stack")).getOrThrow();
    }

    private static void settle(ClientGameTestContext ctx) {
        ctx.waitTicks(25);
        ItemTally.awaitIdle();
    }

    private static long count(ClientGameTestContext ctx, String name) {
        return ctx.computeOnClient(c -> OwnedItems.amount(name));
    }

    private static void clickSlot(ClientGameTestContext ctx, int slot) {
        int[] at = ctx.computeOnClient(c -> {
            var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.gui.screen();
            var s = screen.getMenu().slots.get(slot);
            return new int[]{screen.leftPos + s.x + 8, screen.topPos + s.y + 8};
        });
        moveTo(ctx, at[0], at[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
    }

    private static void hover(ClientGameTestContext ctx, String text) {
        int[] at = ctx.computeOnClient(c -> net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(c.gui.screen()).stream()
                .filter(w -> w.getMessage().getString().replaceAll("§.", "").equals(text)).findFirst()
                .map((AbstractWidget w) -> new int[]{w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2})
                .orElseThrow(() -> new AssertionError("no button " + text)));
        moveTo(ctx, at[0], at[1]);
        ctx.waitTicks(3);
    }

    private static void click(ClientGameTestContext ctx, String text) {
        hover(ctx, text);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
    }

    private static void escape(ClientGameTestContext ctx) {
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(5);
    }

    private static void moveTo(ClientGameTestContext ctx, int x, int y) {
        double scale = ctx.computeOnClient(c -> (double) c.getWindow().getGuiScale());
        ctx.getInput().setCursorPos((x + 0.5) * scale, (y + 0.5) * scale);
        ctx.waitTicks(1);
    }

    private static void check(boolean ok, String what) {
        System.out.println("[AVOTEST] " + (ok ? "ok: " : "FAILED: ") + what);
        if (!ok) throw new AssertionError(what);
    }

    private static java.util.stream.Stream<net.minecraft.client.resources.model.geometry.BakedQuad> quads(net.minecraft.client.renderer.item.ItemStackRenderState state) {
        return java.util.Arrays.stream(state.layers).limit(state.activeLayerCount).flatMap(l -> l.quads.all().stream());
    }
}
