package cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

/**
 * Wynncraft's repeated-cast mana surcharge, as measured from Fieldnotes captures (December 2026):
 * <ul>
 *     <li>Every cast pays an extra {@code 5 × (length of the current same-spell streak − 1)} mana, whichever spell
 *     it is. So the first two casts of a streak cost the normal amount, the third +5, the fourth +10, and so on.</li>
 *     <li>Casting the same spell again extends the streak; casting a different one pays the surcharge and then
 *     starts a new streak of 1.</li>
 *     <li>The streak ends 3 s (60 ticks) after the last successful cast. Failed casts ("not enough mana") don't
 *     count.</li>
 *     <li>The shown cost never goes below 1, so a big cost reduction (e.g. Warp's -251 Teleport Cost) hides the
 *     surcharge until it is larger than the reduction.</li>
 * </ul>
 * A spell's own cost depends on gear, skill points and the ability tree, so it isn't computed but learned from casts:
 * shown cost minus the surcharge paid. A cast clamped at 1 only gives an upper bound.
 * <p>
 * Learned costs are saved between sessions, but gear, skill points or the ability tree may have changed meanwhile
 * (e.g. while playing without the mod), so a saved cost counts as unconfirmed until its spell is cast this session;
 * that first cast replaces it.
 * <p>
 * Pure logic, with time passed in, so it can be unit tested.
 */
public class SpellCostModel {
    public static final long RESET_MS = 3000;
    public static final int STEP = 5;

    /**
     * A spell's cost before the surcharge: exact, or only an upper bound when the cast was clamped at 1.
     * {@code confirmed}: seen this session, not only loaded from the save file.
     */
    record Estimate(int raw, boolean exact, boolean confirmed) {}

    /** A predicted cost: exact, or "at most" when only an upper bound is known; unconfirmed if only from the save. */
    public record Prediction(int cost, boolean upperBound, boolean confirmed) {
        public Prediction(int cost, boolean upperBound) {
            this(cost, upperBound, true);
        }
    }

    private String streakSpell = null;
    private int streakLength = 0;
    private long lastCastMs = 0;
    /** Learned costs, per profile (the held weapon, since it changes costs a lot) and spell. */
    private final Map<String, Estimate> estimates = new HashMap<>();
    private String profile = "";
    private boolean changed = false;

    /** Costs are learned separately per profile, e.g. per held weapon. */
    public void setProfile(String profile) {
        this.profile = profile;
    }

    public boolean streakActive(long now) {
        return streakLength > 0 && now - lastCastMs < RESET_MS;
    }

    /** Extra mana the next cast pays, whichever spell it is. */
    public int surcharge(long now) {
        return streakActive(now) ? STEP * Math.max(0, streakLength - 1) : 0;
    }

    public long msUntilReset(long now) {
        return streakActive(now) ? RESET_MS - (now - lastCastMs) : 0;
    }

    /** The spell the current streak is on, or null when there is none. */
    public String streakSpell(long now) {
        return streakActive(now) ? streakSpell : null;
    }

    public int streakLength(long now) {
        return streakActive(now) ? streakLength : 0;
    }

    /** A successful cast, with the cost Wynncraft showed for it ("Meteor Cast! -16"). */
    public void onCast(String spell, int shownCost, long now) {
        int surcharge = surcharge(now);
        String key = key(spell);
        Estimate old = estimates.get(key);
        Estimate updated;
        if (shownCost > 1) {
            updated = new Estimate(shownCost - surcharge, true, true);
        } else {
            // Clamped: the spell's own cost is at most 1 - surcharge.
            int bound = 1 - surcharge;
            boolean oldStillFits = old != null && old.raw + surcharge <= 1;
            if (!oldStillFits || (!old.exact && bound < old.raw)) {
                updated = new Estimate(bound, false, true);
            } else {
                updated = new Estimate(old.raw, old.exact, true);
            }
        }
        if (!updated.equals(old)) {
            estimates.put(key, updated);
            changed = true;
        }

        if (streakActive(now) && spell.equals(streakSpell)) {
            streakLength++;
        } else {
            streakSpell = spell;
            streakLength = 1;
        }
        lastCastMs = now;
    }

    /** What casting this spell now would cost, or null if it hasn't been cast yet with this profile. */
    public Prediction predict(String spell, long now) {
        Estimate estimate = estimates.get(key(spell));
        if (estimate == null) return null;
        int cost = Math.max(1, estimate.raw + surcharge(now));
        return new Prediction(cost, !estimate.exact && cost > 1, estimate.confirmed);
    }

    /** Whether learned costs changed since the last call, i.e. whether they need saving. */
    public boolean takeChanged() {
        boolean was = changed;
        changed = false;
        return was;
    }

    /** Learned costs for the save file: {"profile|spell": {"raw": -246, "exact": true}, ...}. */
    public JsonObject saveCosts() {
        JsonObject json = new JsonObject();
        estimates.forEach((key, estimate) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("raw", estimate.raw);
            entry.addProperty("exact", estimate.exact);
            json.add(key, entry);
        });
        return json;
    }

    /** Loads saved costs, as unconfirmed. Costs already learned this session are kept. */
    public void loadCosts(JsonObject json) {
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            try {
                JsonObject entry = e.getValue().getAsJsonObject();
                estimates.putIfAbsent(e.getKey(), new Estimate(entry.get("raw").getAsInt(), entry.get("exact").getAsBoolean(), false));
            } catch (RuntimeException ignored) {
                // A broken entry is just relearned.
            }
        }
    }

    /** Forgets the streak but keeps the learned costs (e.g. when changing worlds). */
    public void resetStreak() {
        streakSpell = null;
        streakLength = 0;
        lastCastMs = 0;
    }

    private String key(String spell) {
        return profile + "|" + spell;
    }
}
