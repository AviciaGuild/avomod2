package cf.avicia.avomod2.client.hud;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.core.CustomFile;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * The HUD editor with real mouse input, starting from the files an older avomod left behind. Only runs with
 * ./gradlew runClientGameTest -PhudTest. Screenshots: build/run/clientGameTest/screenshots/*hud-*
 */
@SuppressWarnings("UnstableApiUsage")
public class HudEditorGameTest implements FabricClientGameTest {
    /** A locations.json from 1.6.3 with some elements moved, one of them partly off the screen. */
    private static final String OLD_LOCATIONS = """
            {"weeklyWars":"0.9958333,0.013888889,false","worldInfoOnTab":"1,0.7,false","attacksMenu":"0.98,0.2,false",
            "tabStatusDisplay":"0.4,.1,true","warDPS":"-0.01,0.3,true","bombBellTracker":"1,0.4,false","territoryName":"1,0.75,false",
            "totemPreview":"0,0.55,true","spawnSpotsNext":"0.1,0.9,true","spellCostHud":"0.5,0.6,center","resourceTickHud":"1,0.05,false"}""";

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (!Boolean.getBoolean("avotest.hudOnly")) return;
        String oldConfigs = ctx.computeOnClient(c -> read("configs").toString());
        String oldLocations = ctx.computeOnClient(c -> read("locations").toString());
        String oldStyles = ctx.computeOnClient(c -> read("hudstyles").toString());
        JsonObject seeded = JsonParser.parseString(OLD_LOCATIONS).getAsJsonObject();
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getConnection().waitForChunksRender();
            int guiScale = ctx.computeOnClient(c -> c.options.guiScale().get());
            ctx.runOnClient(c -> { c.options.guiScale().set(1); c.resizeGui(); });
            ctx.waitTicks(5);
            ctx.runOnClient(c -> {
                JsonObject configs = read("configs");
                configs.remove("spellTimerHud");
                configs.addProperty("spellCostHud", "Enabled");
                file("configs").writeJson(configs);
                file("locations").writeJson(seeded);
                file("hudstyles").writeJson("{}");
                ConfigsHandler.initializeConfigs();
                HudStore.load();
            });
            check(ctx.computeOnClient(c -> hud("spellTimerHud").enabled()), "whoever had the spell costs on gets the timer too");
            int[] costs = bounds(ctx, "spellCostHud"), timer = bounds(ctx, "spellTimerHud");
            check(timer[1] == costs[3] + 2 && timer[0] == costs[0] && timer[2] == costs[2], "the timer starts under the costs");

            open(ctx);
            ctx.takeScreenshot("hud-01-editor");
            close(ctx);
            check(ctx.computeOnClient(c -> read("locations")).equals(seeded), "opening and closing changes no saved place");

            // Dragging moves one element and nothing else.
            open(ctx);
            int[] before = bounds(ctx, "bombBellTracker");
            moveTo(ctx, before[0] + 5, before[1] + 5);
            ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(2);
            moveTo(ctx, before[0] - 95, before[1] + 40);
            ctx.waitTicks(2);
            ctx.takeScreenshot("hud-02-dragging");
            ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(2);
            int[] after = bounds(ctx, "bombBellTracker");
            check(Math.abs(after[0] - before[0] + 100) <= 5 && Math.abs(after[1] - before[1] - 35) <= 5, "dragged by the mouse");
            ctx.takeScreenshot("hud-03-selected");

            // Scrolling resizes, Ctrl+Z takes it back.
            ctx.getInput().scroll(3);
            ctx.waitTicks(2);
            float size = ctx.computeOnClient(c -> hud("bombBellTracker").number("size"));
            check(Math.abs(size - 1.05F) < 0.001 || Math.abs(size - 1.15F) < 0.001, "scrolling resizes: " + size);
            undo(ctx);
            check(ctx.computeOnClient(c -> hud("bombBellTracker").number("size")) == 1F, "undo takes the size back");
            check(java.util.Arrays.equals(after, bounds(ctx, "bombBellTracker")), "undo keeps the earlier move");
            close(ctx);
            JsonObject saved = ctx.computeOnClient(c -> read("locations"));
            check(!saved.get("bombBellTracker").equals(seeded.get("bombBellTracker")), "the new place is saved");
            saved.remove("bombBellTracker");
            JsonObject others = seeded.deepCopy();
            others.remove("bombBellTracker");
            check(saved.equals(others), "all other places are untouched");

            // The style panel of the spell timer.
            open(ctx);
            int[] t = bounds(ctx, "spellTimerHud");
            click(ctx, (t[0] + t[2]) / 2, t[1] + 1);
            ctx.takeScreenshot("hud-04-timer-panel");
            boolean onRight = (t[0] + t[2]) / 2 < ctx.computeOnClient(c -> c.gui.screen().width) / 2F;
            int panelX = onRight ? ctx.computeOnClient(c -> c.gui.screen().width) - HudStylePanel.WIDTH - 6 : 6;
            int rows = 32 + 18;
            click(ctx, panelX + 100, rows + 15 * 5 + 7); // on/off, size, background, shadow, only active, bar
            check(!ctx.computeOnClient(c -> hud("spellTimerHud").on("bar")), "clicking a toggle row turns it off");
            undo(ctx);
            check(ctx.computeOnClient(c -> hud("spellTimerHud").on("bar")), "undo turns it back on");
            click(ctx, panelX + 100, rows + 15 * 2 + 7);
            click(ctx, panelX + 80, rows + 15 * 3 + 12);
            ctx.takeScreenshot("hud-05-colour-picker");
            check(ctx.computeOnClient(c -> hud("spellTimerHud").color("background")) >>> 24 != 0, "picking a colour makes a transparent background visible");
            // Every element has a working panel.
            for (int i = 0; i < HudElements.ALL.size(); i++) {
                int index = i;
                ctx.runOnClient(c -> ((HudEditor) c.gui.screen()).select(HudElements.ALL.get(index)));
                ctx.waitTicks(2);
                ctx.takeScreenshot("hud-06-" + HudElements.ALL.get(i).key);
            }

            // Pointing at a part explains it, clicking it finds its row, and the row turns it off.
            ctx.runOnClient(c -> ((HudEditor) c.gui.screen()).select(null));
            int[] who = part(ctx, "attacksMenu", "announcer");
            moveTo(ctx, who[0], who[1]);
            ctx.waitTicks(2);
            ctx.takeScreenshot("hud-06x-part-explained");
            click(ctx, who[0], who[1]);
            ctx.takeScreenshot("hud-06y-part-clicked");
            int row = ctx.computeOnClient(c -> hud("attacksMenu").options.indexOf(hud("attacksMenu").option("announcer"))) + 1;
            click(ctx, 60, rows + 15 * row + 7);
            check(!ctx.computeOnClient(c -> hud("attacksMenu").on("announcer")), "a part is turned off in its row");
            moveTo(ctx, 60, rows + 15 * (row - 5) + 7);
            ctx.waitTicks(2);
            ctx.takeScreenshot("hud-06y2-row-hovered");
            // Everything that can be seen belongs to an option that exists.
            ctx.runOnClient(c -> HudElements.ALL.forEach(e -> e.sample().regions().forEach(r -> e.option(r.optionId()))));

            // The panel can be dragged out of the way.
            ctx.runOnClient(c -> ((HudEditor) c.gui.screen()).select(hud("weeklyWars")));
            moveTo(ctx, 100, 40);
            ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(1);
            moveTo(ctx, 300, 140);
            ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(1);
            ctx.takeScreenshot("hud-06z-panel-dragged");

            // A compact style for the costs, and a text-only timer.
            ctx.runOnClient(c -> {
                HudStore.reset("spellTimerHud");
                for (String[] s : new String[][]{{"spellCostHud", "combo.shown", "false"}, {"spellCostHud", "name.shown", "false"},
                        {"spellCostHud", "tileWidth", "28"}, {"spellTimerHud", "bar.shown", "false"}, {"spellTimerHud", "seconds.shown", "true"},
                        {"spellTimerHud", "spell.shown", "true"}, {"warDPS", "size", "1.35"}, {"attacksMenu", "announcer.shown", "false"},
                        {"attacksMenu", "announcedAge.shown", "false"}, {"attacksMenu", "defenseText", "Short"}, {"attacksMenu", "timePlace", "First"}}) {
                    HudStore.setStyle(s[0], s[1], s[2]);
                }
                ((HudEditor) c.gui.screen()).select(null);
            });
            ctx.waitTicks(2);
            ctx.takeScreenshot("hud-07-restyled");
            ctx.runOnClient(c -> HudStore.setStyle("spellCostHud", "layout", "Grid"));
            ctx.waitTicks(2);
            ctx.takeScreenshot("hud-08-grid");
            ctx.runOnClient(c -> { c.options.guiScale().set(guiScale); c.resizeGui(); });
            ctx.waitTicks(2);
            ctx.takeScreenshot("hud-09-small-screen");
            close(ctx);
            check(ctx.computeOnClient(c -> read("hudstyles")).getAsJsonObject("spellCostHud").get("layout").getAsString().equals("Grid"),
                    "styles are saved");

            // What the next launch does: forget everything and read the files again.
            int[] placed = bounds(ctx, "bombBellTracker");
            ctx.runOnClient(c -> {
                HudStore.restore(new HudStore.Snapshot(new JsonObject(), new JsonObject()));
                ConfigsHandler.configs = null;
            });
            check(!java.util.Arrays.equals(placed, bounds(ctx, "bombBellTracker")), "nothing is left in memory");
            ctx.runOnClient(c -> { ConfigsHandler.initializeConfigs(); HudStore.load(); });
            check(java.util.Arrays.equals(placed, bounds(ctx, "bombBellTracker")), "moved places survive a restart");
            check(ctx.computeOnClient(c -> hud("spellCostHud").choice("layout").equals("Grid") && !hud("spellCostHud").on("name")
                    && hud("warDPS").number("size") == 1.35F && !hud("attacksMenu").on("announcer")), "styles survive a restart");
            check(ctx.computeOnClient(c -> hud("spellTimerHud").enabled()), "on/off survives a restart");
        } finally {
            ctx.runOnClient(c -> {
                file("configs").writeJson(oldConfigs);
                file("locations").writeJson(oldLocations);
                file("hudstyles").writeJson(oldStyles);
                ConfigsHandler.initializeConfigs();
                HudStore.load();
            });
        }
    }

    private static void check(boolean ok, String what) {
        System.out.println("[AVOTEST] " + (ok ? "ok: " : "FAILED: ") + what);
        if (!ok) throw new AssertionError(what);
    }

    private static CustomFile file(String name) {
        return new CustomFile(ConfigsHandler.getConfigPath(name));
    }

    private static JsonObject read(String name) {
        return file(name).readJson();
    }

    private static HudElement hud(String key) {
        return HudElements.ALL.stream().filter(e -> e.key.equals(key)).findFirst().orElseThrow();
    }

    /** left, top, right, bottom in GUI pixels */
    private static int[] bounds(ClientGameTestContext ctx, String key) {
        return ctx.computeOnClient(c -> {
            HudBox box = hud(key).sample();
            return new int[]{box.left, box.top, box.left + Math.round(box.screenWidth()), box.top + Math.round(box.screenHeight())};
        });
    }

    /** The middle of an option's first region. */
    private static int[] part(ClientGameTestContext ctx, String key, String option) {
        return ctx.computeOnClient(c -> hud(key).sample().regions().stream().filter(r -> r.optionId().equals(option)).findFirst()
                .map(r -> new int[]{(int) (r.x() + r.width() / 2), (int) (r.y() + r.height() / 2)}).orElseThrow());
    }

    private static void open(ClientGameTestContext ctx) {
        ctx.setScreen(HudEditor::new);
        ctx.waitTicks(2);
    }

    private static void close(ClientGameTestContext ctx) {
        ctx.setScreen(() -> null);
        ctx.waitTicks(2);
    }

    private static void undo(ClientGameTestContext ctx) {
        ctx.runOnClient(c -> c.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(InputConstants.KEY_Z, 'z', InputConstants.MOD_CONTROL, false)));
        ctx.waitTicks(1);
    }

    private static void moveTo(ClientGameTestContext ctx, int x, int y) {
        double scale = ctx.computeOnClient(c -> (double) c.getWindow().getGuiScale());
        ctx.getInput().setCursorPos((x + 0.5) * scale, (y + 0.5) * scale);
        ctx.waitTicks(1);
    }

    private static void click(ClientGameTestContext ctx, int x, int y) {
        moveTo(ctx, x, y);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(2);
    }
}
