package cf.avicia.avomod2.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Reads Wynncraft's dialogue box, which is sent as an action-bar (overlay) message several times a second.
 * <p>
 * Every part of the box has its own font (decoded from real captures, December 2026):
 * <pre>
 *   .../dialogue/text/wynncraft/body_N     the dialogue text, one font per line
 *   .../dialogue/text/wynncraft/choice_N   option N (N = row from the top, 0-3); light_purple = required option
 *   .../dialogue/text/control              key hints: " to continue", " to confirm", " to choose option"
 *   .../dialogue/style/reserved/choice     one marker glyph per option row
 * </pre>
 * Marker glyphs: row i unselected is U+E0X0, selected is U+E0Y0 followed by U+E0X1, with X = 4 - i.
 * So the selected row is the one whose marker ends in 1, and its index is 4 minus the glyph's middle digit.
 */
public final class WynnDialogue {
    private static final String DIALOGUE_FONT_PREFIX = "minecraft:hud/dialogue/";
    private static final Pattern CHOICE_FONT = Pattern.compile("^minecraft:hud/dialogue/text/wynncraft/choice_(\\d)$");
    private static final String BODY_FONT_PREFIX = "minecraft:hud/dialogue/text/wynncraft/body_";
    private static final String CONTROL_FONT = "minecraft:hud/dialogue/text/control";
    private static final String MARKER_FONT = "minecraft:hud/dialogue/style/reserved/choice";
    private static final TextColor REQUIRED_COLOR = TextColor.fromLegacyFormat(ChatFormatting.LIGHT_PURPLE);

    public record Option(int index, String text, boolean required) {}

    /**
     * @param body          readable dialogue text so far (it types itself out over several updates)
     * @param options       options by row, top first; empty when the page has none (or they haven't appeared yet)
     * @param selectedIndex highlighted row, or -1 if unknown
     */
    public record Dialogue(String body, List<Option> options, int selectedIndex,
                           boolean canContinue, boolean canConfirm, boolean canChooseOption) {
        public boolean hasOptions() {
            return !options.isEmpty();
        }

        public Optional<Option> requiredOption() {
            return options.stream().filter(Option::required).findFirst();
        }

        public Optional<Option> selectedOption() {
            return options.stream().filter(o -> o.index == selectedIndex).findFirst();
        }

        /** Identifies the page's option set; changes when a new page with different options appears. */
        public String optionsSignature() {
            return options.toString();
        }
    }

    private WynnDialogue() {}

    /** Parses an action-bar message; returns empty if it doesn't contain a dialogue box. */
    public static Optional<Dialogue> parse(Component overlay) {
        if (overlay == null) return Optional.empty();
        StringBuilder body = new StringBuilder();
        StringBuilder controls = new StringBuilder();
        TreeMap<Integer, StringBuilder> optionText = new TreeMap<>();
        TreeMap<Integer, Boolean> optionRequired = new TreeMap<>();
        int[] selected = {-1};
        boolean[] isDialogue = {false};

        overlay.visitUnbounded((style, string) -> {
            String font = fontId(style);
            if (font == null || !font.startsWith(DIALOGUE_FONT_PREFIX)) return Optional.empty();
            isDialogue[0] = true;
            if (font.startsWith(BODY_FONT_PREFIX)) {
                body.append(string);
            } else if (font.equals(CONTROL_FONT)) {
                controls.append(string);
            } else if (font.equals(MARKER_FONT)) {
                for (int i = 0; i < string.length(); i++) {
                    char c = string.charAt(i);
                    if (c >= 0xE000 && c <= 0xE0FF && (c & 0xF) == 1) {
                        selected[0] = 4 - ((c >> 4) & 0xF);
                    }
                }
            } else {
                Matcher m = CHOICE_FONT.matcher(font);
                if (m.matches()) {
                    int index = Integer.parseInt(m.group(1));
                    optionText.computeIfAbsent(index, k -> new StringBuilder()).append(string);
                    if (REQUIRED_COLOR.equals(style.getColor()) && !readable(string).isEmpty()) {
                        optionRequired.put(index, true);
                    }
                }
            }
            return Optional.empty();
        }, Style.EMPTY);

        if (!isDialogue[0]) return Optional.empty();

        List<Option> options = new ArrayList<>();
        optionText.forEach((index, sb) -> {
            String text = readable(sb.toString());
            if (!text.isEmpty()) options.add(new Option(index, text, optionRequired.getOrDefault(index, false)));
        });
        String controlText = controls.toString();
        return Optional.of(new Dialogue(
                readable(body.toString()),
                options,
                options.isEmpty() ? -1 : selected[0],
                controlText.contains(" to continue"),
                controlText.contains(" to confirm"),
                controlText.contains(" to choose option")));
    }

    private static String readable(String s) {
        return Utils.removePrivateUseChars(Utils.getUnformattedString(s));
    }

    private static String fontId(Style style) {
        return style.getFont() instanceof FontDescription.Resource font ? font.id().toString() : null;
    }
}
