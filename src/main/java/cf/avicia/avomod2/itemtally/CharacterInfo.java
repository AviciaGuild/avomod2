package cf.avicia.avomod2.itemtally;

import java.util.HashMap;
import java.util.Map;

/** What is known about one class (character) of the account. Only touched on the tally thread; the UI gets copies. */
final class CharacterInfo {
    enum State { ACTIVE, DELETED, PENDING_DELETION, IN_BACKUPS }

    /** The 8 characters the Character Info compass shows; the start of the class's UUID. */
    final String id;
    /** As the class menu calls it, e.g. "Mage" or the reskin "Dark Wizard". */
    String className = "";
    String nickname = "";
    int level = 0;
    boolean ironman, ultimateIronman, hunted, hardcore, craftsman;
    /** Hours played according to the class menu when it was last seen there, or -1. */
    double playtime = -1;
    /** Seconds played with the mod since then. */
    long trackedSeconds = 0;
    int menuSlot = -1;
    /** Quests and discoveries done, and how many there are, according to the content book. */
    int bookDone = 0, bookTotal = 0;
    State state = State.ACTIVE;
    long lastPlayed = 0;
    /** When it turned out this class was played without the mod; its storages seen before that may have changed. */
    long playedElsewhereAt = 0;
    /** After holding weapons for this long, the time before it counts half: a new main weapon takes over within hours, however long the old one was used. */
    private static final double WEAPON_HALF_LIFE_SECONDS = 5 * 3600;
    /** How far ahead another weapon must be to become the main one, so that two used equally don't keep trading places. */
    private static final double MAIN_WEAPON_LEAD = 1.2;
    /** Seconds each weapon was held, fading as above. Nothing fades while the class isn't played. */
    final Map<String, Double> weaponSeconds = new HashMap<>();
    private String mainWeapon = "";

    CharacterInfo(String id) {
        this.id = id;
    }

    CharacterInfo copy() {
        CharacterInfo c = new CharacterInfo(id);
        c.className = className;
        c.nickname = nickname;
        c.level = level;
        c.ironman = ironman;
        c.ultimateIronman = ultimateIronman;
        c.hunted = hunted;
        c.hardcore = hardcore;
        c.craftsman = craftsman;
        c.playtime = playtime;
        c.trackedSeconds = trackedSeconds;
        c.menuSlot = menuSlot;
        c.bookDone = bookDone;
        c.bookTotal = bookTotal;
        c.state = state;
        c.lastPlayed = lastPlayed;
        c.playedElsewhereAt = playedElsewhereAt;
        c.weaponSeconds.putAll(weaponSeconds);
        c.mainWeapon = mainWeapon;
        return c;
    }

    /** Ironmen can't use shared storages or trade, so their items can't leave them. */
    boolean isIronman() {
        return ironman || ultimateIronman;
    }

    /** These weapons were held for this many more seconds. */
    void held(Map<String, Long> seconds) {
        double fade = Math.pow(0.5, seconds.values().stream().mapToLong(Long::longValue).sum() / WEAPON_HALF_LIFE_SECONDS);
        weaponSeconds.replaceAll((weapon, s) -> s * fade);
        seconds.forEach((weapon, s) -> weaponSeconds.merge(weapon, (double) s, Double::sum));
        updateMainWeapon();
        weaponSeconds.values().removeIf(s -> s < 0.5);
    }

    /** As saved. Files from before the main weapon was saved don't have one. */
    void restoreWeapons(Map<String, Double> seconds, String main) {
        weaponSeconds.putAll(seconds);
        mainWeapon = main;
        updateMainWeapon();
    }

    private void updateMainWeapon() {
        weaponSeconds.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(top -> {
            if (top.getValue() > weaponSeconds.getOrDefault(mainWeapon, 0.0) * MAIN_WEAPON_LEAD) mainWeapon = top.getKey();
        });
    }

    /** The weapon that was held the most lately, or "". */
    String mainWeapon() {
        return mainWeapon;
    }

    /** "Zoomer", "Mage", or something recognisable while neither is known. */
    String shortName() {
        return !nickname.isEmpty() ? nickname : !className.isEmpty() ? className : "Class " + id;
    }

    /** "Zoomer (Mage Lv. 121, Warp)": enough to tell apart classes of the same kind. */
    String label() {
        StringBuilder sb = new StringBuilder(shortName());
        if (nickname.isEmpty()) {
            if (level > 0) sb.append(" Lv. ").append(level);
            if (!mainWeapon().isEmpty()) sb.append(" (").append(mainWeapon()).append(")");
        } else {
            sb.append(" (").append(className);
            if (level > 0) sb.append(" Lv. ").append(level);
            if (!mainWeapon().isEmpty()) sb.append(", ").append(mainWeapon());
            sb.append(")");
        }
        return sb.toString();
    }

    /** "ultimate ironman", "deleted, in backups"...; "" for an ordinary class. */
    String tag() {
        String mode = ultimateIronman ? "ultimate ironman" : ironman ? "ironman" : "";
        String deleted = switch (state) {
            case ACTIVE -> "";
            case DELETED -> "deleted";
            case PENDING_DELETION -> "being deleted";
            case IN_BACKUPS -> "deleted, in backups";
        };
        return mode.isEmpty() ? deleted : deleted.isEmpty() ? mode : mode + ", " + deleted;
    }
}
