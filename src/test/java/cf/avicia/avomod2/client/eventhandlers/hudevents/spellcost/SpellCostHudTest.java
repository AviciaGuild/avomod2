package cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

/** Real Wynncraft action bars and weapon lore lines (Fieldnotes captures, December 2026). */
class SpellCostHudTest {
    private static final Map<String, JsonElement> FIXTURES = new HashMap<>();

    @BeforeAll
    static void load() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                SpellCostHudTest.class.getResourceAsStream("/spellcost/wynncraft-spellcost-2026-12.jsonl")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                FIXTURES.put(obj.get("name").getAsString(), obj.get("json"));
            }
        }
    }

    private static Component fixture(String name) {
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, Objects.requireNonNull(FIXTURES.get(name), name)).getOrThrow();
    }

    @Test
    void readsCastsFromTheActionBar() {
        assertEquals(Optional.of(new SpellCostHud.Cast("Meteor", 16)), SpellCostHud.parseCast(fixture("cast_meteor_16")));
        assertEquals(Optional.of(new SpellCostHud.Cast("Teleport", 1)), SpellCostHud.parseCast(fixture("cast_teleport_1")));
        assertEquals(Optional.empty(), SpellCostHud.parseCast(fixture("idle")));
        assertEquals(Optional.empty(), SpellCostHud.parseCast(fixture("combo_r")));
    }

    @Test
    void readsManaNotHealth() {
        assertEquals(OptionalInt.of(157), SpellCostHud.parseMana(fixture("cast_meteor_16")));
        assertEquals(OptionalInt.of(173), SpellCostHud.parseMana(fixture("cast_teleport_1")));
        assertEquals(OptionalInt.of(174), SpellCostHud.parseMana(fixture("idle")));
        assertEquals(OptionalInt.of(174), SpellCostHud.parseMana(fixture("combo_r")));
    }

    @Test
    void classOnlyWhenTheRequirementIsMet() {
        assertEquals(Optional.of(WynnClass.MAGE), SpellCostHud.classOf(List.of(fixture("lore_class_mage_ok"))));
        // A shaman relik held on a mage: ✘ before the class type
        assertEquals(Optional.empty(), SpellCostHud.classOf(List.of(fixture("lore_class_shaman_wrong"))));
        assertEquals(Optional.empty(), SpellCostHud.classOf(List.of(Component.literal("Combat Level 99"))));
    }
}
