package acup.gunfeel;

/**
 * NTM's gun keys (fire, aim, tertiary/inspect, reload) and the ammo menu: while it is open they count as let go, and one
 * held through it, or whose press took the menu's ammo, stays up until it is let go and pressed again. 1.7.10's keys are
 * read, not set (MixinGunKeysRadial), so what is held back is kept here.
 */
final class RadialKeys {
    static final int PRIMARY = 0, SECONDARY = 1, TERTIARY = 2, RELOAD = 3, KEYS = 4;

    private final boolean[] muted = new boolean[KEYS];

    /** what NTM is told of the key, which is {@code down} now */
    boolean pressed(int key, boolean down, boolean open) {
        if (!down) muted[key] = false;
        else if (open) muted[key] = true;
        return down && !muted[key];
    }

    /** up until it is pressed again */
    void mute(int key) {
        muted[key] = true;
    }
}
