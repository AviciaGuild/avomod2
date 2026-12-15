package cf.avicia.avomod2.test;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * How avomod's chat features behave with Wynntils chat tabs. Runs with -Pwynntils=/path/to/wynntils.jar (see
 * build.gradle), which puts Wynntils on the game test classpath, or with -PchatTest for the same checks on vanilla chat. Wynntils is reached through reflection so the
 * test compiles without it.
 *
 * Feeds the redacted real chat fixtures through the system chat packet handler (the path Wynncraft messages take),
 * then reports which Wynntils tabs each message ended up in and how it reads there, for several avomod configs.
 * Report: build/run/clientGameTest/wynntils-chat-tabs-report.txt
 */
@SuppressWarnings("UnstableApiUsage")
public class WynntilsChatTabsGameTest implements FabricClientGameTest {
    private final List<String> report = new ArrayList<>();
    /** Times avomod's chat features ran (counted by TriggerChatEventsMixin). */
    public static volatile int featureRuns = 0;
    /** Commands the client sent (recorded by SendCommandMixin). */
    public static final List<String> sentCommands = java.util.Collections.synchronizedList(new ArrayList<>());
    private static final boolean WYNNTILS = FabricLoader.getInstance().isModLoaded("wynntils");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (!Boolean.getBoolean("avotest.chatTabsOnly")) return; // only with -PchatTest or -Pwynntils
        Map<String, Component> fixtures = loadFixtures();
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getConnection().waitForChunksRender();
            if (WYNNTILS) ctx.runOnClient(c -> enableChatTabs());
            report.add("Wynntils loaded: " + WYNNTILS);

            Map<String, String> original = new LinkedHashMap<>();
            for (String key : List.of("disableAll", "chatTimestamps", "revealNicks", "clickToSayCongrats", "stackDuplicateMessages")) {
                original.put(key, ConfigsHandler.getConfig(key));
            }
            try {
                scenario(ctx, fixtures, "avomod disabled (baseline)", Map.of("disableAll", "Enabled"));
                scenario(ctx, fixtures, "avomod, timestamps on", Map.of("disableAll", "Disabled", "chatTimestamps", "Enabled"));
                scenario(ctx, fixtures, "avomod, timestamps off", Map.of("disableAll", "Disabled", "chatTimestamps", "Disabled"));
            } finally {
                original.forEach((k, v) -> { if (v != null) ConfigsHandler.updateConfigs(k, v); });
            }
            ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
            ctx.waitTicks(5);
            ctx.takeScreenshot("wynntils-chat-tabs");
            ctx.setScreen(() -> null);
            clickBombBell(ctx, fixtures.get("bomb_bell_profession_speed"));
        }
        try {
            Path out = ctx.computeOnClient(c -> c.gameDirectory.toPath()).resolve("wynntils-chat-tabs-report.txt");
            Files.write(out, report);
            System.out.println("[AVOTEST] chat tab report: " + out);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void scenario(ClientGameTestContext ctx, Map<String, Component> fixtures, String name, Map<String, String> configs) {
        configs.forEach(ConfigsHandler::updateConfigs);
        ConfigsHandler.updateConfigs("revealNicks", "Enabled");
        ConfigsHandler.updateConfigs("clickToSayCongrats", "Enabled");
        ConfigsHandler.updateConfigs("stackDuplicateMessages", "Enabled");
        ctx.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
        // Wynntils resets its tabs' state on clear; keep the tab chats themselves clean too
        ctx.runOnClient(c -> forEachTab((tab, chat) -> chat.clearMessages(false)));
        ctx.waitTick();

        report.add("=== " + name + " ===");
        for (Map.Entry<String, Component> e : fixtures.entrySet()) {
            featureRuns = 0;
            ctx.runOnClient(c -> c.getConnection().handleSystemChat(new ClientboundSystemChatPacket(e.getValue(), false)));
            ctx.waitTick();
            Map<String, List<String>> landed = new LinkedHashMap<>();
            ctx.runOnClient(c -> forEachTab((tab, chat) -> {
                if (!chat.allMessages.isEmpty()) {
                    landed.put(tab, chat.allMessages.stream().map(m -> m.content().getString()).toList());
                }
            }));
            // Group tabs by what they show, so a message seen identically in All and Guild is one line
            Map<String, List<String>> byText = new LinkedHashMap<>();
            landed.forEach((tab, msgs) -> msgs.forEach(m -> byText.computeIfAbsent(m, k -> new ArrayList<>()).add(tab)));
            report.add(String.format("%-30s avomod ran %dx%s", e.getKey(), featureRuns, byText.isEmpty() ? "  [in no tab]" : ""));
            byText.forEach((text, tabs) -> report.add("      " + tabs + " " + printable(text)));
            ctx.runOnClient(c -> forEachTab((tab, chat) -> chat.clearMessages(false)));
            ctx.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
        }
        // The same message twice in a row: does duplicate stacking still work?
        Component guild = fixtures.get("guild_with_rank_pill");
        for (int i = 0; i < 3; i++) {
            ctx.runOnClient(c -> c.getConnection().handleSystemChat(new ClientboundSystemChatPacket(guild, false)));
            ctx.waitTick();
        }
        ctx.runOnClient(c -> forEachTab((tab, chat) -> report.add(String.format("  dup x3 in %-8s -> %d message(s): %s", tab,
                chat.allMessages.size(), chat.allMessages.stream().map(m -> printable(m.content().getString())).toList()))));
        ctx.runOnClient(c -> forEachTab((tab, chat) -> chat.clearMessages(false)));
        report.add("");
    }

    /** Holds the mouse on a bomb bell for 10 ticks with chat open: should send /switch exactly once. */
    private void clickBombBell(ClientGameTestContext ctx, Component bombMessage) {
        ConfigsHandler.updateConfigs("bombBellTracker", "Enabled");
        ConfigsHandler.updateConfigs("bombBellSwitchWorld", "Enabled");
        ctx.runOnClient(c -> c.getConnection().handleSystemChat(new ClientboundSystemChatPacket(bombMessage, false)));
        ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
        ctx.waitTicks(5);
        float[] box = ctx.computeOnClient(c -> {
            try {
                Field f = Class.forName("cf.avicia.avomod2.client.eventhandlers.hudevents.BombBellTracker").getDeclaredField("bombBellCoordinates");
                f.setAccessible(true);
                Object coords = ((Map<?, ?>) f.get(null)).values().stream().findFirst().orElse(null);
                if (coords == null) return null;
                float[] out = new float[4];
                String[] names = {"startX", "startY", "endX", "endY"};
                for (int i = 0; i < 4; i++) {
                    Field g = coords.getClass().getDeclaredField(names[i]);
                    g.setAccessible(true);
                    out[i] = g.getFloat(coords);
                }
                return out;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        if (box == null) {
            report.add("bomb bell click: no bomb bell drawn, skipped");
            return;
        }
        double scale = ctx.computeOnClient(c -> (double) c.getWindow().getGuiScale());
        sentCommands.clear();
        ctx.getInput().setCursorPos((box[0] + box[2]) / 2 * scale, (box[1] + box[3]) / 2 * scale);
        ctx.getInput().holdMouseFor(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 10);
        ctx.waitTicks(2);
        List<String> switches = sentCommands.stream().filter(cmd -> cmd.startsWith("switch")).toList();
        report.add("bomb bell click held 10 ticks -> " + switches.size() + " /switch command(s): " + switches);
        ctx.takeScreenshot("bomb-bell-click");
        ctx.setScreen(() -> null);
    }

    private static String printable(String s) {
        StringBuilder b = new StringBuilder();
        s.codePoints().forEach(cp -> {
            if (cp == '\n') b.append("\\n");
            else if (cp >= 0xE000 && cp <= 0xF8FF || cp >= 0xF0000) { /* custom-font glyphs: drop */ }
            else b.appendCodePoint(cp);
        });
        return b.toString().replaceAll("§.", "").replaceAll(" +", " ").trim();
    }

    // --- Wynntils through reflection ---

    private static Object service() throws Exception {
        return Class.forName("com.wynntils.core.components.Services").getField("ChatTab").get(null);
    }

    private static void enableChatTabs() {
        try {
            Object service = service();
            Method getTabCount = service.getClass().getMethod("getTabCount");
            if ((int) getTabCount.invoke(service) == 0) {
                throw new IllegalStateException("Wynntils has no chat tabs configured");
            }
            service.getClass().getMethod("enable").invoke(service);
            System.out.println("[AVOTEST] Wynntils chat tabs enabled: " + service.getClass().getMethod("isEnabled").invoke(service)
                    + ", hud chat = " + Minecraft.getInstance().gui.hud.getChat().getClass().getName());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private interface TabVisitor { void visit(String tab, ChatComponent chat); }

    private static void forEachTab(TabVisitor visitor) {
        if (!WYNNTILS) {
            visitor.visit("Vanilla", Minecraft.getInstance().gui.hud.getChat());
            return;
        }
        try {
            Object service = service();
            List<?> tabs = (List<?>) service.getClass().getMethod("getChatTabs").invoke(service);
            Method getChat = service.getClass().getMethod("getChatComponent", Class.forName("com.wynntils.services.chat.type.ChatTab"));
            for (Object tab : tabs) {
                String name = (String) tab.getClass().getMethod("name").invoke(tab);
                Optional<?> chat = (Optional<?>) getChat.invoke(service, tab);
                chat.ifPresent(cc -> visitor.visit(name, (ChatComponent) cc));
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Map<String, Component> loadFixtures() {
        Map<String, Component> out = new LinkedHashMap<>();
        try {
            for (String line : Files.readAllLines(Path.of(System.getProperty("avotest.chatFixtures")))) {
                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                out.put(obj.get("name").getAsString(), ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, obj.get("json")).getOrThrow());
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return out;
    }
}
