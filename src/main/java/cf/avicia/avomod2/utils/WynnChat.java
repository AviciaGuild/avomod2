package cf.avicia.avomod2.utils;

import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;

import java.util.Optional;

/**
 * Reads Wynncraft chat messages by their structure instead of by stripping characters.
 * <p>
 * Wynncraft draws its decorations (channel badges, rank pills, line-continuation markers, spacing) with
 * private-use glyphs in custom fonts such as {@code minecraft:chat/prefix} and {@code minecraft:banner/pill}.
 * Everything a player actually wrote is in the default font. So the readable message is simply the text of all
 * default-font parts, and the channel is the badge glyph in the {@code chat/prefix} part.
 * <p>
 * Badges seen in real traffic (December 2026):
 * <pre>
 *     continuation: a follow-up message in the same channel as the previous badged message
 *     party        guild        private message     info / system notice
 *     NPC          shout        bomb bell
 * </pre>
 * A run of messages in one channel gets the full badge on the first message and the continuation badge on the
 * rest, so identical messages can arrive with different prefixes. Compare {@link #clean(Text)} results, never raw
 * strings.
 */
public final class WynnChat {
    public static final String PREFIX_FONT = "minecraft:chat/prefix";
    public static final char CONTINUATION = '';

    /** Channel of the last message that had a real (non-continuation) badge; continuations inherit it. */
    private static MessageType lastBadgeChannel = null;

    private WynnChat() {}

    /** Call once per incoming chat message, before features read {@link Utils#getMessageType}. */
    public static void onNewMessage(Text message) {
        char badge = badgeGlyph(message);
        if (badge != 0 && badge != CONTINUATION) {
            lastBadgeChannel = channelForBadge(badge);
        }
    }

    /** For tests and reconnects. */
    public static void resetChannelTracking() {
        lastBadgeChannel = null;
    }

    public static MessageType lastBadgeChannel() {
        return lastBadgeChannel;
    }

    /**
     * The channel this message belongs to according to its badge, or null if it has no badge.
     * Continuations resolve to the channel of the previous badged message, or AMBIGUOUS if that is unknown.
     */
    public static MessageType channelOf(Text message) {
        char badge = badgeGlyph(message);
        if (badge == 0) return null;
        if (badge == CONTINUATION) return lastBadgeChannel != null ? lastBadgeChannel : MessageType.AMBIGUOUS;
        return channelForBadge(badge);
    }

    static MessageType channelForBadge(char badge) {
        return switch (badge) {
            case '' -> MessageType.PARTY;
            case '' -> MessageType.GUILD;
            case '' -> MessageType.PRIVATE;
            case '' -> MessageType.NPC;
            case '' -> MessageType.SHOUT;
            case '' -> MessageType.BOMB_BELL;
            case '' -> MessageType.GAME_MESSAGE;
            default -> MessageType.OTHER;
        };
    }

    /** The first BMP private-use glyph in the message's chat/prefix part, or 0 if there is none. */
    public static char badgeGlyph(Text message) {
        if (message == null) return 0;
        Optional<Character> found = message.visit((style, string) -> {
            if (!isFont(style, PREFIX_FONT)) return Optional.empty();
            for (int i = 0; i < string.length(); i++) {
                char c = string.charAt(i);
                if (c >= 0xE000 && c <= 0xF8FF) return Optional.of(c);
            }
            return Optional.empty();
        }, Style.EMPTY);
        return found.orElse((char) 0);
    }

    /** Text of all default-font parts, unchanged (legacy § codes and line breaks kept). */
    public static String defaultFontText(Text message) {
        if (message == null) return "";
        StringBuilder sb = new StringBuilder();
        message.visit((style, string) -> {
            if (isDefaultFont(style)) sb.append(string);
            return Optional.empty();
        }, Style.EMPTY);
        return sb.toString();
    }

    /**
     * What a player reads, as plain text: custom-font decorations removed, Wynntils timestamp and avomod's own
     * "(n)" duplicate counter removed, § codes removed, leftover private-use glyphs removed, wrapped lines joined.
     */
    public static String clean(Text message) {
        String s = defaultFontText(message);
        s = Utils.removeTimeStamp(s);
        s = Utils.removeDuplicateCounter(s);
        s = Utils.getUnformattedString(s);
        return Utils.removePrivateUseChars(s.replace('\n', ' '));
    }

    private static boolean isDefaultFont(Style style) {
        StyleSpriteSource font = style.getFont();
        return font == null || font.equals(StyleSpriteSource.DEFAULT);
    }

    private static boolean isFont(Style style, String id) {
        return style.getFont() instanceof StyleSpriteSource.Font font && font.id().toString().equals(id);
    }
}
