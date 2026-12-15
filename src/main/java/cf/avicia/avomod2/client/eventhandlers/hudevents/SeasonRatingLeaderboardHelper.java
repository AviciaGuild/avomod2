package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.utils.Utils;
import java.util.HashMap;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;

public class SeasonRatingLeaderboardHelper {
    private static final HashMap<Integer, Integer> leaderboard = new HashMap<>();

    public static Component onRenderEntityLabel(Component label) {
        String unformattedLabel = Utils.getUnformattedString(label.getString());
        Pattern leaderboardPattern = Pattern.compile("\\d+ - .+ \\(.+ SR\\)");
        if (leaderboardPattern.matcher(unformattedLabel).find()) {
            try {
                int leaderboardPosition = Integer.parseInt(unformattedLabel.substring(0, unformattedLabel.indexOf(' ')));
                String guildName = unformattedLabel.substring(unformattedLabel.indexOf(' ') + 2, unformattedLabel.indexOf('(') - 1);
                int seasonRating = Integer.parseInt(unformattedLabel.substring(unformattedLabel.indexOf('(') + 1, unformattedLabel.indexOf(" SR)")).replaceAll("[^0-9]", ""));
                leaderboard.put(leaderboardPosition, seasonRating);
                String positionColorCodes = label.getString().substring(0, label.getString().indexOf(String.valueOf(leaderboardPosition)));
                Component res = Component.nullToEmpty("%s%s §7- §b%s §d(%,.0f SR)".formatted(positionColorCodes, leaderboardPosition, guildName, (double) seasonRating).replace(" ", ","));
                if (leaderboard.containsKey(leaderboardPosition + 1)) {
                    int seasonRatingDifference = seasonRating - leaderboard.get(leaderboardPosition + 1);
                    if (seasonRatingDifference >= 0) {
                        res.getSiblings().add(Component.nullToEmpty(" §a(+%,.0f)".formatted((double) seasonRatingDifference).replace(" ", ",")));
                    }
                }
                return res;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return label;
    }
}
