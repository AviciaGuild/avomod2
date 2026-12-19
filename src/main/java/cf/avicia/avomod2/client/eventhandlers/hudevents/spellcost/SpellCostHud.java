package cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost;

import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.configs.locations.LocationsHandler;
import cf.avicia.avomod2.client.locationselements.Element;
import cf.avicia.avomod2.client.locationselements.ElementGroup;
import cf.avicia.avomod2.client.locationselements.RectangleElement;
import cf.avicia.avomod2.core.CustomFile;
import java.awt.Color;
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
 * Shows, for the four spells of the held weapon's class, what casting each would cost right now, and a bar counting
 * down the 3 s until the repeated-cast surcharge resets (see {@link SpellCostModel}).
 * <p>
 * Everything comes from what Wynncraft already sends: the class from the held weapon's "Class Type" lore line (only
 * when it has the ✔, so an off-class weapon shows nothing), casts and their cost from the action bar
 * ("Meteor Cast! -16"), and current mana from the action bar's mana number. Click combos are drawn with Wynncraft's
 * own combo mouse glyphs from its resource pack font.
 */
public class SpellCostHud {
    static final String LOCATION_KEY = "spellCostHud";
    private static final Pattern CAST = Pattern.compile("([A-Z][A-Za-z' ]*?) Cast! -(\\d+)");
    /** Lore sprite Wynncraft puts before a requirement you meet (✔); an unmet one gets U+E007 (✘). */
    private static final int REQUIREMENT_MET = 0xE006;
    /** Wynncraft's space font encodes horizontal offsets as code points around U+D0000; above it means "move right". */
    private static final int OFFSET_ZERO = 0xD0000;

    private static final FontDescription WYNN_HUD_FONT =
            new FontDescription.Resource(Identifier.withDefaultNamespace("hud/gameplay/default/bottom_middle"));
    private static final String LEFT_CLICK = "\uE103", RIGHT_CLICK = "\uE104", MANA_ORB = "\uE531";

    static final int TILE_W = 44, TILE_H = 30, GAP = 2, BAR_H = 3;
    /** Room under the bar for the streak count, drawn below the tile being streaked on. */
    static final int STREAK_LABEL_H = 7;
    static final int WIDTH = 4 * TILE_W + 3 * GAP, HEIGHT = TILE_H + 2 + BAR_H + STREAK_LABEL_H;
    /** Wynncraft's glyphs sit higher than normal text (bigger font ascent); these shift them back into the tile. */
    private static final int COMBO_Y = 4, COST_Y = 13, NAME_Y = 22;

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
        if (!ConfigsHandler.getConfigBoolean(LOCATION_KEY)) return;
        ItemStack held = client.player.getMainHandItem();
        ItemLore lore = held.get(DataComponents.LORE);
        if (lore == null) return;
        Optional<WynnClass> wynnClass = classOf(lore.lines());
        if (wynnClass.isEmpty()) return;

        model.setProfile(weaponProfile(held.getHoverName().getString(), lore.lines()));
        getElementsToDraw(stateNow(wynnClass.get(), now)).draw(drawContext);
    }

    record TileState(String combo, String name, SpellCostModel.Prediction prediction, boolean surcharged,
                     boolean unaffordable, int streakLength) {}

    record WidgetState(List<TileState> tiles, float resetFraction, boolean surcharged) {}

    private static WidgetState stateNow(WynnClass wynnClass, long now) {
        String streakSpell = model.streakSpell(now);
        int surcharge = model.surcharge(now);
        List<TileState> tiles = new ArrayList<>();
        for (int slot = 0; slot < 4; slot++) {
            String spell = wynnClass.spells.get(slot);
            SpellCostModel.Prediction prediction = model.predict(spell, now);
            boolean unaffordable = prediction != null && prediction.confirmed() && !prediction.upperBound() && mana.isPresent()
                    && prediction.cost() > mana.getAsInt();
            tiles.add(new TileState(wynnClass.combo(slot), spell, prediction, surcharge > 0 && prediction != null
                    && prediction.cost() > 1, unaffordable, spell.equals(streakSpell) ? model.streakLength(now) : 0));
        }
        return new WidgetState(tiles, model.msUntilReset(now) / (float) SpellCostModel.RESET_MS, surcharge > 0);
    }

    /** What the Locations screen shows: mage mid-streak on Meteor. */
    public static WidgetState sampleState() {
        return new WidgetState(List.of(
                new TileState("RLR", "Heal", new SpellCostModel.Prediction(28, false), true, false, 0),
                new TileState("RRR", "Teleport", new SpellCostModel.Prediction(1, false), false, false, 0),
                new TileState("RLL", "Meteor", new SpellCostModel.Prediction(26, false), true, false, 3),
                new TileState("RRL", "Ice Snake", null, false, false, 0)), 0.6F, true);
    }

    public static ElementGroup getElementsToDraw(WidgetState state) {
        float scale = 1F;
        float x = LocationsHandler.getStartX(LOCATION_KEY, WIDTH, scale);
        float y = LocationsHandler.getStartY(LOCATION_KEY, scale);
        // A single rectangle: ElementGroup re-aligns rectangles and texts one by one when the HUD is moved to the
        // right half, which would scramble the tiles, so they are all drawn by one element instead.
        return new ElementGroup(LOCATION_KEY, scale, List.of(
                new RectangleElement(x, y, WIDTH, HEIGHT, new Color(0, 0, 0, 0)),
                new WidgetElement(x, y, state)));
    }

    private static class WidgetElement extends Element {
        private final WidgetState state;

        WidgetElement(float x, float y, WidgetState state) {
            super(x, y, 1F, Color.WHITE);
            this.state = state;
        }

        @Override
        public void draw(GuiGraphicsExtractor g) {
            Font font = Minecraft.getInstance().font;
            int x0 = (int) x, y0 = (int) y;
            for (int i = 0; i < state.tiles.size(); i++) {
                drawTile(g, font, state.tiles.get(i), x0 + i * (TILE_W + GAP), y0);
            }
            int barY = y0 + TILE_H + 2;
            g.fill(x0, barY, x0 + WIDTH, barY + BAR_H, 0x50FFFFFF);
            int filled = Math.round(WIDTH * state.resetFraction);
            if (filled > 0) g.fill(x0, barY, x0 + filled, barY + BAR_H, state.surcharged ? 0xFFFFAA00 : 0xFFCCCCCC);

            for (int i = 0; i < state.tiles.size(); i++) {
                int streak = state.tiles.get(i).streakLength;
                if (streak < 2) continue;
                String label = "×" + streak;
                float labelScale = 0.75F;
                g.pose().pushMatrix();
                g.pose().translate(x0 + i * (TILE_W + GAP) + TILE_W / 2F, barY + BAR_H + 1);
                g.pose().scale(labelScale, labelScale);
                g.text(font, label, -font.width(label) / 2, 0, 0xFFFFFFFF, true);
                g.pose().popMatrix();
            }
        }

        private static void drawTile(GuiGraphicsExtractor g, Font font, TileState tile, int tx, int ty) {
            g.fill(tx, ty, tx + TILE_W, ty + TILE_H, tile.unaffordable ? 0xB0601010 : 0x90000000);
            if (tile.streakLength > 0) g.outline(tx, ty, TILE_W, TILE_H, 0xFFFFFFFF);

            Component combo = comboGlyphs(tile.combo);
            g.text(font, combo, tx + (TILE_W - font.width(combo)) / 2, ty + COMBO_Y, 0xFFFFFFFF, false);

            Component cost = costText(tile);
            g.text(font, cost, tx + (TILE_W - font.width(cost)) / 2, ty + COST_Y, 0xFFFFFFFF, true);

            float nameScale = 0.75F;
            String name = font.plainSubstrByWidth(tile.name, (int) ((TILE_W - 2) / nameScale));
            g.pose().pushMatrix();
            g.pose().translate(tx + TILE_W / 2F, ty + NAME_Y);
            g.pose().scale(nameScale, nameScale);
            g.text(font, name, -font.width(name) / 2, 0, 0xFFAAAAAA, false);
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

        private static Component costText(TileState tile) {
            if (tile.prediction == null) return Component.literal("?").withColor(0x888888);
            // Grey: remembered from an earlier session and not cast yet this session, so possibly out of date.
            int color = tile.unaffordable ? 0xFF5555 : !tile.prediction.confirmed() ? 0x999999
                    : tile.surcharged ? 0xFFDD55 : 0xFFFFFF;
            String number = (tile.prediction.upperBound() ? "≤" : "") + tile.prediction.cost();
            MutableComponent text = Component.literal(number + " ").withColor(color);
            return text.append(Component.literal(MANA_ORB).withStyle(s -> s.withFont(WYNN_HUD_FONT).withColor(0xFFFFFF)));
        }
    }
}
