package acup.gunfeel;

import java.io.IOException;
import java.util.Locale;

/**
 * The player's one quality setting ({@code quality} in ntm-gunfeel.properties), from the cheapest step to the dearest.
 * What a step means for each effect is in {@link QualityTable}; {@link #HIGH} is the mod as it looks by default.
 *
 * <p>Client only, and looks only: nothing the server works out (damage, hitboxes, what a bot hears) may ask for it.
 *
 * <p>A settings screen needs {@link #values()}, {@link #current()} and {@link #choose}.
 */
public enum Quality {
    MINIMAL, LOW, MEDIUM, HIGH, REALISM;

    private static volatile Quality now = HIGH;

    /** as the settings file and the command spell it */
    public final String id = name().toLowerCase(Locale.ROOT);

    /** the step of that name; an unknown one is the default */
    public static Quality of(String id) {
        Quality q = find(id);
        return q == null ? HIGH : q;
    }

    /** the step of that name, null = there is none */
    public static Quality find(String id) {
        String s = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        for (Quality q : values()) if (q.id.equals(s)) return q;
        return null;
    }

    /** "minimal, low, ..." */
    public static String names() {
        StringBuilder s = new StringBuilder();
        for (Quality q : values()) s.append(s.length() == 0 ? "" : ", ").append(q.id);
        return s.toString();
    }

    /** the step in force: a field read, for the effects */
    public static Quality now() {
        return now;
    }

    /** the step in force, the settings file looked at first: for a screen, which may be open with no world to read it */
    public static Quality current() {
        Config.poll();
        Config.select(Config.selectedGun());
        return now;
    }

    /** writes the step to the settings file and puts it in force at once; what the player set by hand stays */
    public static void choose(Quality q) throws IOException {
        Config.setInFile("quality", q.id);
        current();
    }

    /** Config's reading of the key: the step taken, the text as it was written given back */
    static String read(String text) {
        now = of(text);
        return text.trim();
    }

    /**
     * Config's reading of {@code smokeQuality}. "off" was a setting once: the clouds were not drawn from outside, and
     * whoever set it saw through the smoke others hid in. It is the cheapest smoke now.
     */
    static String readSmoke(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT);
        return s.equals("off") ? QualityTable.SMOKE.at(MINIMAL) : s;
    }
}
