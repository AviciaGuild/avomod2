package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds the gap to the next guild ("(+123,456)") to each line of the season rating leaderboard in the guild hall.
 * The board is one text display entity whose text holds every line, formatted with legacy § codes:
 * "§6§l1§r§7 - §bEden§d (16,540,162 SR)\n§62§r§7 - §bSequoia§d (12,726,866 SR)\n..."
 */
public class SeasonRatingLeaderboardHelper {
    private static final Pattern LINE = Pattern.compile("^(\\d+) - .+ \\(([\\d,]+) SR\\)$");

    /** Returns the text with gaps added, or the same text if it is not the leaderboard or the feature is off. */
    public static Component onTextDisplay(Component text) {
        try {
            if (ConfigsHandler.getConfigBoolean("disableAll") || !ConfigsHandler.getConfigBoolean("seasonRatingLeaderboard")) {
                return text;
            }
            String raw = text.getString();
            // Only plain legacy-formatted text: rebuilding a styled component from its string would lose the styles.
            if (!raw.contains(" SR)") || !raw.contains("§")) return text;
            String withGaps = addGaps(raw);
            return withGaps.equals(raw) ? text : Component.literal(withGaps);
        } catch (Exception e) {
            e.printStackTrace();
            return text;
        }
    }

    static String addGaps(String raw) {
        String[] lines = raw.split("\n", -1);
        Map<Integer, Long> ratingByPosition = new HashMap<>();
        List<Integer> positions = new ArrayList<>();
        for (String line : lines) {
            Matcher m = LINE.matcher(Utils.getUnformattedString(line).trim());
            if (m.find()) {
                int position = Integer.parseInt(m.group(1));
                ratingByPosition.put(position, Long.parseLong(m.group(2).replace(",", "")));
                positions.add(position);
            } else {
                positions.add(null);
            }
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) out.append('\n');
            out.append(lines[i]);
            Integer position = positions.get(i);
            if (position == null || !ratingByPosition.containsKey(position + 1)) continue;
            long gap = ratingByPosition.get(position) - ratingByPosition.get(position + 1);
            if (gap >= 0) out.append(String.format(Locale.ROOT, " §a(+%,d)", gap));
        }
        return out.toString();
    }
}
