package cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost;

import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Counts down the 3 s until the repeated-cast surcharge resets, as a bar and/or text (see {@link SpellCostModel}). */
public class SpellTimerHud {
    public static final HudElement HUD = new HudElement("spellTimerHud", "Spell cost reset timer", "spellTimerHud",
            SpellCostHud::placementBelow, 1F, 0x00000000, SpellTimerHud::sample,
            HudOption.toggle("onlyActive", "Only while counting down", false, "Hidden until you cast a spell."),
            HudOption.plainPart("bar", "Bar", "Runs out over 3 seconds. When it's empty, repeated casts stop costing extra."),
            HudOption.slider("barWidth", "Bar width", 182, 20, 400, 2),
            HudOption.slider("barHeight", "Bar height", 3, 1, 16, 1),
            HudOption.transparentColor("barColor", "Bar, no surcharge yet", 0xFFCCCCCC),
            HudOption.transparentColor("surcharged", "Bar, with surcharge", 0xFFFFAA00),
            HudOption.transparentColor("empty", "Bar, empty part", 0x50FFFFFF),
            HudOption.part("spell", "Spell", false, 0xFFFFFF, "The spell you cast last."),
            HudOption.part("count", "Repeated casts", 0xFFFFFF, "How many times in a row you've cast it."),
            HudOption.part("seconds", "Seconds left", false, 0xFFFFFF, "Until the surcharge resets."));

    static void render(GuiGraphicsExtractor g, String streakSpell, int streakLength, long msUntilReset) {
        if (msUntilReset <= 0 && HUD.on("onlyActive")) return;
        box(streakSpell, streakLength, msUntilReset).draw(g);
    }

    private static HudBox sample() {
        return box("Meteor", 3, SpellCostModel.RESET_MS - System.currentTimeMillis() % SpellCostModel.RESET_MS);
    }

    private static HudBox box(String streakSpell, int streakLength, long msUntilReset) {
        Font font = Minecraft.getInstance().font;
        boolean bar = HUD.on("bar");
        boolean hasText = HUD.on("spell") || HUD.on("count") || HUD.on("seconds");
        int barHeight = bar ? (int) HUD.number("barHeight") : 0;
        // Small under the bar; when there's only text it's normal size.
        float textScale = bar ? 0.75F : 1F;
        Component text = text(streakSpell, streakLength, msUntilReset);
        int textWidth = (int) Math.ceil(font.width(text) * textScale);
        int width = bar ? Math.max((int) HUD.number("barWidth"), textWidth) : textWidth;
        // Room for the text is kept when there is none right now, so nothing jumps around.
        int height = barHeight + (!hasText ? 0 : bar ? 7 : 8);
        return new HudBox(HUD, width, height, (g, align) -> {
            int background = HUD.color("background");
            if (width > 0 && height > 0 && background >>> 24 != 0) g.fill(-2, -2, width + 2, height + 2, background);
            if (bar) {
                int barWidth = (int) HUD.number("barWidth"), barX = align.offset(barWidth, width);
                int filled = Math.round(barWidth * msUntilReset / (float) SpellCostModel.RESET_MS);
                g.fill(barX, 0, barX + barWidth, barHeight, HUD.color("empty"));
                if (filled > 0) g.fill(barX, 0, barX + filled, barHeight, HUD.color(streakLength > 1 ? "surcharged" : "barColor"));
            }
            g.pose().pushMatrix();
            g.pose().translate((width - textWidth) / 2F, bar ? barHeight + 1 : 0);
            g.pose().scale(textScale, textScale);
            g.text(font, text, 0, 0, 0xFFFFFFFF, HUD.on("shadow"));
            g.pose().popMatrix();
        }, (regions, align) -> {
            int barWidth = (int) HUD.number("barWidth");
            if (bar) regions.add(new HudBox.Region("bar", align.offset(barWidth, width), 0, barWidth, barHeight));
            HudBox.addText(regions, text, (width - textWidth) / 2F, bar ? barHeight + 1 : 0, textScale);
        });
    }

    /** E.g. "Meteor ×3 1.8s", with only the parts that are turned on. */
    private static Component text(String streakSpell, int streakLength, long msUntilReset) {
        MutableComponent text = Component.empty();
        if (msUntilReset <= 0) return text;
        for (Component part : List.of(
                HUD.part("spell", streakSpell == null ? "" : streakSpell),
                HUD.part("count", streakLength > 1 ? "×" + streakLength : ""),
                HUD.part("seconds", String.format(Locale.ROOT, "%.1fs", msUntilReset / 1000F)))) {
            if (part.getString().isEmpty()) continue;
            if (!text.getSiblings().isEmpty()) text.append(" ");
            text.append(part);
        }
        return text;
    }
}
