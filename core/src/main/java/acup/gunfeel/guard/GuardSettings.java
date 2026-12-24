package acup.gunfeel.guard;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import acup.gunfeel.GameDirs;

/**
 * What the server checks of its players' reports, config/ntm-gunfeel-guard.properties. A file of its own: the server's
 * other settings all go to the players, and the margins here are nobody's business but the server's.
 *
 * @param mode       off: reports are taken as they come; watch: checked and counted, taken all the same; on: refused
 * @param pathMargin blocks a reported point may lie off the bullet's way
 * @param targetMargin blocks it may lie past the body of the one it hit
 * @param headMargin blocks a hit said to be on the head may lie past it on the server
 * @param maxRewindMs how far back in time, ms, the one hit may have been there, however slow the shooter's connection
 */
public record GuardSettings(Mode mode, double pathMargin, double targetMargin, double headMargin, int maxRewindMs) {
    public enum Mode {
        OFF, WATCH, ON
    }

    public static final String FILE = "ntm-gunfeel-guard.properties";
    public static final GuardSettings DEFAULTS = new GuardSettings(Mode.OFF, 0.25, 0.25, 0.15, 1000);

    private static final String TEXT = """
            # NTM Reimagined Arms: how the server checks the hits its players' clients report.
            # Read by the server only and never sent to the players. Read again when changed.
            #
            # on: a false hit is refused and the server decides the rest of that bullet's way itself
            # watch: false hits are only counted; off: nothing is checked
            guard = off
            # how far off the bullet's way a reported hit may be, in blocks
            pathMargin = 0.25
            # how far past the body of the mob or player it hit, in blocks
            targetMargin = 0.25
            # how far past the head on the server a hit reported on the head may be, in blocks. Farther: the hit stays, and
            # the server says which part it is on
            headMargin = 0.15
            # a player with a slow connection sees the others where they were a moment ago, and hits them there: how long
            # ago at most, in milliseconds. Less: fewer hits on those already behind a corner, more hits lost by players
            # with a slow connection
            maxRewindMs = 1000
            """;

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("ntm-gunfeel");
    private static volatile GuardSettings now = DEFAULTS;
    private static long polled = Long.MIN_VALUE, stamp = Long.MIN_VALUE;
    private static boolean fixed;

    public boolean checks() {
        return mode != Mode.OFF;
    }

    public boolean refuses() {
        return mode == Mode.ON;
    }

    /** the settings as they are now; the file is looked at once a second at most */
    public static GuardSettings get() {
        long t = System.nanoTime();
        synchronized (GuardSettings.class) {
            if (!fixed && (polled == Long.MIN_VALUE || t - polled > 1_000_000_000L)) {
                polled = t;
                now = poll(GameDirs.get().config().resolve(FILE), now);
            }
        }
        return now;
    }

    /** these and not the file's (tests, stands); null: the file's again */
    public static synchronized void fix(GuardSettings settings) {
        fixed = settings != null;
        polled = stamp = Long.MIN_VALUE;
        now = settings != null ? settings : DEFAULTS;
    }

    // the file, written with the defaults when there is none
    static GuardSettings poll(Path file, GuardSettings was) {
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, TEXT);
            }
            long modified = Files.getLastModifiedTime(file).toMillis();
            if (modified == stamp) return was;
            stamp = modified;
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            }
            return of(p);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not read {}", FILE, e);
            return was;
        }
    }

    /** a value missing is its default; a guard set to a word that is none of these is on: a slip must not leave the server unguarded */
    static GuardSettings of(Properties p) {
        Mode mode = DEFAULTS.mode;
        String m = p.getProperty("guard");
        if (m != null) switch (m.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "on", "true" -> mode = Mode.ON;
            case "watch" -> mode = Mode.WATCH;
            case "off", "false" -> mode = Mode.OFF;
            default -> {
                mode = Mode.ON;
                LOGGER.warn("{}: guard = {} is none of on, watch, off: on", FILE, m.trim());
            }
        }
        return new GuardSettings(mode, number(p, "pathMargin", DEFAULTS.pathMargin, 0, 8),
                number(p, "targetMargin", DEFAULTS.targetMargin, 0, 8),
                number(p, "headMargin", DEFAULTS.headMargin, 0, 8), (int) number(p, "maxRewindMs", DEFAULTS.maxRewindMs, 0, 2000));
    }

    private static double number(Properties p, String key, double def, double min, double max) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            double d = Double.parseDouble(v.trim());
            if (d >= min && d <= max) return d;
        } catch (NumberFormatException e) {
            // said below
        }
        LOGGER.warn("{}: {} = {} is not a number from {} to {}: {}", FILE, key, v.trim(), min, max, def);
        return def;
    }
}
