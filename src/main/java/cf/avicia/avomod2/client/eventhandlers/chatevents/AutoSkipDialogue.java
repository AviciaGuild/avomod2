package cf.avicia.avomod2.client.eventhandlers.chatevents;

import cf.avicia.avomod2.client.AvoMod2Client;
import cf.avicia.avomod2.client.configs.ConfigsHandler;
import cf.avicia.avomod2.client.hud.HudBox;
import cf.avicia.avomod2.client.hud.HudElement;
import cf.avicia.avomod2.client.hud.HudOption;
import cf.avicia.avomod2.utils.WynnDialogue;
import cf.avicia.avomod2.utils.WynnDialogue.Dialogue;
import cf.avicia.avomod2.utils.WynnDialogue.Option;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Skips Wynncraft dialogue by pressing sneak, and scrolls to the required (purple) option when there is one.
 * <p>
 * It always shows what it is doing next to the dialogue box, and steps aside as soon as the player takes over:
 * any sneak press or option change by the player pauses it until the dialogue moves on to the next page.
 * Options with no required choice are picked after a short visible countdown, so the player can intervene.
 */
public class AutoSkipDialogue {
    public static final HudElement HUD = new HudElement("dialogueStatus", "Dialogue auto-skip status", null,
            AutoSkipDialogue::defaultPlacement, 1F, 0x00000000,
            () -> box(lines("§eAuto-skip ⏸ paused §7(manual input)", "§7resumes on the next page")),
            HudOption.plainPart("state", "What it's doing", ""),
            HudOption.plainPart("details", "Details", "The lines under the first one."));

    private static final int SNEAK_HOLD_TICKS = 4;
    private static final int SNEAK_COOLDOWN_TICKS = 2;
    private static final long SCROLL_INTERVAL_MS = 300;
    /** A selection change within this long after our own scroll is ours; later changes are the player's. */
    private static final long OWN_SCROLL_GRACE_MS = 700;
    static final long PICK_COUNTDOWN_MS = 1000;
    /**
     * After a confirm press, wait this long for the page to change before pressing again. Wynncraft takes 0.1-0.3 s
     * to respond, and ignores confirms for roughly the first second after options appear (seen in captures).
     */
    static final long CONFIRM_RETRY_MS = 400;

    private static KeyMapping keyBinding;

    // Sneak press state, driven by client ticks (no threads).
    private static int sneakHoldTicks = 0;
    private static int sneakCooldownTicks = 0;

    // Per-dialogue state.
    private static boolean dialogueOpen = false;
    private static boolean pausedByPlayer = false;
    private static int lastSelected = -1;
    private static String lastOptionsSignature = "";
    private static int lastBodyLength = 0;
    private static long lastOwnScrollMs = 0;
    private static long countdownStartMs = 0;
    private static long confirmPressedAtMs = 0;

    /** What the indicator shows; empty when no dialogue is open. */
    private static List<Component> status = List.of();

    public static void initKeybind() {
        keyBinding = new KeyMapping("Toggle auto skip dialogue", InputConstants.KEY_PERIOD, AvoMod2Client.avomodCategory);
        KeyMappingHelper.registerKeyMapping(keyBinding);
    }

    /** Old-style dialogue in chat. */
    public static Component onMessage(Component message) {
        if (!ConfigsHandler.getConfigBoolean("skipDialogue") || pausedByPlayer) return message;
        if (message.getString().contains("  Press SHIFT to continue") || message.getString().contains("  Press SNEAK to continue")) {
            pressSneak();
        }
        return message;
    }

    public static void onTick() {
        Minecraft client = Minecraft.getInstance();
        while (keyBinding.consumeClick()) {
            boolean enabled = !ConfigsHandler.getConfigBoolean("skipDialogue");
            ConfigsHandler.updateConfigs("skipDialogue", enabled ? "Enabled" : "Disabled");
            pausedByPlayer = false;
            client.gui.hud.getChat().addClientSystemMessage(Component.nullToEmpty(enabled ? "§7Auto dialogue skip §aEnabled" : "§7Auto dialogue skip §cDisabled"));
        }
        tickSneak(client);
        // Real key presses increment the binding's press counter; our own setPressed() never does. Polling whether
        // the key is held is unreliable: e.g. after Cmd+Shift+5 the window never sees Shift being released.
        boolean sneakJustPressed = false;
        while (client.options.keyShift.consumeClick()) sneakJustPressed = true;

        Optional<Dialogue> parsed = client.player == null || client.gui.hud.overlayMessageTime <= 0
                ? Optional.empty() : WynnDialogue.parse(client.gui.hud.overlayMessageString);
        if (parsed.isEmpty()) {
            if (dialogueOpen) onDialogueClosed();
            status = List.of();
            return;
        }
        Dialogue dialogue = parsed.get();
        dialogueOpen = true;
        long now = System.currentTimeMillis();

        if (!ConfigsHandler.getConfigBoolean("skipDialogue")) {
            setStatus("§8Auto-skip off", "§8press " + keyBinding.getTranslatedKeyMessage().getString() + " to enable");
            trackSelection(dialogue);
            return;
        }

        if (pausedByPlayer && isNewPage(lastOptionsSignature, lastBodyLength, dialogue)) {
            // The player made their choice (or skipped this page themselves); take over again from the next page.
            pausedByPlayer = false;
        }
        detectPlayerInput(dialogue, sneakJustPressed, now);
        trackSelection(dialogue);
        if (pausedByPlayer) {
            setStatus("§eAuto-skip ⏸ paused §7(manual input)", "§7resumes on the next page");
            return;
        }

        long msSinceConfirm = confirmPressedAtMs == 0 ? -1 : now - confirmPressedAtMs;
        Decision decision = decide(dialogue, now - countdownStartMs, countdownStartMs != 0, msSinceConfirm);
        switch (decision.action) {
            case WAIT -> {}
            case SNEAK -> {
                if (pressSneak() && dialogue.hasOptions()) confirmPressedAtMs = now;
            }
            case SCROLL_UP, SCROLL_DOWN -> {
                if (now - lastOwnScrollMs >= SCROLL_INTERVAL_MS && sneakHoldTicks == 0) {
                    scroll(client, decision.action == Action.SCROLL_UP);
                    lastOwnScrollMs = now;
                }
            }
            case START_COUNTDOWN -> countdownStartMs = now;
        }
        status = decision.status;
    }

    enum Action { WAIT, SNEAK, SCROLL_UP, SCROLL_DOWN, START_COUNTDOWN }

    record Decision(Action action, List<Component> status) {}

    /**
     * Pure decision logic, so it can be unit tested with captured dialogue.
     *
     * @param msSinceConfirm time since auto-skip pressed confirm on this page, or -1 if it hasn't yet
     */
    static Decision decide(Dialogue dialogue, long countdownElapsedMs, boolean countdownRunning, long msSinceConfirm) {
        if (dialogue.hasOptions() && dialogue.canChooseOption()) {
            Optional<Option> required = dialogue.requiredOption();
            boolean waitingForServer = msSinceConfirm >= 0 && msSinceConfirm < CONFIRM_RETRY_MS;
            if (required.isPresent()) {
                if (dialogue.selectedIndex() < 0) {
                    // Without the selection we can't tell which way to scroll, and confirming could pick wrong.
                    return new Decision(Action.WAIT, lines("§eAuto-skip ⏸ can't read the selected option",
                            "§7choose §d" + required.get().text() + "§7 yourself"));
                }
                int diff = dialogue.selectedIndex() - required.get().index();
                if (diff == 0) {
                    List<Component> confirming = lines("§aAuto-skip ▶ confirming §d" + required.get().text() + (msSinceConfirm >= 0 ? "§a…" : ""), "§7(required option)");
                    return new Decision(waitingForServer ? Action.WAIT : Action.SNEAK, confirming);
                }
                return new Decision(diff > 0 ? Action.SCROLL_UP : Action.SCROLL_DOWN,
                        lines("§aAuto-skip ▶ selecting required option " + (diff > 0 ? "↑" : "↓"), "§7scroll or sneak to take over"));
            }
            // No required option: any choice is fine, so this works even when the selection couldn't be read.
            String picked = dialogue.selectedOption().map(Option::text).orElse("the highlighted option");
            if (msSinceConfirm >= 0) {
                // Already pressed confirm; keep showing the pick (no countdown restart) until the page changes.
                return new Decision(waitingForServer ? Action.WAIT : Action.SNEAK, lines("§aAuto-skip ▶ picking §f" + picked + "§a…"));
            }
            if (!countdownRunning) {
                return new Decision(Action.START_COUNTDOWN, countdownLines(picked, PICK_COUNTDOWN_MS));
            }
            long remaining = PICK_COUNTDOWN_MS - countdownElapsedMs;
            if (remaining <= 0) {
                return new Decision(Action.SNEAK, lines("§aAuto-skip ▶ picking §f" + picked));
            }
            return new Decision(Action.WAIT, countdownLines(picked, remaining));
        }
        if (dialogue.canContinue() || dialogue.canConfirm()) {
            return new Decision(Action.SNEAK, lines("§aAuto-skip ▶ skipping"));
        }
        return new Decision(Action.WAIT, lines("§aAuto-skip ▶ waiting"));
    }

    private static List<Component> countdownLines(String picked, long remainingMs) {
        return lines(String.format("§aAuto-skip ▶ picking §f%s §ain %.1fs", picked, remainingMs / 1000.0),
                "§7no required option · scroll to choose yourself");
    }

    /**
     * A new page: the option set changed (including options appearing or disappearing), or the text got shorter,
     * which happens when the next page starts typing itself out.
     */
    static boolean isNewPage(String previousOptionsSignature, int previousBodyLength, Dialogue now) {
        return !now.optionsSignature().equals(previousOptionsSignature) || now.body().length() < previousBodyLength;
    }

    /** A new sneak press or a selection change that isn't ours means the player wants control of this page. */
    private static void detectPlayerInput(Dialogue dialogue, boolean sneakJustPressed, long now) {
        if (sneakJustPressed) {
            pausedByPlayer = true;
        }
        boolean samePage = dialogue.optionsSignature().equals(lastOptionsSignature);
        if (samePage && lastSelected >= 0 && dialogue.selectedIndex() >= 0 && dialogue.selectedIndex() != lastSelected
                && now - lastOwnScrollMs > OWN_SCROLL_GRACE_MS) {
            pausedByPlayer = true;
        }
    }

    private static void trackSelection(Dialogue dialogue) {
        if (!dialogue.optionsSignature().equals(lastOptionsSignature)) {
            lastOptionsSignature = dialogue.optionsSignature();
            countdownStartMs = 0;
            confirmPressedAtMs = 0;
        }
        lastSelected = dialogue.selectedIndex();
        lastBodyLength = dialogue.body().length();
    }

    private static void onDialogueClosed() {
        dialogueOpen = false;
        pausedByPlayer = false;
        lastSelected = -1;
        lastOptionsSignature = "";
        lastBodyLength = 0;
        countdownStartMs = 0;
        confirmPressedAtMs = 0;
    }

    /** Starts a short sneak press; returns false if one is still in progress or cooling down. */
    private static boolean pressSneak() {
        if (sneakHoldTicks > 0 || sneakCooldownTicks > 0) return false;
        Minecraft.getInstance().options.keyShift.setDown(true);
        sneakHoldTicks = SNEAK_HOLD_TICKS;
        return true;
    }

    private static void tickSneak(Minecraft client) {
        if (sneakHoldTicks > 0) {
            sneakHoldTicks--;
            if (sneakHoldTicks == 0) {
                client.options.keyShift.setDown(false);
                sneakCooldownTicks = SNEAK_COOLDOWN_TICKS;
            }
        } else if (sneakCooldownTicks > 0) {
            sneakCooldownTicks--;
        }
    }

    private static void scroll(Minecraft client, boolean up) {
        if (client.getConnection() == null || client.player == null) return;
        // Wynncraft moves the highlight one row per hotbar slot change and then snaps the slot back.
        int slot = Math.floorMod(client.player.getInventory().getSelectedSlot() + (up ? -1 : 1), 9);
        client.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
    }

    // --- indicator ---

    private static void setStatus(String... lines) {
        status = lines(lines);
    }

    private static List<Component> lines(String... lines) {
        List<Component> out = new ArrayList<>();
        for (String l : lines) out.add(Component.nullToEmpty(l));
        return out;
    }

    public static void render(GuiGraphicsExtractor context) {
        if (!status.isEmpty()) box(status).draw(context);
    }

    private static HudBox box(List<Component> lines) {
        List<Component> shown = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String part = i == 0 ? "state" : "details";
            if (HUD.on(part)) shown.add(HudElement.tagged(lines.get(i).copy(), part));
        }
        return HudBox.rows(HUD, shown);
    }

    /**
     * To the right of the dialogue box (the left side is where chat appears). The box is placed by the Wynncraft
     * resource pack relative to the bottom centre of the screen; its right edge is about 127 GUI units right of centre
     * (measured from a recording).
     */
    private static String defaultPlacement() {
        Window window = Minecraft.getInstance().getWindow();
        float width = window.getGuiScaledWidth(), height = window.getGuiScaledHeight();
        return (width / 2 + 131) / width + "," + (height - 107) / height + ",true";
    }
}
