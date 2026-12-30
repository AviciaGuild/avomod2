package cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import cf.avicia.avomod2.core.CustomFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Shows, for the four spells of the held weapon's class, what casting each would cost right now
 * (see {@link SpellCostModel}). {@link SpellTimerHud} shows when the repeated-cast surcharge resets.
 * <p>
 * Everything comes from what Wynncraft already sends: the class from the held weapon's "Class Type" lore line (only
 * when it has the ✔, so an off-class weapon shows nothing), casts and their cost from the action bar
 * ("Meteor Cast! -16"), and current mana from the action bar's mana number. Click combos are drawn with Wynncraft's
 * own combo mouse glyphs from its resource pack font.
 */
public class SpellCostHud {
    private static final Pattern CAST = Pattern.compile("([A-Z][A-Za-z' ]*?) Cast! -(\\d+)");
    /** Lore sprite Wynncraft puts before a requirement you meet (✔); an unmet one gets U+E007 (✘). */
    private static final int REQUIREMENT_MET = 0xE006;
    /** Wynncraft's space font encodes horizontal offsets as code points around U+D0000; above it means "move right". */
    private static final int OFFSET_ZERO = 0xD0000;

    private static final FontDescription WYNN_HUD_FONT =
            new FontDescription.Resource(Identifier.withDefaultNamespace("hud/gameplay/default/bottom_middle"));
    private static final String LEFT_CLICK = "\uE103", RIGHT_CLICK = "\uE104", MANA_ORB = "\uE531";

    private static final int GAP = 2, LINE_H = 9, NAME_H = 8;

    public static final HudElement HUD = new HudElement("spellCostHud", "Spell costs", "spellCostHud", "0.5,0.74,center",
            1F, 0x90000000, () -> box(sampleTiles()),
            HudOption.choice("layout", "Layout", "Row", "Column", "Grid"),
            HudOption.plainPart("combo", "Click combo", "The left and right clicks that cast the spell."),
            HudOption.part("name", "Spell name", 0xAAAAAA, ""),
            HudOption.slider("tileWidth", "Tile width", 44, 24, 80, 1),
            HudOption.color("cost", "Cost", 0xFFFFFF, "Mana the spell costs right now. Learned as you cast: ? until you've cast it with this weapon."),
            HudOption.color("surcharged", "Cost with surcharge", 0xFFDD55, "Casting the same spell repeatedly makes every spell cost more until the timer runs out."),
            HudOption.transparentColor("outline", "Outline on last cast spell", 0xFFFFFFFF),
            HudOption.transparentColor("unaffordable", "Background, too expensive", 0xB0601010));

    private static final SpellCostModel model = new SpellCostModel();
    private static String lastCastKey = null;
    private static OptionalInt mana = OptionalInt.empty();
    /** Learned costs are saved at most this often while casting, and when leaving a world. */
    private static final long SAVE_INTERVAL_MS = 10_000;
    private static boolean loaded = false;
    private static long lastSaveMs = 0;

    record Cast(String spell, int cost) {}

    /** Every action bar packet, before Wynntils or anything else can change it. */
    public static void onActionBar(Component actionBar) {
        Optional<Cast> cast = parseCast(actionBar);
        OptionalInt parsedMana = parseMana(actionBar);
        if (parsedMana.isPresent()) mana = parsedMana;

        // Wynncraft repeats the cast text for about half a second, and the next cast's clicks replace it with the
        // combo display, so a cast is new when it differs from what the previous action bar showed.
        String key = cast.map(c -> c.spell + "|" + c.cost).orElse(null);
        if (cast.isPresent() && !key.equals(lastCastKey)) {
            model.onCast(cast.get().spell, cast.get().cost, System.currentTimeMillis());
        }
        lastCastKey = key;
    }

    static Optional<Cast> parseCast(Component actionBar) {
        Matcher m = CAST.matcher(actionBar.getString());
        if (!m.find()) return Optional.empty();
        return Optional.of(new Cast(m.group(1).trim(), Integer.parseInt(m.group(2))));
    }

    /**
     * Current mana: the "current/max" number drawn in Wynncraft's digit glyphs right of the hotbar's centre
     * (health is the one left of it).
     */
    static OptionalInt parseMana(Component actionBar) {
        for (Component part : actionBar.getSiblings()) {
            String s = part.getString();
            if (s.isEmpty() || s.codePointAt(0) <= OFFSET_ZERO) continue;
            StringBuilder digits = new StringBuilder();
            s.codePoints().forEach(cp -> {
                if (cp >= 0xE010 && cp <= 0xE019) digits.append((char) ('0' + cp - 0xE010));
                else if (cp == 0xE01F) digits.append('/');
            });
            Matcher m = Pattern.compile("^(\\d+)/\\d+$").matcher(digits);
            if (m.matches()) return OptionalInt.of(Integer.parseInt(m.group(1)));
        }
        return OptionalInt.empty();
    }

    /** The class an item is for, only if the player is that class (the requirement has the ✔). */
    static Optional<WynnClass> classOf(List<Component> lore) {
        for (Component line : lore) {
            String s = line.getString();
            int at = s.indexOf("Class Type");
            if (at < 0) continue;
            if (s.substring(0, at).indexOf(REQUIREMENT_MET) < 0) return Optional.empty();
            return WynnClass.fromClassTypeText(s.substring(at));
        }
        return Optional.empty();
    }

    /**
     * Costs depend a lot on the weapon (Warp's -251 Teleport Cost), so they are learned per weapon: its name plus its
     * spell cost rolls, so two Warps with different rolls are told apart.
     */
    static String weaponProfile(String name, List<Component> lore) {
        StringBuilder profile = new StringBuilder(name);
        for (Component line : lore) {
            String s = line.getString();
            if (s.contains(" Cost")) profile.append('|').append(s);
        }
        return profile.toString();
    }

    private static CustomFile saveFile() {
        return new CustomFile(ConfigsHandler.getConfigPath("spellcosts"));
    }

    /** Saves what was learned since the last save. */
    public static void onClientStopping() {
        if (loaded) saveIfChanged(true, System.currentTimeMillis());
    }

    private static void loadOnce() {
        if (loaded) return;
        loaded = true;
        try {
            model.loadCosts(saveFile().readJson());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void saveIfChanged(boolean force, long now) {
        if (!force && now - lastSaveMs < SAVE_INTERVAL_MS) return;
        if (!model.takeChanged()) return;
        lastSaveMs = now;
        try {
            saveFile().writeJson(model.saveCosts());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void render(GuiGraphicsExtractor drawContext) {
        Minecraft client = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (client.player == null) {
            // Changing worlds or logging out: the streak can't carry over, but the learned costs still apply.
            if (loaded) saveIfChanged(true, now);
            model.resetStreak();
            mana = OptionalInt.empty();
            return;
        }
        loadOnce();
        saveIfChanged(false, now);
        if (!HUD.enabled() && !SpellTimerHud.HUD.enabled()) return;
        ItemStack held = client.player.getMainHandItem();
        ItemLore lore = held.get(DataComponents.LORE);
        if (lore == null) return;
        Optional<WynnClass> wynnClass = classOf(lore.lines());
        if (wynnClass.isEmpty()) return;

        model.setProfile(weaponProfile(held.getHoverName().getString(), lore.lines()));
        if (HUD.enabled()) box(tilesNow(wynnClass.get(), now)).draw(drawContext);
        if (SpellTimerHud.HUD.enabled()) {
            SpellTimerHud.render(drawContext, model.streakSpell(now), model.streakLength(now), model.msUntilReset(now));
        }
    }

    /** @param streaking the current streak is on this spell */
    private record Tile(String combo, String name, SpellCostModel.Prediction prediction, boolean surcharged,
                        boolean unaffordable, boolean streaking) {}

    private static List<Tile> tilesNow(WynnClass wynnClass, long now) {
        String streakSpell = model.streakSpell(now);
        int surcharge = model.surcharge(now);
        List<Tile> tiles = new ArrayList<>();
        for (int slot = 0; slot < 4; slot++) {
            String spell = wynnClass.spells.get(slot);
            SpellCostModel.Prediction prediction = model.predict(spell, now);
            boolean unaffordable = prediction != null && prediction.confirmed() && !prediction.upperBound() && mana.isPresent()
                    && prediction.cost() > mana.getAsInt();
            tiles.add(new Tile(wynnClass.combo(slot), spell, prediction, surcharge > 0 && prediction != null
                    && prediction.cost() > 1, unaffordable, spell.equals(streakSpell)));
        }
        return tiles;
    }

    /** What the HUD editor shows: mage mid-streak on Meteor, too low on mana to heal. */
    private static List<Tile> sampleTiles() {
        return List.of(
                new Tile("RLR", "Heal", new SpellCostModel.Prediction(28, false), true, true, false),
                new Tile("RRR", "Teleport", new SpellCostModel.Prediction(1, false), false, false, false),
                new Tile("RLL", "Meteor", new SpellCostModel.Prediction(26, false), true, false, true),
                new Tile("RRL", "Ice Snake", null, false, false, false));
    }

    /** The timer sits right under the costs until it's moved. */
    static String placementBelow() {
        return box(sampleTiles()).placementBelow(GAP);
    }

    private static HudBox box(List<Tile> tiles) {
        String layout = HUD.choice("layout");
        int columns = layout.equals("Column") ? 1 : layout.equals("Grid") ? 2 : tiles.size();
        int rows = (tiles.size() + columns - 1) / columns;
        boolean combo = HUD.on("combo"), name = HUD.on("name");
        int tileW = (int) HUD.number("tileWidth");
        // The combo glyphs need more room above them than plain text, and the smaller name less below it.
        int tileH = (combo ? 4 + LINE_H : 3) + LINE_H + (name ? NAME_H : 1);
        return new HudBox(HUD, columns * (tileW + GAP) - GAP, rows * (tileH + GAP) - GAP, (g, align) -> {
            for (int i = 0; i < tiles.size(); i++) {
                drawTile(g, tiles.get(i), i % columns * (tileW + GAP), i / columns * (tileH + GAP), tileW, tileH, combo, name);
            }
        }, (regions, align) -> {
            for (int i = 0; i < tiles.size(); i++) {
                int x = i % columns * (tileW + GAP), y = i / columns * (tileH + GAP), costY = combo ? y + 2 + LINE_H : y + 1;
                if (combo) regions.add(new HudBox.Region("combo", x + 1, y + 1, tileW - 2, costY - y - 1));
                regions.add(new HudBox.Region(tiles.get(i).surcharged ? "surcharged" : "cost", x + 1, costY, tileW - 2, LINE_H + 1));
                if (name) regions.add(new HudBox.Region("name", x + 1, costY + LINE_H + 1, tileW - 2, NAME_H));
            }
        });
    }

    private static void drawTile(GuiGraphicsExtractor g, Tile tile, int x, int y, int width, int height, boolean showCombo,
                                 boolean showName) {
        Font font = Minecraft.getInstance().font;
        g.fill(x, y, x + width, y + height, HUD.color(tile.unaffordable ? "unaffordable" : "background"));
        if (tile.streaking) g.outline(x, y, width, height, HUD.color("outline"));

        int lineY = y + 3;
        if (showCombo) {
            Component combo = comboGlyphs(tile.combo);
            g.text(font, combo, x + (width - font.width(combo)) / 2, y + 4, 0xFFFFFFFF, false);
            lineY = y + 4 + LINE_H;
        }
        Component cost = costText(tile);
        g.text(font, cost, x + (width - font.width(cost)) / 2, lineY, 0xFFFFFFFF, HUD.on("shadow"));

        if (!showName) return;
        float nameScale = 0.75F;
        String name = font.plainSubstrByWidth(tile.name, (int) ((width - 2) / nameScale));
        g.pose().pushMatrix();
        g.pose().translate(x + width / 2F, lineY + LINE_H);
        g.pose().scale(nameScale, nameScale);
        g.text(font, name, -font.width(name) / 2, 0, HUD.color("name"), false);
        g.pose().popMatrix();
    }

    private static Component comboGlyphs(String combo) {
        StringBuilder glyphs = new StringBuilder();
        for (char c : combo.toCharArray()) {
            if (!glyphs.isEmpty()) glyphs.append(' ');
            glyphs.append(c == 'R' ? RIGHT_CLICK : LEFT_CLICK);
        }
        return Component.literal(glyphs.toString()).withStyle(s -> s.withFont(WYNN_HUD_FONT));
    }

    private static Component costText(Tile tile) {
        if (tile.prediction == null) return Component.literal("?").withColor(0x888888);
        // Grey: remembered from an earlier session and not cast yet this session, so possibly out of date.
        int color = tile.unaffordable ? 0xFF5555 : !tile.prediction.confirmed() ? 0x999999
                : HUD.color(tile.surcharged ? "surcharged" : "cost") & 0xFFFFFF;
        String number = (tile.prediction.upperBound() ? "≤" : "") + tile.prediction.cost();
        MutableComponent text = Component.literal(number + " ").withColor(color);
        return text.append(Component.literal(MANA_ORB).withStyle(s -> s.withFont(WYNN_HUD_FONT).withColor(0xFFFFFF)));
    }
}
