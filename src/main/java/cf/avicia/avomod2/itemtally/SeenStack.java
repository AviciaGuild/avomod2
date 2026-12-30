package cf.avicia.avomod2.itemtally;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.StreamSupport;

/** A stack in a menu slot, encoded only when needed. */
final class SeenStack {
    final int slot;
    final int count;
    private final Supplier<JsonObject> encoder;
    private final Supplier<ItemData> data;
    private JsonObject json;

    SeenStack(int slot, int count, Supplier<JsonObject> encoder, Supplier<ItemData> data) {
        this.slot = slot;
        this.count = count;
        this.encoder = encoder;
        this.data = data;
    }

    SeenStack(int slot, int count, JsonObject json) {
        this(slot, count, () -> json, () -> ItemData.fromStack(json));
    }

    JsonObject json() {
        if (json == null) json = encoder.get();
        return json;
    }

    ItemData data() {
        return data.get();
    }

    String name() {
        return json().get("components") instanceof JsonObject c ? WynnText.plain(c.get("minecraft:custom_name")) : "";
    }

    /** The tooltip as a player reads it, without empty lines. */
    List<String> lore() {
        if (!(json().get("components") instanceof JsonObject c) || !(c.get("minecraft:lore") instanceof JsonArray lore)) return List.of();
        return StreamSupport.stream(lore.spliterator(), false).map((JsonElement line) -> WynnText.plain(line)).filter(s -> !s.isEmpty()).toList();
    }

    static SeenStack at(List<SeenStack> stacks, int slot) {
        for (SeenStack stack : stacks) if (stack.slot == slot) return stack;
        return null;
    }
}
