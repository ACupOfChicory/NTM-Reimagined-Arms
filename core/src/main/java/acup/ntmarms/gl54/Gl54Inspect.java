package acup.ntmarms.gl54;

import java.util.List;

import acup.ntmarms.gl54.Gl54Reload.Ease;
import acup.ntmarms.gl54.Gl54Reload.Key;
import acup.ntmarms.gl54.Gl54Reload.Track;

// How the GL-54 is looked over: its right side with the bolt in the window, then the left one; the magazine is drawn and turned up to
// the eyes for the grenade on top to be seen, put back, and the handle is worked. Begins and ends as the gun is held. The
// hands' ways are the gun's settings' (armLeftPath, armRightPath), made with these keys: a change here has to go there too.
public final class Gl54Inspect {
    public static final int MS = 3980, TICKS = (MS + 49) / 50;
    // the magazine is out of the gun between these, and the grenades in it are seen
    static final int OUT = 1690, HOME = 2840;
    // the handle is home
    static final int SHUT = 3590;
    // NTM's sounds begin so much before their clicks (Gl54Reload): as the magazine goes, is home, and the handle is
    static final int SOUND_OUT = tick(OUT + 30 - 160), SOUND_IN = tick(HOME - 220), SOUND_HANDLE = tick(SHUT - 260);

    private Gl54Inspect() {
    }

    private static Key key(int at, Ease ease, double x, double y, double z, double rx, double ry, double rz) {
        return new Key(at, ease, x, y, z, rx, ry, rz);
    }

    private static final Track GUN = new Track("Gun", List.of(
            key(0, Ease.LINEAR, 0, 0, 0, 0, 0, 0), key(160, Ease.SIN_FULL, -0.12, -0.08, 0.08, -2, 3, 3),
            key(700, Ease.SIN_FULL, 2.54, 1.48, 0.22, 14, -37, -22), key(1020, Ease.SIN_FULL, 2.46, 1.41, 0.15, 13, -39, -24),
            key(1220, Ease.SIN_UP, 2.38, 0.94, 0.37, 5.5, -19, -18.5), key(1280, Ease.LINEAR, 2.34, 0.76, 0.47, 3.1, -8, -15.5),
            key(1320, Ease.LINEAR, 2.32, 0.705, 0.515, 2.45, 0, -13.2),
            key(1360, Ease.LINEAR, 2.32, 0.72, 0.525, 2.8, 8.5, -10.7),
            key(1400, Ease.LINEAR, 2.34, 0.815, 0.49, 4.4, 17.5, -8.3), key(1450, Ease.LINEAR, 2.38, 1.02, 0.39, 7.6, 29, -6),
            key(1510, Ease.LINEAR, 2.45, 1.395, 0.2, 13.3, 42, -4), key(1670, Ease.SIN_DOWN, 2.6, 2.15, -0.18, 25, 65, -3),
            key(1870, Ease.SIN_FULL, 2.64, 2.15, -0.21, 26, 64, -3), key(2180, Ease.SIN_FULL, 0.63, 1.73, -0.24, -11, 42, 16),
            key(2480, Ease.SIN_FULL, 0.66, 1.69, -0.25, -10, 43, 17), key(2700, Ease.SIN_FULL, 2.64, 2.15, -0.21, 26, 64, -3),
            key(2860, Ease.SIN_FULL, 2.67, 2.23, -0.16, 25, 64, -3), key(3180, Ease.SIN_FULL, 1.92, 1.4, -0.38, -11, 57, 9),
            key(3240, Ease.LINEAR, 1.92, 1.4, -0.38, -11, 57, 9), key(3430, Ease.SIN_FULL, 1.74, 1.32, -0.5, -12, 56, 8),
            key(3480, Ease.LINEAR, 1.74, 1.32, -0.5, -12, 56, 8), key(3570, Ease.SIN_FULL, 1.76, 1.23, -0.38, -11, 52, 7),
            key(3900, Ease.SIN_FULL, 0.025, -0.075, 0.02, 1.3, 0.6, -1.2), key(3980, Ease.SIN_FULL, 0, 0, 0, 0, 0, 0)));
    // straight down out of its well and straight up into it
    private static final Track MAGAZINE = new Track("Magazine", List.of(
            key(0, Ease.LINEAR, 0, 0, 0, 0, 0, 0), key(1690, Ease.LINEAR, 0, 0, 0, 0, 0, 0),
            key(1870, Ease.SIN_FULL, 0, -0.855, 0, 0, 0, 0), key(2180, Ease.SIN_FULL, 3.1, 1, 2.61, -19, 0, -48),
            key(2480, Ease.SIN_FULL, 3.11, 1.09, 2.54, -21, 1, -46), key(2720, Ease.SIN_FULL, 0, -0.855, 0, 0, 0, 0),
            key(2840, Ease.SIN_FULL, 0, 0, 0, 0, 0, 0)));
    private static final List<Key> WORKED = List.of(
            key(0, Ease.LINEAR, 0, 0, 0, 0, 0, 0), key(3240, Ease.LINEAR, 0, 0, 0, 0, 0, 0),
            key(3420, Ease.SIN_FULL, 0, 0, -0.72, 0, 0, 0), key(3470, Ease.LINEAR, 0, 0, -0.72, 0, 0, 0),
            key(3590, Ease.SIN_FULL, 0, 0, 0, 0, 0, 0));
    private static final List<Track> TRACKS = List.of(GUN, MAGAZINE, new Track("ChargingHandle", WORKED), new Track("BoltCarrier", WORKED));

    public static List<Track> tracks() {
        return TRACKS;
    }

    /** The magazine is out of the gun and the grenades in it are seen. */
    public static boolean grenadesShown(float millis) {
        return millis >= OUT && millis < HOME;
    }

    /** What the animation asks for at this tick (Gl54Casing's cues): its three sounds. */
    public static int cues(int timer) {
        return timer == SOUND_OUT ? Gl54Casing.CUE_MAG_OUT : timer == SOUND_IN ? Gl54Casing.CUE_MAG_IN : timer == SOUND_HANDLE ? Gl54Casing.CUE_HANDLE : 0;
    }

    private static int tick(int millis) {
        return Math.round(millis / 50F);
    }
}
