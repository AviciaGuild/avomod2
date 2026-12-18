package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.client.eventhandlers.chatevents.AutoSkipDialogue.Action;
import cf.avicia.avomod2.utils.WynnDialogue;
import cf.avicia.avomod2.utils.WynnDialogue.Dialogue;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real Wynncraft dialogue boxes (action-bar messages captured December 2026 with Fieldnotes and checked against a
 * screen recording), plus variants where the required (purple) colour is moved to another option row.
 */
class AutoSkipDialogueTest {
    private static final Map<String, JsonElement> FIXTURES = new HashMap<>();

    @BeforeAll
    static void load() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                AutoSkipDialogueTest.class.getResourceAsStream("/dialogue/wynncraft-dialogue-2026-12.jsonl")), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
                FIXTURES.put(obj.get("name").getAsString(), obj.get("json"));
            }
        }
    }

    private static Component text(JsonElement json) {
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    private static Dialogue dialogue(String name) {
        return WynnDialogue.parse(text(Objects.requireNonNull(FIXTURES.get(name), name))).orElseThrow();
    }

    /** Copy of a captured dialogue with the purple "required" colour on option row {@code requiredRow} only. */
    private static Dialogue withRequiredRow(String name, int requiredRow) {
        JsonElement copy = FIXTURES.get(name).deepCopy();
        recolor(copy, requiredRow);
        return WynnDialogue.parse(text(copy)).orElseThrow();
    }

    private static void recolor(JsonElement el, int requiredRow) {
        if (el instanceof JsonArray arr) {
            arr.forEach(e -> recolor(e, requiredRow));
        } else if (el instanceof JsonObject obj) {
            if (obj.has("font") && obj.get("font").getAsString().matches(".*/choice_\\d") && obj.has("text")
                    && obj.get("text").getAsString().chars().anyMatch(Character::isLetter)) {
                boolean required = obj.get("font").getAsString().endsWith("choice_" + requiredRow);
                if (required) obj.addProperty("color", "light_purple");
                else obj.remove("color");
            }
            if (obj.has("extra")) recolor(obj.get("extra"), requiredRow);
        }
    }

    /** Copy of a captured dialogue with every font id passed through {@code rename}. */
    private static JsonElement withFonts(String name, java.util.function.UnaryOperator<String> rename) {
        JsonElement copy = FIXTURES.get(name).deepCopy();
        renameFonts(copy, rename);
        return copy;
    }

    private static void renameFonts(JsonElement el, java.util.function.UnaryOperator<String> rename) {
        if (el instanceof JsonArray arr) {
            arr.forEach(e -> renameFonts(e, rename));
        } else if (el instanceof JsonObject obj) {
            if (obj.has("font")) obj.addProperty("font", rename.apply(obj.get("font").getAsString()));
            if (obj.has("extra")) renameFonts(obj.get("extra"), rename);
        }
    }

    /** Copy of a captured dialogue with the option markers removed, so the selection can't be read. */
    private static Dialogue withoutMarkers(String name) {
        return WynnDialogue.parse(text(withFonts(name, f -> f.endsWith("/choice") ? "minecraft:default" : f))).orElseThrow();
    }

    // --- parsing ---

    @Test
    void parsesFourOptionsWithSelection() {
        Dialogue top = dialogue("board_four_options_top_selected");
        assertEquals("Is there anything of interest here?", top.body());
        assertEquals(List.of("Pishlas poster", "Left notice", "Right notice", "Review the board"),
                top.options().stream().map(WynnDialogue.Option::text).toList());
        assertEquals(0, top.selectedIndex());
        assertTrue(top.requiredOption().isEmpty());
        assertTrue(top.canChooseOption());

        assertEquals(3, dialogue("board_four_options_bottom_selected").selectedIndex());
    }

    @Test
    void parsesRequiredOption() {
        Dialogue d = dialogue("mansion_required_selected");
        assertEquals("Do you wish to enter the mansion again?", d.body());
        assertEquals(2, d.options().getFirst().index()); // two options use rows 2 and 3
        assertEquals("Yes, enter the mansion.", d.requiredOption().orElseThrow().text());
        assertEquals(2, d.requiredOption().orElseThrow().index());
        assertEquals(2, d.selectedIndex());
        assertEquals(3, dialogue("mansion_other_selected").selectedIndex());
    }

    @Test
    void pagesWithoutOptions() {
        Dialogue typing = dialogue("typing_confirm_no_options");
        assertFalse(typing.hasOptions());
        assertTrue(typing.canConfirm());
        assertTrue(dialogue("continue_page").canContinue());
    }

    @Test
    void gameplayHudIsNotADialogue() {
        assertTrue(WynnDialogue.parse(text(FIXTURES.get("gameplay_hud_no_dialogue"))).isEmpty());
    }

    // --- decisions ---

    @Test
    void confirmsRequiredOptionWhenAlreadySelected() {
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(dialogue("mansion_required_selected"), 0, false, -1).action());
    }

    @Test
    void scrollsUpToRequiredOptionAbove() {
        // Real frame: player had moved to "No, stay away." (row 3); required "Yes" is row 2, one row up.
        assertEquals(Action.SCROLL_UP, AutoSkipDialogue.decide(dialogue("mansion_other_selected"), 0, false, -1).action());
    }

    @Test
    void scrollsTowardsRequiredOptionInEveryDirection() {
        // Selection on row 0 (top): required row below -> scroll down.
        assertEquals(Action.SCROLL_DOWN, AutoSkipDialogue.decide(withRequiredRow("board_four_options_top_selected", 3), 0, false, -1).action());
        assertEquals(Action.SCROLL_DOWN, AutoSkipDialogue.decide(withRequiredRow("board_four_options_top_selected", 1), 0, false, -1).action());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(withRequiredRow("board_four_options_top_selected", 0), 0, false, -1).action());
        // Selection on row 3 (bottom): required row above -> scroll up.
        assertEquals(Action.SCROLL_UP, AutoSkipDialogue.decide(withRequiredRow("board_four_options_bottom_selected", 0), 0, false, -1).action());
        assertEquals(Action.SCROLL_UP, AutoSkipDialogue.decide(withRequiredRow("board_four_options_bottom_selected", 2), 0, false, -1).action());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(withRequiredRow("board_four_options_bottom_selected", 3), 0, false, -1).action());
    }

    @Test
    void noRequiredOptionPicksAfterVisibleCountdown() {
        Dialogue d = dialogue("board_four_options_top_selected");
        AutoSkipDialogue.Decision start = AutoSkipDialogue.decide(d, 0, false, -1);
        assertEquals(Action.START_COUNTDOWN, start.action());
        assertTrue(start.status().getFirst().getString().contains("Pishlas poster"), start.status().toString());

        assertEquals(Action.WAIT, AutoSkipDialogue.decide(d, AutoSkipDialogue.PICK_COUNTDOWN_MS / 2, true, -1).action());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(d, AutoSkipDialogue.PICK_COUNTDOWN_MS, true, -1).action());
    }

    @Test
    void afterConfirmItWaitsForTheServerInsteadOfRestartingTheCountdown() {
        Dialogue d = dialogue("board_four_options_top_selected");
        AutoSkipDialogue.Decision waiting = AutoSkipDialogue.decide(d, 0, false, 100);
        assertEquals(Action.WAIT, waiting.action());
        String shown = waiting.status().getFirst().getString().replaceAll("§.", "");
        assertTrue(shown.contains("picking Pishlas poster"), shown);
        assertFalse(shown.contains(" in "), "must not show a countdown again: " + shown);
        // Wynncraft ignored the press (it does for ~1 s after options appear): press again.
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(d, 0, false, AutoSkipDialogue.CONFIRM_RETRY_MS).action());
        // Same for the required option.
        Dialogue required = dialogue("mansion_required_selected");
        assertEquals(Action.WAIT, AutoSkipDialogue.decide(required, 0, false, 100).action());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(required, 0, false, AutoSkipDialogue.CONFIRM_RETRY_MS).action());
    }

    @Test
    void pageChangesAreDetected() {
        Dialogue options = dialogue("board_four_options_top_selected");
        Dialogue nextText = dialogue("typing_confirm_no_options");
        // Same page, selection moved: not a new page (the pause must hold while the player picks).
        assertFalse(AutoSkipDialogue.isNewPage(options.optionsSignature(), options.body().length(),
                dialogue("board_four_options_bottom_selected")));
        // Options gone and text restarted: new page, so auto-skip resumes after the player's choice.
        assertTrue(AutoSkipDialogue.isNewPage(options.optionsSignature(), options.body().length(), nextText));
        // Text page typing itself out: same page.
        assertFalse(AutoSkipDialogue.isNewPage(nextText.optionsSignature(), 0, nextText));
    }

    @Test
    void textPagesAreSkipped() {
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(dialogue("continue_page"), 0, false, -1).action());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(dialogue("typing_confirm_no_options"), 0, false, -1).action());
    }

    // --- NPC dialogue (style/default fonts, December 18 captures) ---

    @Test
    void parsesNpcDialogueWithDefaultStyle() {
        // Volgu, Overdue Package: "I'll have to think about it." (row 2) highlighted, required "Sure!" (row 3).
        Dialogue other = dialogue("npc_two_options_other_selected");
        assertTrue(other.body().startsWith("Will you please go down there"), other.body());
        assertEquals("Sure!", other.requiredOption().orElseThrow().text());
        assertEquals(3, other.requiredOption().orElseThrow().index());
        assertEquals(2, other.selectedIndex());
        assertEquals(Action.SCROLL_DOWN, AutoSkipDialogue.decide(other, 0, false, -1).action());

        Dialogue required = dialogue("npc_two_options_required_selected");
        assertEquals(3, required.selectedIndex());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(required, 0, false, -1).action());
    }

    @Test
    void scrollingOptionTextKeepsThePageSignature() {
        // The Scavenger: long options scroll sideways, so their text differs between these two frames.
        Dialogue a = dialogue("npc_scrolling_options_a");
        Dialogue b = dialogue("npc_scrolling_options_b");
        assertNotEquals(a.options().get(1).text(), b.options().get(1).text());
        assertEquals(a.optionsSignature(), b.optionsSignature());
        assertFalse(AutoSkipDialogue.isNewPage(a.optionsSignature(), a.body().length(), b));
        assertEquals(0, a.selectedIndex());
        assertEquals("Let's trade!", a.requiredOption().orElseThrow().text());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(a, 0, false, -1).action());
    }

    @Test
    void renamedStyleFontsStillParse() {
        // Wynncraft has already renamed the style folder once (reserved -> default); any other name must work too.
        Dialogue d = WynnDialogue.parse(text(withFonts("npc_scrolling_options_a",
                f -> f.replace("/style/default/", "/style/some_new_style/")))).orElseThrow();
        assertEquals(0, d.selectedIndex());
        assertEquals(4, d.options().size());
    }

    // --- fallbacks when the selection can't be read ---

    @Test
    void unreadableSelectionWithRequiredOptionWaitsAndSaysSo() {
        Dialogue d = withoutMarkers("npc_two_options_other_selected");
        assertEquals(-1, d.selectedIndex());
        AutoSkipDialogue.Decision decision = AutoSkipDialogue.decide(d, 0, false, -1);
        assertEquals(Action.WAIT, decision.action());
        String shown = decision.status().getFirst().getString().replaceAll("§.", "");
        assertTrue(shown.contains("can't read"), shown);
    }

    @Test
    void unreadableSelectionWithoutRequiredOptionStillPicks() {
        Dialogue d = withoutMarkers("board_four_options_top_selected");
        assertEquals(-1, d.selectedIndex());
        assertEquals(Action.START_COUNTDOWN, AutoSkipDialogue.decide(d, 0, false, -1).action());
        assertEquals(Action.SNEAK, AutoSkipDialogue.decide(d, AutoSkipDialogue.PICK_COUNTDOWN_MS, true, -1).action());
    }
}
