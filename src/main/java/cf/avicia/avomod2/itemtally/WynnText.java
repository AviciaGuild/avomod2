package cf.avicia.avomod2.itemtally;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads Wynncraft item text in its saved form (text components as JSON). */
final class WynnText {
    static final String UNIDENTIFIED = "Unidentified ";
    private static final List<String> RARITIES = List.of("Mythic", "Fabled", "Legendary", "Rare", "Unique", "Set", "Common", "Normal");
    private static final List<String> ARMOUR = List.of("Helmet", "Chestplate", "Leggings", "Boots");
    private static final Pattern VARIANT = Pattern.compile(" (?:★{1,3}|\\((?:Shiny|Lv\\. \\d+|20\\d\\d|" + String.join("|", RARITIES) + "|" + String.join("|", ARMOUR) + ")\\))$");
    private static final Pattern POTION_LEVEL = Pattern.compile("Combat Lv\\. Min: (\\d+)");
    private static final Pattern FESTIVAL_YEAR = Pattern.compile("\\b(20\\d\\d) Festival\\b|\\bFestival of the \\w+ (20\\d\\d)\\b");
    /** Items that are called this, as opposed to the shiny version of another item. */
    private static final Set<String> NAMED_SHINY = Set.of("Shiny Gravel", "Shiny Mineral Deposit", "Shiny Coin", "Shiny Pebble", "Shiny Mask");
    private static final Pattern CHARGES = Pattern.compile("\\s*\\[\\d+/\\d+]$");

    private WynnText() {}

    /** All text of a component, glyphs and § codes included. */
    static String raw(JsonElement component) {
        StringBuilder sb = new StringBuilder();
        append(component, sb);
        return sb.toString();
    }

    private static void append(JsonElement e, StringBuilder sb) {
        if (e == null || e.isJsonNull()) return;
        if (e.isJsonPrimitive()) {
            sb.append(e.getAsString());
        } else if (e instanceof JsonArray array) {
            array.forEach(x -> append(x, sb));
        } else if (e instanceof JsonObject o) {
            append(o.get("text"), sb);
            append(o.get("extra"), sb);
        }
    }

    /** What a player reads: no § codes, glyphs or custom spacing. */
    static String plain(String text) {
        StringBuilder sb = new StringBuilder();
        String s = text.replaceAll("§.", "");
        s.codePoints().forEach(c -> {
            if (c >= 0xE000 && c <= 0xF8FF || c >= 0xC0000) return; // glyphs; Wynncraft's spacing is above U+C0000
            sb.appendCodePoint(c == 'À' || c == '\n' ? ' ' : c); // À is drawn as a space
        });
        return sb.toString().replaceAll(" {2,}", " ").trim();
    }

    static String plain(JsonElement component) {
        return plain(raw(component));
    }

    /**
     * What to add to the name of an item that shares it with different items: " ★★" for a tier 2 material, " (Mythic)" for
     * an unidentified box, " (Lv. 80)" for a potion, " (2023)" for a festival's emblem, " (Helmet)" for crafted armour,
     * which players name themselves. Not for copies of one item that only differ in rolls and the like.
     *
     * @param id    the vanilla item, "minecraft:leather_helmet"
     * @param model the strings of the custom model data
     * @param lore  the plain tooltip lines
     */
    static String variant(String name, String id, List<String> model, List<String> lore) {
        if (model.contains("profession_material")) {
            for (int tier = 1; tier <= 3; tier++) if (model.contains("profession_tier_" + tier)) return " " + "★".repeat(tier);
        } else if (name.startsWith(UNIDENTIFIED)) {
            for (String rarity : RARITIES) if (model.contains("item_tier_" + rarity.toLowerCase(Locale.ROOT))) return " (" + rarity + ")";
        } else if (model.contains("item_tier_crafted")) {
            for (String piece : ARMOUR) if (id.endsWith("_" + piece.toLowerCase(Locale.ROOT))) return " (" + piece + ")";
        } else if (model.stream().noneMatch(s -> s.startsWith("item_tier_") || s.startsWith("profession_"))) {
            boolean potion = name.startsWith("Potion of ");
            for (String line : lore) {
                Matcher m = (potion ? POTION_LEVEL : FESTIVAL_YEAR).matcher(line);
                if (!m.find()) continue;
                if (potion) return " (Lv. " + m.group(1) + ")";
                String year = m.group(1) != null ? m.group(1) : m.group(2);
                return name.contains(year) ? "" : " (" + year + ")";
            }
        }
        return "";
    }

    /** The name without the {@link #variant} or "(Shiny)". */
    static String withoutVariant(String name) {
        return VARIANT.matcher(name).replaceAll("");
    }

    /** The {@link #variant} or " (Shiny)" of a name, "" if it has none. */
    static String variantOf(String name) {
        return name.substring(withoutVariant(name).length());
    }

    /** Orders the variants of an item: tiers and levels upwards, the best rarity first. */
    static int compareVariants(String a, String b) {
        String x = variantOf(a), y = variantOf(b);
        return Comparator.comparingInt((String v) -> RARITIES.indexOf(v.replaceAll("[ ()]", ""))).thenComparingInt(String::length)
                .thenComparing(Comparator.naturalOrder()).compare(x, y);
    }

    /**
     * The name items are counted under, before {@link #variant}: without charges ("[3/3]"), and "Warp (Shiny)" for a
     * shiny one. The ֎ of a tome stay, "Tome of Combat Mastery I" and "I֎" are different items.
     */
    static String itemName(String displayName) {
        String name = CHARGES.matcher(plain(displayName)).replaceAll("").trim();
        return name.startsWith("Shiny ") && !NAMED_SHINY.contains(name) ? name.substring(6) + " (Shiny)" : name;
    }
}
