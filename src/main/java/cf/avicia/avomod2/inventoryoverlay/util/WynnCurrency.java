package cf.avicia.avomod2.inventoryoverlay.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wynncraft currency units for the search bar calculator: 1 eb = 64 emeralds, 1 le = 64 eb = 4096,
 * 1 stx (stack, stacks) = 64 le = 262144.
 */
public final class WynnCurrency {
    public static final long EB = 64, LE = 64 * EB, STX = 64 * LE;

    private static final String UNIT = "(?:stx|stacks|stack|le|eb)";
    // Optional amount, then a unit that is a whole word (so "leather" or "able" don't match).
    private static final Pattern AMOUNT_UNIT = Pattern.compile("(\\d+(?:\\.\\d+)?)?\\s*(?<![a-z])(" + UNIT + ")(?![a-z])", Pattern.CASE_INSENSITIVE);
    // "1stx 2le": a space between a unit and the next amount means "plus".
    private static final Pattern IMPLICIT_PLUS = Pattern.compile("(?<=" + UNIT + ")\\s+(?=[\\d.])", Pattern.CASE_INSENSITIVE);

    private WynnCurrency() {
    }

    /** True if the text uses any currency unit. */
    public static boolean usesUnits(String text) {
        return AMOUNT_UNIT.matcher(text).find();
    }

    /** Replaces currency units with plain numbers, e.g. "2le 32eb" becomes "(2*4096)+(32*64)". */
    public static String expand(String text) {
        String withPlus = IMPLICIT_PLUS.matcher(text).replaceAll("+");
        Matcher m = AMOUNT_UNIT.matcher(withPlus);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            long value = valueOf(m.group(2));
            String replacement = m.group(1) != null ? "(" + m.group(1) + "*" + value + ")" : String.valueOf(value);
            m.appendReplacement(sb, replacement);
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static long valueOf(String unit) {
        return switch (unit.toLowerCase()) {
            case "eb" -> EB;
            case "le" -> LE;
            default -> STX;
        };
    }

    /** Formats emeralds like Wynncraft, e.g. 270400 becomes "1stx 2le 1eb", 0 becomes "0e". */
    public static String format(long emeralds) {
        if (emeralds <= 0) return "0e";
        List<String> parts = new ArrayList<>();
        long rest = emeralds;
        if (rest >= STX) parts.add(rest / STX + "stx");
        rest %= STX;
        if (rest >= LE) parts.add(rest / LE + "le");
        rest %= LE;
        if (rest >= EB) parts.add(rest / EB + "eb");
        rest %= EB;
        if (rest > 0) parts.add(rest + "e");
        return String.join(" ", parts);
    }
}
