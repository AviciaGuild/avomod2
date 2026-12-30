package cf.avicia.avomod2.itemtally;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A class as listed in the class menu, the pending deletion menu or the backups. The menu doesn't show its id. */
record ClassMenuEntry(int slot, String name, String className, int level, double playtime, String icons, int contentDone, int contentTotal) {
    private static final Pattern CLASS = Pattern.compile("- Class: (.+)");
    private static final Pattern PLAYTIME = Pattern.compile("- Time Played: ([\\d.,]+) hours?");
    private static final Pattern LEVEL = Pattern.compile("- Level: (\\d+).*");
    private static final Pattern CONTENT = Pattern.compile("([\\d,]+) of ([\\d,]+)");
    /** Each class and the name it has with another look. */
    private static final List<Set<String>> SAME_CLASS = List.of(Set.of("Mage", "Dark Wizard"), Set.of("Archer", "Hunter"), Set.of("Warrior", "Knight"), Set.of("Assassin", "Ninja"), Set.of("Shaman", "Skyseer"));
    // Icons before the class name (from Wynntils' CharacterGamemode).
    static final char HARDCORE = '\uE027', CRAFTSMAN = '\uE026', HUNTED = '\uE028', IRONMAN = '\uE029', ULTIMATE_IRONMAN = '\uE083';

    /** Null if the stack isn't a class. */
    static ClassMenuEntry parse(int slot, JsonObject stack) {
        if (!(stack.get("components") instanceof JsonObject components) || !(components.get("minecraft:lore") instanceof JsonArray lore)) return null;
        String className = null, icons = "";
        int level = 0, contentDone = 0, contentTotal = 0;
        double playtime = -1;
        for (JsonElement line : lore) {
            String raw = WynnText.raw(line), plain = WynnText.plain(raw);
            Matcher m = CLASS.matcher(plain);
            if (m.matches()) {
                className = m.group(1).trim();
                icons = raw.codePoints().filter(c -> c >= 0xE000 && c <= 0xF8FF).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
            } else if ((m = PLAYTIME.matcher(plain)).matches()) {
                playtime = Double.parseDouble(m.group(1).replace(",", ""));
            } else if ((m = LEVEL.matcher(plain)).matches()) {
                level = Integer.parseInt(m.group(1));
            } else if ((m = CONTENT.matcher(plain)).matches()) {
                contentDone = Integer.parseInt(m.group(1).replace(",", ""));
                contentTotal = Integer.parseInt(m.group(2).replace(",", ""));
            }
        }
        if (className == null || playtime < 0) return null;
        return new ClassMenuEntry(slot, WynnText.plain(components.get("minecraft:custom_name")), className, level, playtime, icons, contentDone, contentTotal);
    }

    /**
     * Whether this may be a class of which only its weapon and content book were seen. The book counts the quests and
     * discoveries; the menu also counts the rest, so it can't be behind the book, or ahead by more than there is besides.
     */
    boolean couldBe(CharacterInfo c) {
        if (c.className.isEmpty() || !c.className.equals(className) && SAME_CLASS.stream().noneMatch(names -> names.contains(className) && names.contains(c.className))) return false;
        return contentTotal == 0 || c.bookTotal == 0 || contentDone >= c.bookDone && contentDone - c.bookDone <= contentTotal - c.bookTotal;
    }

    void applyTo(CharacterInfo c) {
        c.className = className;
        c.nickname = name.equals(className) ? "" : name;
        c.level = level;
        c.playtime = playtime;
        c.trackedSeconds = 0;
        c.menuSlot = slot;
        c.ironman = has(IRONMAN);
        c.ultimateIronman = has(ULTIMATE_IRONMAN);
        c.hunted = has(HUNTED);
        c.hardcore = has(HARDCORE);
        c.craftsman = has(CRAFTSMAN);
    }

    private boolean has(char icon) {
        return icons.indexOf(icon) >= 0;
    }
}
