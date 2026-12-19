package cf.avicia.avomod2.client.eventhandlers.hudevents.spellcost;

import java.util.List;
import java.util.Optional;

/**
 * The five Wynncraft classes and their spells in slot order (1st to 4th), from the official wiki (wynncraft.wiki.gg).
 * Spell slots use the click combos RLR, RRR, RLL, RRL; archer's are mirrored (LRL, LLL, LRR, LLR).
 */
public enum WynnClass {
    MAGE("Mage", false, "Heal", "Teleport", "Meteor", "Ice Snake"),
    WARRIOR("Warrior", false, "Bash", "Charge", "Uppercut", "War Scream"),
    ARCHER("Archer", true, "Arrow Storm", "Escape", "Arrow Bomb", "Arrow Shield"),
    ASSASSIN("Assassin", false, "Spin Attack", "Dash", "Multihit", "Smoke Bomb"),
    SHAMAN("Shaman", false, "Totem", "Haul", "Aura", "Uproot");

    private static final String[] COMBOS = {"RLR", "RRR", "RLL", "RRL"};

    /** First word of the item lore's class type, e.g. "Mage" in "Mage/Dark Wizard". */
    public final String loreName;
    public final List<String> spells;
    private final boolean mirroredCombos;

    WynnClass(String loreName, boolean mirroredCombos, String... spells) {
        this.loreName = loreName;
        this.mirroredCombos = mirroredCombos;
        this.spells = List.of(spells);
    }

    /** The click combo of a spell slot (0-3) as "R"/"L" letters, e.g. "RLR". */
    public String combo(int slot) {
        String combo = COMBOS[slot];
        if (!mirroredCombos) return combo;
        StringBuilder mirrored = new StringBuilder();
        for (char c : combo.toCharArray()) mirrored.append(c == 'R' ? 'L' : 'R');
        return mirrored.toString();
    }

    /** The class named in an item's "Class Type" lore text, e.g. "Class Type Mage/Dark Wizard". */
    public static Optional<WynnClass> fromClassTypeText(String text) {
        for (WynnClass c : values()) {
            if (text.contains(c.loreName + "/")) return Optional.of(c);
        }
        return Optional.empty();
    }
}
