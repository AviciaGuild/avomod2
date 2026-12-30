package cf.avicia.avomod2.itemtally;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Real Wynncraft menus captured with Fieldnotes: names, class ids and playtimes changed, and most items left out. */
final class Menus {
    record Menu(String title, List<SeenStack> stacks) {
        SeenStack at(int slot) {
            return Objects.requireNonNull(SeenStack.at(stacks, slot));
        }

        /** The same menu with one slot changed; null empties it. */
        Menu with(int slot, SeenStack stack) {
            List<SeenStack> changed = new ArrayList<>(stacks.stream().filter(s -> s.slot != slot).toList());
            if (stack != null) changed.add(new SeenStack(slot, stack.count, stack.json()));
            return new Menu(title, changed);
        }

        Menu without(int slot) {
            return with(slot, null);
        }
    }

    private static final Map<String, Menu> MENUS = new HashMap<>();

    static {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                Menus.class.getResourceAsStream("/itemtally/wynncraft-menus-2026-12.jsonl")), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                JsonObject menu = JsonParser.parseString(line).getAsJsonObject();
                List<SeenStack> stacks = new ArrayList<>();
                for (JsonElement e : menu.getAsJsonArray("slots")) {
                    JsonObject stack = e.getAsJsonObject().getAsJsonObject("stack");
                    stacks.add(new SeenStack(e.getAsJsonObject().get("slot").getAsInt(), stack.get("count").getAsInt(), stack));
                }
                MENUS.put(menu.get("name").getAsString(), new Menu(menu.get("title").getAsString(), stacks));
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Menus() {}

    static Menu get(String name) {
        return Objects.requireNonNull(MENUS.get(name), name);
    }

    /** A made up item without tooltip pages. */
    static SeenStack item(int slot, String name, int count, String... lore) {
        JsonObject stack = new JsonObject(), components = new JsonObject();
        JsonArray lines = new JsonArray();
        for (String line : lore) lines.add(line);
        components.addProperty("minecraft:custom_name", name);
        components.add("minecraft:lore", lines);
        stack.addProperty("id", "minecraft:paper");
        stack.addProperty("count", count);
        stack.add("components", components);
        return new SeenStack(slot, count, stack);
    }
}
