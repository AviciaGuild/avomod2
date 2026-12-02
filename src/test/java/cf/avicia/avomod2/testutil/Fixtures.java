package cf.avicia.avomod2.testutil;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Loads redacted real Wynncraft texts (one {"name", "json"} object per line) captured with Fieldnotes. */
public final class Fixtures {
    private Fixtures() {}

    public static Map<String, Text> load(String resource) {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
        Map<String, Text> out = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                Fixtures.class.getResourceAsStream(resource), resource), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                out.put(obj.get("name").getAsString(), TextCodecs.CODEC.parse(JsonOps.INSTANCE, obj.get("json")).getOrThrow());
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return out;
    }
}
