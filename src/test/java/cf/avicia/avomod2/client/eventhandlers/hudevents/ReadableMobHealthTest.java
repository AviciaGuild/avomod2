package cf.avicia.avomod2.client.eventhandlers.hudevents;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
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
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                ReadableMobHealthTest.class.getResourceAsStream("/bossbar/wynncraft-bossbars-2026-12.jsonl")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                FIXTURES.put(obj.get("name").getAsString(), obj.get("json"));
            }
        }
    }

    private static Text bar(String name) {
        return TextCodecs.CODEC.parse(JsonOps.INSTANCE, Objects.requireNonNull(FIXTURES.get(name), name)).getOrThrow();
    }

    private static String fontOf(Text text, String glyph) {
        return text.visit((style, s) -> s.contains(glyph) && style.getFont() instanceof StyleSpriteSource.Font f
                ? Optional.of(f.id().toString()) : Optional.<String>empty(), Style.EMPTY).orElse(null);
    }

    @Test
    void mobHealthIsShortenedAndIconsKeepTheirFont() {
        Text original = bar("mob_infantry_1536");
        assertEquals("minecraft:common", fontOf(original, ""));

        Text shortened = ReadableMobHealth.shortenHealth(original);
        assertTrue(shortened.getString().contains("1.5K§4❤"), shortened.getString());
        assertFalse(shortened.getString().contains("1536"));
        // The Dam/Def icons are custom-font glyphs; the old implementation flattened them to plain text.
        assertEquals("minecraft:common", fontOf(shortened, ""));
        assertEquals("minecraft:common", fontOf(shortened, ""));
        assertEquals(original.getString().replace("1536", "1.5K"), shortened.getString());
    }

    @Test
    void alreadyShortHealthIsLeftAlone() {
        Text bar = bar("mob_citizen_864k");
        assertSame(bar, ReadableMobHealth.shortenHealth(bar));
    }

    @Test
    void bombBarWithDigitsInThePlayerNameIsLeftAlone() {
        JsonElement json = FIXTURES.get("bomb_chest_loot").deepCopy();
        String withDigits = json.toString().replace("Player7", "xipp2001");
        Text bar = TextCodecs.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(withDigits)).getOrThrow();
        assertTrue(bar.getString().contains("xipp2001"));
        assertSame(bar, ReadableMobHealth.shortenHealth(bar), "old implementation turned this into xipp2.0K");
    }

    @Test
    void otherBarsAreLeftAlone() {
        for (String name : new String[]{"bomb_chest_loot", "level_xp", "area_banner_caritat"}) {
            Text bar = bar(name);
            assertSame(bar, ReadableMobHealth.shortenHealth(bar), name);
        }
    }
}
