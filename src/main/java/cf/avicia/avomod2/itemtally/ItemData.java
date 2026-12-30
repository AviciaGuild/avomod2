package cf.avicia.avomod2.itemtally;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * One item as it was seen: the item stack (count left out) and the tooltip pages seen so far. The server only sends the
 * page the player has turned to (0 = stats, 1 = powders, 2 = lore), so pages are collected over time.
 * Kept compressed: a gear item is about 10 KB per page as text, and an account can have thousands.
 */
final class ItemData {
    static final int PAGES = 3;
    private static final String PAGE_FONT = "minecraft:tooltip/page";
    private static final String ACTIVE_PAGE_COLOR = "#FFEA80";

    private static final Pattern LEVEL_RANGE = Pattern.compile("(\\d+-\\d+) level range");

    final String name;
    /** Per page a hash of its text, 0 for a page not seen yet. */
    final long[] hashes;
    /** False for items with a single tooltip (ingredients, keys, scrolls). */
    final boolean paged;
    /** Lowercase tooltip text for searching. */
    final String text;
    private final byte[] packed;

    private ItemData(String name, long[] hashes, boolean paged, String text, byte[] packed) {
        this.name = name;
        this.hashes = hashes;
        this.paged = paged;
        this.text = text;
        this.packed = packed;
    }

    /** From an encoded item stack, as the server sent it. */
    static ItemData fromStack(JsonObject stack) {
        JsonObject copy = stack.deepCopy();
        copy.addProperty("count", 1);
        JsonArray lore = null;
        if (copy.get("components") instanceof JsonObject components && components.remove("minecraft:lore") instanceof JsonArray l) lore = l;
        int page = lore == null ? -1 : activePage(lore);
        JsonElement[] pages = new JsonElement[PAGES];
        pages[Math.max(page, 0)] = lore == null ? new JsonArray() : lore;
        return create(copy, pages, page >= 0);
    }

    /** Only how the item looks, without a tooltip (the trade list shows the order in place of the item's stats). */
    static ItemData iconOnly(JsonObject stack) {
        JsonObject copy = stack.deepCopy();
        copy.addProperty("count", 1);
        if (copy.get("components") instanceof JsonObject components) components.remove("minecraft:lore");
        return create(copy, new JsonElement[PAGES], false);
    }

    /** From {@link #toJson()}. */
    static ItemData fromJson(JsonObject json) {
        JsonElement[] pages = new JsonElement[PAGES];
        JsonArray saved = json.getAsJsonArray("pages");
        for (int i = 0; i < PAGES && i < saved.size(); i++) if (saved.get(i).isJsonArray()) pages[i] = saved.get(i);
        return create(json.getAsJsonObject("stack"), pages, json.get("paged").getAsBoolean());
    }

    private static ItemData create(JsonObject stack, JsonElement[] pages, boolean paged) {
        String display = stack.get("components") instanceof JsonObject c ? WynnText.raw(c.get("minecraft:custom_name")) : "";
        List<String> lines = new ArrayList<>();
        for (JsonElement page : pages) if (page != null) for (JsonElement line : page.getAsJsonArray()) lines.add(WynnText.plain(line));
        String shared = WynnText.itemName(display), name = shared + WynnText.variant(shared, stack.has("id") ? stack.get("id").getAsString() : "", modelStrings(stack), lines);
        long[] hashes = new long[PAGES];
        StringBuilder text = new StringBuilder(name);
        JsonArray pageArray = new JsonArray();
        for (int i = 0; i < PAGES; i++) {
            pageArray.add(pages[i] == null ? JsonNull.INSTANCE : pages[i]);
            if (pages[i] == null) continue;
            hashes[i] = hash(stack.get("id") + "|" + display + "|" + WynnText.raw(pages[i]));
        }
        for (String line : lines) text.append('\n').append(line);
        JsonObject json = new JsonObject();
        json.add("stack", stack);
        json.addProperty("paged", paged);
        json.add("pages", pageArray);
        return new ItemData(name, hashes, paged, text.toString().toLowerCase(Locale.ROOT), pack(json.toString()));
    }

    private static List<String> modelStrings(JsonObject stack) {
        if (!(stack.get("components") instanceof JsonObject c) || !(c.get("minecraft:custom_model_data") instanceof JsonObject model)
                || !(model.get("strings") instanceof JsonArray strings)) return List.of();
        return strings.asList().stream().map(JsonElement::getAsString).toList();
    }

    /** This item with the pages it is missing taken from {@code other}, another sighting of the same item. */
    ItemData withPagesOf(ItemData other) {
        if (!paged || other == null || !other.paged) return this;
        boolean adds = false;
        for (int i = 0; i < PAGES; i++) adds |= hashes[i] == 0 && other.hashes[i] != 0;
        if (!adds) return this;
        JsonObject mine = toJson(), theirs = other.toJson();
        JsonElement[] pages = new JsonElement[PAGES];
        for (int i = 0; i < PAGES; i++) {
            JsonElement page = (hashes[i] != 0 ? mine : theirs).getAsJsonArray("pages").get(i);
            pages[i] = page.isJsonArray() ? page : null;
        }
        return create(mine.getAsJsonObject("stack"), pages, true);
    }

    /** Whether {@code other} is the same item with at least the same pages, so that it can be used instead. */
    boolean isPartOf(ItemData other) {
        if (!hasTooltip() || paged != other.paged) return false;
        for (int i = 0; i < PAGES; i++) if (hashes[i] != 0 && hashes[i] != other.hashes[i]) return false;
        return true;
    }

    /** What sets this copy apart from others of the same item, apart from its rolls: "Lv. 96-100" of a box, "Unidentified". Or "". */
    String detail() {
        Matcher range = LEVEL_RANGE.matcher(text);
        if (range.find()) return "Lv. " + range.group(1);
        return text.contains("power has been sealed") ? "Unidentified" : "";
    }

    boolean hasPage(int page) {
        return hashes[page] != 0;
    }

    /** True if the item's own tooltip is known, not only its looks. */
    boolean hasTooltip() {
        return hashes[0] != 0 || hashes[1] != 0 || hashes[2] != 0;
    }

    JsonObject toJson() {
        try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(packed))) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The encoded item stack showing the given page. */
    JsonObject stackJson(int page) {
        JsonObject json = toJson();
        JsonObject stack = json.getAsJsonObject("stack");
        JsonElement lore = json.getAsJsonArray("pages").get(page);
        if (lore.isJsonArray() && stack.get("components") instanceof JsonObject components) components.add("minecraft:lore", lore);
        return stack;
    }

    /** The tooltip page a lore shows, or -1 for an item without pages. */
    static int activePage(JsonElement lore) {
        int[] state = {0, -1}; // dots so far, the active one
        findPage(lore, null, null, state);
        return state[0] == 0 ? -1 : Math.clamp(state[1], 0, PAGES - 1);
    }

    private static void findPage(JsonElement e, String color, String font, int[] state) {
        if (e instanceof JsonArray array) {
            for (JsonElement x : array) findPage(x, color, font, state);
        } else if (e instanceof JsonObject o) {
            if (o.has("color")) color = o.get("color").getAsString();
            if (o.has("font") && o.get("font").isJsonPrimitive()) font = o.get("font").getAsString();
            if (o.has("text")) dots(o.get("text").getAsString(), color, font, state);
            if (o.has("extra")) findPage(o.get("extra"), color, font, state);
        } else if (e != null && e.isJsonPrimitive()) {
            dots(e.getAsString(), color, font, state);
        }
    }

    private static void dots(String text, String color, String font, int[] state) {
        if (!PAGE_FONT.equals(font)) return;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != '\uE000') continue;
            if (ACTIVE_PAGE_COLOR.equalsIgnoreCase(color)) state[1] = state[0];
            state[0]++;
        }
    }

    private static long hash(String s) {
        long h = 0xcbf29ce484222325L; // FNV-1a
        for (int i = 0; i < s.length(); i++) h = (h ^ s.charAt(i)) * 0x100000001b3L;
        return h == 0 ? 1 : h;
    }

    private static byte[] pack(String s) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(out)) {
            deflater.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
