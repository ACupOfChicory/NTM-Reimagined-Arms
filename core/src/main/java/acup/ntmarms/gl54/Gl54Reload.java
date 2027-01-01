package acup.ntmarms.gl54;

import java.util.List;

// How the GL-54 is reloaded, as the hands and the parts go: the keys of each moving part (the version hands them to NTM's
// animation buses), when a magazine and a grenade in it are seen and when each sound comes (Gl54Casing.cues). The gun stays as low as it is
// held and is laid on its right side, its muzzle where it was: so the magazine, behind the grip, comes up into the picture. How long a reload takes is Gl54Hud's: the keys fill those times and do not set them.
public final class Gl54Reload {
    /** How a value comes to a key; the names are those of NTM's {@code BusAnimationKeyframe.IType}. */
    public enum Ease { LINEAR, SIN_UP, SIN_DOWN, SIN_FULL }

    /** A key: the time from the animation's start in ms, how it is come to, the move (x left, y up, z ahead) and the turn (degrees). */
    public record Key(int at, Ease ease, double x, double y, double z, double rx, double ry, double rz) {
        /** The value along NTM's {@code Dimension} TX, TY, TZ, RX, RY, RZ. */
        public double axis(int i) {
            return switch (i) {
                case 0 -> x;
                case 1 -> y;
                case 2 -> z;
                case 3 -> rx;
                case 4 -> ry;
                default -> rz;
            };
        }
    }

    /** The keys of one part, named as the model's; "Gun" is the whole of it. */
    public record Track(String part, List<Key> keys) {
        public int end() {
            return keys.get(keys.size() - 1).at();
        }

        /** Whether the part moves along the axis at all. */
        public boolean moves(int axis) {
            for (Key k : keys) if (k.axis(axis) != 0) return true;
            return false;
        }
    }

    private static final int TICK = 50;
    // the animations' lengths: the magazine is swapped at the end of BEGIN, the gun can fire at the end of END (of
    // END_EMPTY, when it had to be cocked)
    public static final int BEGIN_MS = Gl54Hud.RELOAD_BEGIN * TICK, END_MS = Gl54Hud.RELOAD_END * TICK,
            END_EMPTY_MS = (Gl54Hud.RELOAD_END + Gl54Hud.RELOAD_EMPTY_POST) * TICK;

    // begin: the hand is on the magazine, it is pulled out, gone below the screen till AWAY_TO, home. The new one is the old
    // one's part come back, so between AWAY and AWAY_TO it changes unseen
    static final int GRAB = 400, OUT = 550, AWAY = 700, AWAY_TO = 850, UNDER = 1130, HOME = 1290;
    public static final int CHANGED = (AWAY + AWAY_TO) / 2;
    // the end of an empty gun: the handle is pulled, held, let go
    static final int PULL = 380, PULLED = 530, LET_GO = 590, SHUT = 660;
    // as far back as the shot drives them
    static final double STROKE = -0.72;

    // the ticks NTM's three sounds start at, the magazine out and in in BEGIN, the handle in END_EMPTY: each has its click some
    // way in (160 ms weapon.mag_remove, 220 mag_insert, 260 rifle_cock), and that is heard as the part goes or is home
    static final int SOUND_OUT = tick(GRAB - 160), SOUND_IN = tick(HOME - 220), SOUND_HANDLE = tick(SHUT - 260);

    private Gl54Reload() {
    }

    private static Key key(int at, Ease ease, double... v) {
        return new Key(at, ease, v[0], v[1], v[2], v.length > 3 ? v[3] : 0, v.length > 3 ? v[4] : 0, v.length > 3 ? v[5] : 0);
    }

    // the gun laid on its side a little ahead, for the magazine to be seen
    private static Key laid(int at, Ease ease, double dy, double drx, double drz) {
        return key(at, ease, 0.06, 0.98 + dy, 1.43, -6 + drx, -4, 52 + drz);
    }

    // half back from there: its left side with the handle is to the eye
    private static Key cocking(int at, Ease ease, double dz, double drx) {
        return key(at, ease, -0.14, 0.13, 0.23 + dz, -7 + drx, -5, 18);
    }

    // over; a tug as the magazine comes out; the gun sinks in the one hand left on it and comes back; a knock as the new one is home
    private static final Track TURN = new Track("Gun", List.of(key(0, Ease.LINEAR, 0, 0, 0), laid(390, Ease.SIN_FULL, 0, 0, 0),
            laid(OUT, Ease.SIN_FULL, -0.08, 1, 4), laid(830, Ease.SIN_FULL, -0.2, 3, -5), laid(UNDER, Ease.SIN_FULL, -0.02, 0, 0),
            laid(1270, Ease.SIN_FULL, 0, 0, 0), laid(1330, Ease.SIN_DOWN, 0.08, -1, -4), laid(BEGIN_MS, Ease.SIN_FULL, 0, 0, 0)));

    private static final List<Key> BROUGHT = List.of(key(UNDER, Ease.SIN_DOWN, 0, -1.2, 0), key(HOME, Ease.SIN_UP, 0, 0, 0),
            key(BEGIN_MS, Ease.LINEAR, 0, 0, 0));
    private static final Track SWAPPED = new Track("Magazine", with(List.of(key(0, Ease.LINEAR, 0, 0, 0), key(GRAB, Ease.LINEAR, 0, 0, 0),
            key(OUT, Ease.SIN_UP, 0, -1.2, 0), key(AWAY, Ease.LINEAR, 0.2, -3.4, -2), key(AWAY_TO, Ease.LINEAR, 0.2, -3.4, -2)), BROUGHT));
    // a gun with no magazine in it yet: the hand goes for the new one at once
    private static final Track FIRST = new Track("Magazine", with(List.of(key(0, Ease.LINEAR, 0.2, -3.4, -2),
            key(AWAY_TO, Ease.LINEAR, 0.2, -3.4, -2)), BROUGHT));

    private static final List<Track> BEGIN = List.of(TURN, SWAPPED), BEGIN_FIRST = List.of(TURN, FIRST);
    private static final List<Track> END = List.of(new Track("Gun", List.of(laid(0, Ease.LINEAR, 0, 0, 0), key(END_MS, Ease.SIN_FULL, 0, 0, 0))));
    private static final List<Key> HANDLE = List.of(key(0, Ease.LINEAR, 0, 0, 0), key(PULL, Ease.LINEAR, 0, 0, 0),
            key(PULLED, Ease.SIN_FULL, 0, 0, STROKE), key(LET_GO, Ease.LINEAR, 0, 0, STROKE), key(SHUT, Ease.SIN_UP, 0, 0, 0));
    private static final List<Track> END_EMPTY = List.of(new Track("Gun", List.of(laid(0, Ease.LINEAR, 0, 0, 0),
            cocking(300, Ease.SIN_FULL, 0, 0), cocking(PULL, Ease.LINEAR, 0, 0), cocking(PULLED, Ease.SIN_FULL, -0.12, -1),
            cocking(600, Ease.LINEAR, -0.12, -1), cocking(680, Ease.SIN_UP, 0, 0), cocking(760, Ease.LINEAR, 0, 0),
            key(END_EMPTY_MS, Ease.SIN_FULL, 0, 0, 0))), new Track("ChargingHandle", HANDLE), new Track("BoltCarrier", HANDLE));

    private static List<Key> with(List<Key> a, List<Key> b) {
        var out = new java.util.ArrayList<>(a);
        out.addAll(b);
        return List.copyOf(out);
    }

    /** Till the swap: the old magazine out and the new one in, or only the new one in when there is none. */
    public static List<Track> begin(boolean inserted) {
        return inserted ? BEGIN : BEGIN_FIRST;
    }

    /** From the swap on, also when the worn gun jams there: down again, an empty gun is cocked first. */
    public static List<Track> end(boolean wasEmpty) {
        return wasEmpty ? END_EMPTY : END;
    }

    /** Is a magazine seen: the one in the gun, and all through a reload the one in the hand (the gun's data has it only at the swap). */
    public static boolean magazineShown(boolean inserted, boolean begin, boolean end) {
        return inserted || begin || end;
    }

    /** The key of the grenade seen at the open top of the magazine out of the gun, null = none: the old one's first left, then the new one's. */
    public static String grenadeShown(boolean begin, float millis, GunMag gun, List<String> next) {
        if (!begin || millis < GRAB || millis >= HOME) return null;
        List<String> in = millis < CHANGED ? gun.mag() : next;
        return in.isEmpty() ? null : in.get(0);
    }

    private static int tick(int millis) {
        return Math.round(millis / (float) TICK);
    }
}
