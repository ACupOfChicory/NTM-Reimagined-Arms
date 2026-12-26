package acup.gunfeel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the one door could not tell or the balance's table has no line for, one line of the log each, with all that is
 * known of it: read through, the list says what to name or to add. Nothing stops for it: the hurt gets the nearest
 * line's numbers.
 */
final class HurtMisses {
    private HurtMisses() {
    }

    /** a server full of other mods' weapons does not fill the log or the memory */
    static final int MOST = 300;

    private static final Map<String, String> SEEN = new LinkedHashMap<>();

    /** {@code why}: "not told" or "no line"; false: this thing has had its line */
    static synchronized boolean note(String why, HurtWhat what, HurtWhat.Clues c) {
        // the same thing by whatever tells it apart; the damage is not of it, a blast's falls with the distance
        String key = why + '|' + what + '|' + (what.untold() ? c.type() + '|' + c.direct() + '|' + c.striker() + '|' + c.weapon() : "");
        if (SEEN.size() >= MOST || SEEN.containsKey(key)) return false;
        String line = String.format(Locale.ROOT, "%s: %s %s%s%s | type %s, damage %.2f%s | by %s, through %s, item %s", why,
                what.of().name().toLowerCase(Locale.ROOT), what.name(), what.ammo() == null ? "" : " with " + what.ammo(), what.mob() ? ", a mob's" : "",
                c.type(), c.arrived(), what.blast() ? ", a blast" : "", c.striker(), c.direct(), c.weapon());
        SEEN.put(key, line);
        ModLog.LOGGER.warn("The balance: a player hurt by a thing {}", line);
        return true;
    }

    static synchronized List<String> lines() {
        return List.copyOf(SEEN.values());
    }

    static synchronized void forget() {
        SEEN.clear();
    }
}
