package cf.avicia.avomod2.client.hud;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.core.CustomFile;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** The saved placements (locations.json) and styles (hudstyles.json). Only what differs from the defaults is added. */
public class HudStore {
    private static JsonObject locations = new JsonObject();
    /** Element key -> option id -> value. */
    private static JsonObject styles = new JsonObject();

    /** Everything that can be undone in the editor. */
    record Snapshot(JsonObject locations, JsonObject styles) {}

    public static void load() {
        locations = new CustomFile(ConfigsHandler.getConfigPath("locations")).readJson();
        styles = new CustomFile(ConfigsHandler.getConfigPath("hudstyles")).readJson();
    }

    public static void save() {
        new CustomFile(ConfigsHandler.getConfigPath("locations")).writeJson(locations);
        new CustomFile(ConfigsHandler.getConfigPath("hudstyles")).writeJson(styles);
    }

    static String location(String key) {
        return text(locations.get(key));
    }

    static void setLocation(String key, String location) {
        locations.addProperty(key, location);
    }

    static String style(String key, String optionId) {
        return styles.get(key) instanceof JsonObject style ? text(style.get(optionId)) : null;
    }

    static void setStyle(String key, String optionId, String value) {
        if (!(styles.get(key) instanceof JsonObject)) styles.add(key, new JsonObject());
        styles.getAsJsonObject(key).addProperty(optionId, value);
    }

    static void clearStyle(String key, String optionId) {
        if (styles.get(key) instanceof JsonObject style) style.remove(optionId);
    }

    /** Back to the default place and style. */
    static void reset(String key) {
        locations.remove(key);
        styles.remove(key);
    }

    static Snapshot snapshot() {
        return new Snapshot(locations.deepCopy(), styles.deepCopy());
    }

    static void restore(Snapshot snapshot) {
        locations = snapshot.locations.deepCopy();
        styles = snapshot.styles.deepCopy();
    }

    private static String text(JsonElement element) {
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }
}
