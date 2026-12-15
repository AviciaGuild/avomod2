package cf.avicia.avomod2.inventoryoverlay.util;

import cf.avicia.avomod2.utils.Utils;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Search conditions on item stats, e.g. {@code walk speed>80%}, {@code walk speed=max}, {@code raw health regen=-588}.
 * <ul>
 *   <li>A number with {@code %} compares how good the roll is (0-100%); {@code =max}/{@code =min} too.</li>
 *   <li>A number without {@code %} compares the stat's displayed value.</li>
 *   <li>{@code raw <stat>} / {@code <stat> raw} only looks at the stat's raw line, {@code %<stat>} / {@code <stat>%} only at its percent
 *       line (some stats, like Health Regen, have both); a plain name looks at either.</li>
 * </ul>
 * Roll quality comes from Wynncraft's own roll meter, not the item API: next to each rolled stat the tooltip draws a
 * meter in the font {@code minecraft:tooltip/identification/meter}, whose coloured fill glyph is one of 36 levels
 * (U+E000 = 0 ... U+E023 = 35; a dark gray glyph of the same font is the empty background). Level 35 is a perfect
 * roll. The levels are not evenly spaced: see {@link #LEVEL_PERCENT}.
 */
public final class RollSearch {
    private static final String METER_FONT = "minecraft:tooltip/identification/meter";
    private static final int MAX_LEVEL = 35;
    /**
     * Roll percentage (as Wynntils shows it) for each meter level, measured on 229 rolled stats of several items
     * (December 2026): the middle of the range seen for each level. Levels are about 3% wide, and the top levels
     * are squeezed into the last few percent (32 = ~97.8%, 34 = ~98.7%, 35 = 100%). Levels 0 and 33 were not seen and
     * are estimated. A level can't tell rolls apart more precisely than about +/-1.5%.
     */
    static final double[] LEVEL_PERCENT = {
            2.0, 5.5, 10.0, 12.5, 14.2, 17.0, 20.8, 23.6, 26.6, 29.4,
            32.2, 35.5, 37.9, 41.5, 44.5, 46.3, 48.0, 52.2, 56.2, 59.4,
            62.5, 65.4, 68.4, 71.5, 74.6, 77.7, 81.0, 82.9, 86.4, 89.4,
            92.4, 95.5, 97.8, 97.9, 98.7, 100.0};
    /** "=X%" accepts a level whose estimated percentage is within this distance of X. */
    private static final double EQUALS_TOLERANCE = 1.5;
    private static final TextColor BACKGROUND = TextColor.fromLegacyFormat(ChatFormatting.DARK_GRAY);
    private static final Pattern CONDITION = Pattern.compile("^\\s*(.+?)\\s*(>=|<=|>|<|=)\\s*(?:(-?\\d+)\\s*(%)?|(max|min))\\s*$");
    private static final Pattern NAME = Pattern.compile("[a-z][a-z .'-]*");
    private static final Pattern STAT_LINE = Pattern.compile("^\\s*([A-Za-z][A-Za-z .'-]*?)\\s*([+-]\\d+)(%?)");

    /** Which of a stat's lines a condition looks at. */
    public enum LineKind { ANY, RAW, PERCENT }

    /**
     * @param stat     lower-case stat name, e.g. "walk speed"
     * @param operator one of > >= < <= =
     * @param number   roll percentage (0-100) if {@code roll}, otherwise the stat value
     * @param roll     true: compare roll quality; false: compare the displayed value
     */
    public record Condition(String stat, LineKind kind, String operator, int number, boolean roll) {
        boolean acceptsLevel(int level) {
            if (operator.equals("=")) {
                if (number == 100) return level == MAX_LEVEL;
                if (number == 0) return level == 0;
                return Math.abs(LEVEL_PERCENT[level] - number) <= EQUALS_TOLERANCE;
            }
            return compare(LEVEL_PERCENT[level]);
        }

        boolean acceptsValue(int value) {
            return operator.equals("=") ? value == number : compare(value);
        }

        private boolean compare(double actual) {
            return switch (operator) {
                case ">" -> actual > number;
                case ">=" -> actual >= number;
                case "<" -> actual < number;
                default -> actual <= number;
            };
        }
    }

    private RollSearch() {}

    /** Parses one search term such as "walk speed>80%", "raw health regen=-588", "%health regen=max". */
    public static Optional<Condition> parse(String term) {
        Matcher m = CONDITION.matcher(term.toLowerCase(Locale.ROOT));
        if (!m.matches()) return Optional.empty();

        String name = m.group(1).trim();
        LineKind kind = LineKind.ANY;
        if (name.startsWith("raw ")) {
            kind = LineKind.RAW;
            name = name.substring(4).trim();
        } else if (name.endsWith(" raw")) {
            kind = LineKind.RAW;
            name = name.substring(0, name.length() - 4).trim();
        } else if (name.startsWith("%")) {
            kind = LineKind.PERCENT;
            name = name.substring(1).trim();
        } else if (name.endsWith("%")) {
            kind = LineKind.PERCENT;
            name = name.substring(0, name.length() - 1).trim();
        }
        if (!NAME.matcher(name).matches()) return Optional.empty();

        if (m.group(5) != null) {
            return Optional.of(new Condition(name, kind, "=", m.group(5).equals("max") ? 100 : 0, true));
        }
        int number = Integer.parseInt(m.group(3));
        boolean roll = m.group(4) != null;
        if (roll && (number < 0 || number > 100)) return Optional.empty();
        return Optional.of(new Condition(name, kind, m.group(2), number, roll));
    }

    /** True if some matching stat line satisfies the condition. */
    public static boolean matches(List<Component> tooltip, Condition condition) {
        for (Component line : tooltip) {
            Optional<StatLine> stat = statLine(line);
            if (stat.isEmpty() || !stat.get().name().equalsIgnoreCase(condition.stat())) continue;
            if (condition.kind() == LineKind.RAW && stat.get().percent()) continue;
            if (condition.kind() == LineKind.PERCENT && !stat.get().percent()) continue;
            if (condition.roll()) {
                OptionalInt level = meterLevel(line);
                if (level.isPresent() && condition.acceptsLevel(level.getAsInt())) return true;
            } else if (condition.acceptsValue(stat.get().value())) {
                return true;
            }
        }
        return false;
    }

    /** A tooltip line like "Walk Speed +234%": name, value and whether the value is a percentage. */
    record StatLine(String name, int value, boolean percent) {}

    /** Parses a stat line, ignoring Wynncraft's glyphs and spacing. */
    static Optional<StatLine> statLine(Component line) {
        String plain = Utils.removePrivateUseChars(Utils.getUnformattedString(line.getString()));
        Matcher m = STAT_LINE.matcher(plain);
        if (!m.find()) return Optional.empty();
        return Optional.of(new StatLine(m.group(1).trim(), Integer.parseInt(m.group(2)), !m.group(3).isEmpty()));
    }

    static Optional<String> statName(Component line) {
        return statLine(line).map(StatLine::name);
    }

    /** The coloured fill level (0-35) of the line's roll meter; empty for stats without a roll (e.g. fixed ones). */
    static OptionalInt meterLevel(Component line) {
        int[] level = {-1};
        line.visitUnbounded((style, string) -> {
            if (isMeterFont(style) && !BACKGROUND.equals(style.getColor())) {
                for (int i = 0; i < string.length(); i++) {
                    char c = string.charAt(i);
                    if (c >= 0xE000 && c <= 0xE000 + MAX_LEVEL) level[0] = c - 0xE000;
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return level[0] < 0 ? OptionalInt.empty() : OptionalInt.of(level[0]);
    }

    private static boolean isMeterFont(Style style) {
        return style.getFont() instanceof FontDescription.Resource font && font.id().toString().equals(METER_FONT);
    }
}
