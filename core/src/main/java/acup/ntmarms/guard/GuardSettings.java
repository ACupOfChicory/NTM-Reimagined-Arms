package acup.ntmarms.guard;

import java.util.Locale;

import acup.ntmarms.ReaimTimes;

/**
 * What the server checks of its players' reports: one switch, {@value #KEY} among the server's settings, on unless it says
 * otherwise. The margins are the mod's own and no setting: what an honest client on a slow connection needs, and no more.
 *
 * @param on         false hits are refused; off: reports are taken as they come
 * @param pathMargin blocks a reported point may lie off the bullet's way
 * @param targetMargin blocks it may lie past the body of the one it hit
 * @param headMargin blocks a hit said to be on the head may lie past it on the server; farther, the hit stays, and the
 *                   server says which part it is on
 * @param maxRewindMs how far back in time, ms, the one hit may have been there, however slow the shooter's connection
 */
public record GuardSettings(boolean on, double pathMargin, double targetMargin, double headMargin, int maxRewindMs) {
    public static final String KEY = "anticheat";
    public static final GuardSettings DEFAULTS = new GuardSettings(true, 0.25, 0.25, 0.1, 1000);
    private static final GuardSettings OFF = DEFAULTS.with(false);

    private static volatile GuardSettings fixed;

    /** the same margins, on or off */
    public GuardSettings with(boolean on) {
        return new GuardSettings(on, pathMargin, targetMargin, headMargin, maxRewindMs);
    }

    /** as the server's settings say now */
    public static GuardSettings get() {
        GuardSettings f = fixed;
        return f != null ? f : of(ReaimTimes.text(KEY, "true"));
    }

    /** these and not the settings' (tests, stands); null: the settings' again */
    public static void fix(GuardSettings settings) {
        fixed = settings;
    }

    /** off by a word that says so and no other: a slip must not leave the server unguarded */
    static GuardSettings of(String word) {
        return switch (word.trim().toLowerCase(Locale.ROOT)) {
            case "off", "false", "no", "0" -> OFF;
            default -> DEFAULTS;
        };
    }
}
