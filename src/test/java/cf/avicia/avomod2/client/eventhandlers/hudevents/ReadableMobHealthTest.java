package cf.avicia.avomod2.client.eventhandlers.hudevents;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Real Wynncraft boss bars (December 2026, player names redacted). */
class ReadableMobHealthTest {
    private static final Map<String, JsonElement> FIXTURES = new HashMap<>();

    @BeforeAll
    static void load() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                ReadableMobHealthTest.class.getResourceAsStream("/bossbar/wynncraft-bossbars-2026-12.jsonl")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                FIXTURES.put(obj.get("name").getAsString(), obj.get("json"));
            }
        }
    }

    private static Component bar(String name) {
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, Objects.requireNonNull(FIXTURES.get(name), name)).getOrThrow();
    }

    private static String fontOf(Component text, String glyph) {
        return text.visitUnbounded((style, s) -> s.contains(glyph) && style.getFont() instanceof FontDescription.Resource f
                ? Optional.of(f.id().toString()) : Optional.<String>empty(), Style.EMPTY).orElse(null);
    }

    @Test
    void mobHealthIsShortenedAndIconsKeepTheirFont() {
        Component original = bar("mob_infantry_1536");
        assertEquals("minecraft:common", fontOf(original, ""));

        Component shortened = ReadableMobHealth.shortenHealth(original);
        assertTrue(shortened.getString().contains("1.5K§4❤"), shortened.getString());
        assertFalse(shortened.getString().contains("1536"));
        // The Dam/Def icons are custom-font glyphs; the old implementation flattened them to plain text.
        assertEquals("minecraft:common", fontOf(shortened, ""));
        assertEquals("minecraft:common", fontOf(shortened, ""));
        assertEquals(original.getString().replace("1536", "1.5K"), shortened.getString());
    }

    @Test
    void alreadyShortHealthIsLeftAlone() {
        Component bar = bar("mob_citizen_864k");
        assertSame(bar, ReadableMobHealth.shortenHealth(bar));
    }

    @Test
    void bombBarWithDigitsInThePlayerNameIsLeftAlone() {
        JsonElement json = FIXTURES.get("bomb_chest_loot").deepCopy();
        String withDigits = json.toString().replace("Player7", "xipp2001");
        Component bar = ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(withDigits)).getOrThrow();
        assertTrue(bar.getString().contains("xipp2001"));
        assertSame(bar, ReadableMobHealth.shortenHealth(bar), "old implementation turned this into xipp2.0K");
    }

    @Test
    void otherBarsAreLeftAlone() {
        for (String name : new String[]{"bomb_chest_loot", "level_xp", "area_banner_caritat"}) {
            Component bar = bar(name);
            assertSame(bar, ReadableMobHealth.shortenHealth(bar), name);
        }
    }
}
