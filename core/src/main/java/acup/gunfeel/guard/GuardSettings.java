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
 */
public record GuardSettings(Mode mode, double pathMargin) {
    public enum Mode {
        OFF, WATCH, ON
    }

    public static final String FILE = "ntm-gunfeel-guard.properties";
    public static final GuardSettings DEFAULTS = new GuardSettings(Mode.ON, 0.25);

    private static final String TEXT = """
            # NTM Reimagined Arms: how the server checks the hits its players' clients report.
            # Read by the server only and never sent to the players. Read again when changed.
            #
            # on: a false hit is refused and the server decides the rest of that bullet's way itself
            # watch: false hits are only counted; off: nothing is checked
            guard = on
            # how far off the bullet's way a reported hit may be, in blocks
            pathMargin = 0.25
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

    /** a value missing or wrong is its default: a slip in the file must not leave the server unguarded */
    static GuardSettings of(Properties p) {
        Mode mode = DEFAULTS.mode;
        String m = p.getProperty("guard");
        if (m != null) switch (m.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "on", "true" -> mode = Mode.ON;
            case "watch" -> mode = Mode.WATCH;
            case "off", "false" -> mode = Mode.OFF;
            default -> LOGGER.warn("{}: guard = {} is none of on, watch, off: on", FILE, m.trim());
        }
        return new GuardSettings(mode, number(p, "pathMargin", DEFAULTS.pathMargin, 0, 8));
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
