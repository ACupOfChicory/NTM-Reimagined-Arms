package acup.gunfeel.moreguns;

import java.util.List;
import java.util.Map;

import acup.gunfeel.gl54.Gl54Reload.Ease;
import acup.gunfeel.gl54.Gl54Reload.Key;
import acup.gunfeel.gl54.Gl54Reload.Track;

/**
 * How the parts of the Mandrake, the Self-Charger and the Nauseator go: the keys of each part, in the model's units (x left,
 * y up, z ahead) and degrees, "Gun" for the whole. The hands follow the parts (ntmgunfeel-guns.properties). The lengths are
 * those of the guns' own numbers, which are here too.
 */
public final class GunMoves {
    public static final String MANDRAKE = "gun_mandrake", SELF_CHARGER = "gun_selfcharger", NAUSEATOR = "gun_nauseator";
    /** the item: the name its balance goes by */
    public static final Map<String, String> NAMES = Map.of(MANDRAKE, "mandrake", SELF_CHARGER, "selfcharger", NAUSEATOR, "nauseator");

    private static final int TICK = 50;
    public static final int DRAW = 10;
    public static final int MANDRAKE_DELAY = 3, MANDRAKE_RELOAD = 70, MANDRAKE_JAM = 30;
    public static final int SELF_CHARGER_DELAY = 7, SELF_CHARGER_JAM = 30, INSPECT = 50;
    public static final int NAUSEATOR_DELAY = 10, NAUSEATOR_RELOAD = 50, NAUSEATOR_JAM = 30;
    /** a strike: how long the gun is busy with it, and the tick it lands at */
    public static final int BUTT = 18, BUTT_HIT = 7, STAB = 16, STAB_HIT = 6;
    /** the ticks the reloads' sounds come at */
    public static final int DRUM_OUT = 12, DRUM_IN = 36, BOLT_BACK = 52, BIOMASS_IN = 32;

    // the drum is out of sight between these, and is a new one after
    private static final int DRUM_AWAY = 1050, DRUM_BACK = 1280;
    private static final double BOLT = -0.95;
    /** the turns that leave the Nauseator's gear (five chambers) and the Self-Charger's reels as they were: a clip ends on one, or its end is a jump back */
    static final double GEAR_STEP = 72, REELS_STEP = 180;

    private GunMoves() {
    }

    private static Key at(int ms, Ease ease, double x, double y, double z, double rx, double ry, double rz) {
        return new Key(ms, ease, x, y, z, rx, ry, rz);
    }

    private static Key at(int ms, Ease ease, double x, double y, double z) {
        return at(ms, ease, x, y, z, 0, 0, 0);
    }

    private static Key rest(int ms) {
        return at(ms, Ease.SIN_FULL, 0, 0, 0);
    }

    private static final List<Track> DRAWN = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, -3.5, -1, 50, 0, 0), rest(DRAW * TICK))));

    private static Track kick(double back, double up, int ms) {
        return new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(ms / 4, Ease.SIN_DOWN, 0, 0, back, up, 0, 0), rest(ms)));
    }

    // ---------------------------------------------------------------- the Mandrake

    private static final List<Track> MANDRAKE_SHOT = List.of(kick(-0.22, -0.7, 140),
            new Track("Bolt", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(45, Ease.LINEAR, 0, 0, BOLT), at(120, Ease.LINEAR, 0, 0, 0))));

    // up and rolled to show the drum; the old one drops, the new one comes from below; the bolt by the right hand
    private static final List<Track> MANDRAKE_LOAD = List.of(
            new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(470, Ease.SIN_FULL, -0.3, 1.6, -0.3, -12, 0, -14), at(650, Ease.SIN_FULL, -0.3, 1.45, -0.3, -10, 0, -15),
                    at(DRUM_BACK, Ease.SIN_FULL, -0.3, 1.3, -0.3, -9, 0, -17), at(1750, Ease.SIN_FULL, -0.3, 1.5, -0.3, -12, 0, -14), at(1840, Ease.SIN_DOWN, -0.3, 1.68, -0.3, -13, 0, -14),
                    at(2100, Ease.SIN_FULL, -0.3, 1.5, -0.3, -11, 0, -12), at(2450, Ease.SIN_FULL, 0.1, 1.0, 0, -7, 3, 10), at(2780, Ease.SIN_FULL, 0.1, 1.0, -0.15, -8, 3, 11),
                    at(2940, Ease.SIN_DOWN, 0.1, 0.95, 0.1, -5, 3, 9), rest(MANDRAKE_RELOAD * TICK))),
            new Track("Magazine", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(580, Ease.LINEAR, 0, 0, 0), at(720, Ease.SIN_UP, 0, -0.8, 0.1, 6, 0, 0), at(DRUM_AWAY, Ease.SIN_UP, 0.6, -9, -1, 20, 0, 0),
                    at(DRUM_BACK, Ease.LINEAR, 0.6, -9, -1, 20, 0, 0), at(1670, Ease.SIN_DOWN, 0, -0.9, 0.1, 6, 0, 0), at(1820, Ease.SIN_FULL, 0, 0, 0))),
            new Track("Bolt", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(2540, Ease.LINEAR, 0, 0, 0), at(2750, Ease.SIN_FULL, 0, 0, BOLT), at(2840, Ease.LINEAR, 0, 0, BOLT), at(2900, Ease.SIN_UP, 0, 0, 0))));

    private static final List<Track> MANDRAKE_JAMMED = List.of(
            new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(400, Ease.SIN_FULL, 0.1, 1.0, 0, -7, 3, 10), at(1050, Ease.SIN_FULL, 0.1, 1.0, -0.15, -8, 3, 11), rest(MANDRAKE_JAM * TICK))),
            new Track("Bolt", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(520, Ease.LINEAR, 0, 0, 0), at(680, Ease.SIN_FULL, 0, 0, BOLT), at(740, Ease.SIN_UP, 0, 0, 0), at(860, Ease.LINEAR, 0, 0, 0),
                    at(1000, Ease.SIN_FULL, 0, 0, BOLT), at(1060, Ease.SIN_UP, 0, 0, 0))));

    // the butt goes ahead: the gun turns across the body, the barrel to the left shoulder
    private static final List<Track> MANDRAKE_BUTT = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(180, Ease.SIN_DOWN, -0.8, 0.6, -1.6, -18, 55, 8),
            at(350, Ease.SIN_UP, 0.6, 1.5, 4.4, -6, 152, 4), at(430, Ease.SIN_DOWN, 0.6, 1.4, 4.0, -6, 148, 4), rest(BUTT * TICK))));

    private static final List<Track> MANDRAKE_LOOK = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(450, Ease.SIN_FULL, -0.4, 1.4, -0.4, -10, 0, -38),
            at(1150, Ease.SIN_FULL, -0.4, 1.4, -0.4, -12, 0, -42), at(1650, Ease.SIN_FULL, 0.3, 1.2, -0.2, -8, 8, 28), at(2100, Ease.SIN_FULL, 0.3, 1.2, -0.2, -8, 8, 30), rest(INSPECT * TICK))));

    // ---------------------------------------------------------------- the Self-Charger

    private static final List<Track> CHARGER_SHOT = List.of(kick(-0.05, -0.15, 220),
            new Track("Reels", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(70, Ease.SIN_DOWN, 0, 0, -0.35, 0, 0, REELS_STEP / 2), at(230, Ease.SIN_FULL, 0, 0, 0, 0, 0, REELS_STEP))));

    private static final List<Track> CHARGER_STAB = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(170, Ease.SIN_DOWN, -0.2, 1.2, -1.9, 2, 4, 34),
            at(300, Ease.SIN_UP, 1.0, 1.4, 1.7, -4, 8, 36), at(400, Ease.LINEAR, 1.0, 1.35, 1.5, -4, 8, 36), rest(STAB * TICK))));

    private static final List<Track> CHARGER_LOOK = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(450, Ease.SIN_FULL, -0.4, 1.3, -0.4, -10, 0, -36),
            at(1100, Ease.SIN_FULL, -0.4, 1.3, -0.4, -12, 0, -40), at(1650, Ease.SIN_FULL, 0.3, 1.2, -0.2, -8, 8, 28), at(2100, Ease.SIN_FULL, 0.3, 1.2, -0.2, -8, 8, 30), rest(INSPECT * TICK))),
            new Track("Reels", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(600, Ease.LINEAR, 0, 0, 0), at(2000, Ease.SIN_FULL, 0, 0, 0, 0, 0, 720))));

    private static final List<Track> CHARGER_JAMMED = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(300, Ease.SIN_FULL, -0.2, 0.9, -0.2, -8, 0, -16),
            at(560, Ease.SIN_UP, -0.2, 0.55, -0.2, -5, 0, -16), at(680, Ease.SIN_DOWN, -0.2, 0.95, -0.2, -9, 0, -16), at(1050, Ease.SIN_FULL, -0.2, 0.9, -0.2, -8, 0, -16), rest(SELF_CHARGER_JAM * TICK))),
            new Track("Reels", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(700, Ease.LINEAR, 0, 0, 0), at(1300, Ease.SIN_FULL, 0, 0, 0, 0, 0, 360))));

    // ---------------------------------------------------------------- the Nauseator

    private static final List<Track> NAUSEATOR_SHOT = List.of(kick(-0.7, -3.5, 440),
            new Track("Gear", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(360, Ease.SIN_DOWN, 0, 0, 0, 0, 0, GEAR_STEP))));

    // the lump is brought from below by the left hand, held over the tank's mouth and let go into it
    private static final List<Track> NAUSEATOR_LOAD = List.of(
            new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(450, Ease.SIN_FULL, 0.6, -0.9, 0.6, 8, 4, -8), at(1500, Ease.SIN_FULL, 0.6, -1.0, 0.6, 9, 4, -8),
                    at(1640, Ease.SIN_DOWN, 0.6, -1.2, 0.6, 10, 4, -8), at(1900, Ease.SIN_FULL, 0.6, -0.95, 0.6, 8, 4, -8), rest(NAUSEATOR_RELOAD * TICK))),
            new Track("Ball", List.of(at(0, Ease.LINEAR, 4.5, -6, 0), at(600, Ease.LINEAR, 4.5, -6, 0), at(1050, Ease.SIN_DOWN, 1.5, 1.7, -2.9), at(1300, Ease.SIN_FULL, 0, 1.6, -3.12),
                    at(1420, Ease.LINEAR, 0, 1.55, -3.12), at(1580, Ease.SIN_UP, 0, -0.5, -3.12), at(NAUSEATOR_RELOAD * TICK, Ease.LINEAR, 0, -0.5, -3.12))),
            new Track("Gear", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(1650, Ease.LINEAR, 0, 0, 0), at(2350, Ease.SIN_FULL, 0, 0, 0, 0, 0, 2 * GEAR_STEP))));

    private static final List<Track> NAUSEATOR_LOOK = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(500, Ease.SIN_FULL, -0.2, 0.9, -0.3, -6, 0, -30),
            at(1200, Ease.SIN_FULL, -0.2, 0.9, -0.3, -8, 0, -34), at(1700, Ease.SIN_FULL, 0.3, 0.7, 0, -4, 8, 22), at(2100, Ease.SIN_FULL, 0.3, 0.7, 0, -4, 8, 24), rest(INSPECT * TICK))),
            new Track("Gear", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(700, Ease.LINEAR, 0, 0, 0), at(1900, Ease.SIN_FULL, 0, 0, 0, 0, 0, 360))));

    private static final List<Track> NAUSEATOR_JAMMED = List.of(new Track("Gun", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(350, Ease.SIN_FULL, 0, 0.4, 0, -4, 0, -12), at(600, Ease.SIN_UP, 0, 0.1, 0, 0, 0, -12),
            at(720, Ease.SIN_DOWN, 0, 0.45, 0, -5, 0, -12), rest(NAUSEATOR_JAM * TICK))),
            new Track("Gear", List.of(at(0, Ease.LINEAR, 0, 0, 0), at(500, Ease.LINEAR, 0, 0, 0), at(600, Ease.SIN_FULL, 0, 0, 0, 0, 0, 25), at(700, Ease.SIN_FULL, 0, 0, 0), at(1300, Ease.SIN_FULL, 0, 0, 0, 0, 0, 2 * GEAR_STEP))));

    /** the lump by itself is seen while the hand has it and as it falls: not in the gun at rest */
    public static boolean lumpShown(boolean reloading) {
        return reloading;
    }

    /** the mod's items whose items/*.json is a gun's model */
    public static boolean drawnAsGun(String id) {
        return id.equals("ntmgunfeel:gun_gl54") || id.startsWith("ntmgunfeel:") && NAMES.containsKey(id.substring(11));
    }

    /** the clip of {@code gun} for NTM's animation of that name; ALT_CYCLE is the strike; null: it has none */
    public static List<Track> clip(String gun, String animation) {
        if (animation.equals("EQUIP")) return DRAWN;
        return switch (gun) {
            case MANDRAKE -> switch (animation) {
                case "CYCLE" -> MANDRAKE_SHOT;
                case "RELOAD" -> MANDRAKE_LOAD;
                case "JAMMED" -> MANDRAKE_JAMMED;
                case "ALT_CYCLE" -> MANDRAKE_BUTT;
                case "INSPECT" -> MANDRAKE_LOOK;
                default -> null;
            };
            case SELF_CHARGER -> switch (animation) {
                case "CYCLE" -> CHARGER_SHOT;
                case "JAMMED" -> CHARGER_JAMMED;
                case "ALT_CYCLE" -> CHARGER_STAB;
                case "INSPECT" -> CHARGER_LOOK;
                default -> null;
            };
            case NAUSEATOR -> switch (animation) {
                case "CYCLE" -> NAUSEATOR_SHOT;
                case "RELOAD" -> NAUSEATOR_LOAD;
                case "JAMMED" -> NAUSEATOR_JAMMED;
                case "INSPECT" -> NAUSEATOR_LOOK;
                default -> null;
            };
            default -> null;
        };
    }

    /** the point a part turns about, in the model: the barrel's axis for the reels and the gear, the grip for the whole */
    public static double[] pivot(String part) {
        return switch (part) {
            case "Reels" -> new double[] {0, 1.34, 0};
            case "Gear" -> new double[] {0, 1.39, 0};
            case "Magazine" -> new double[] {0, 0.6, 1.1};
            default -> new double[] {0, 0, 0};
        };
    }
}
