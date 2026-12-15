package cf.avicia.avomod2.client.eventhandlers.hudevents;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.utils.Utils;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;

/**
 * Shortens mob health in boss bars, e.g. "Tenebrous Infantry - 1536❤" to "1.5K❤".
 * <p>
 * Wynncraft (December 2026) already shortens large values itself ("864k❤"), but sends 1,000-9,999 as full numbers.
 * Only a number directly followed by the heart is changed, and only inside that piece of text, so the rest of the
 * bar keeps its fonts and icons (the Dam/Def icons are glyphs in a custom font) and other bars - bomb bars with a
 * player name like "xipp2001", area banners, the level bar - are left alone.
 * <p>
 * Mob health above heads is no longer a name with a number in it (it's a glyph-drawn bar on a separate text
 * entity), so there is nothing to shorten there.
 */
public class ReadableMobHealth {
    /** 4+ digits followed by the heart, allowing § colour codes in between. */
    private static final Pattern HEALTH = Pattern.compile("(?<!\\d)(\\d{4,})(?=(?:§.)*❤)");

    public static InteractionResult onRenderBossBar(GuiGraphicsExtractor drawContext, int x, int y, BossEvent bossBar) {
        if (ConfigsHandler.getConfigBoolean("readableHealth")) {
            Component shortened = shortenHealth(bossBar.getName());
            if (shortened != bossBar.getName()) {
                bossBar.setName(shortened);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** Returns the same instance if there was nothing to shorten. */
    public static Component shortenHealth(Component text) {
        boolean[] changed = {false};
        MutableComponent result = rebuild(text, changed);
        return changed[0] ? result : text;
    }

    private static MutableComponent rebuild(Component text, boolean[] changed) {
        MutableComponent copy;
        if (text.getContents() instanceof PlainTextContents.LiteralContents(String string)) {
            String replaced = shortenNumbers(string);
            if (!replaced.equals(string)) changed[0] = true;
            copy = Component.literal(replaced);
        } else {
            copy = text.plainCopy();
        }
        copy.setStyle(text.getStyle());
        for (Component sibling : text.getSiblings()) {
            copy.append(rebuild(sibling, changed));
        }
        return copy;
    }

    private static String shortenNumbers(String s) {
        Matcher m = HEALTH.matcher(s);
        if (!m.find()) return s;
        StringBuilder sb = new StringBuilder();
        do {
            m.appendReplacement(sb, Matcher.quoteReplacement(Utils.getReadableNumber(Double.parseDouble(m.group(1)), 1)));
        } while (m.find());
        m.appendTail(sb);
        return sb.toString();
    }
}
