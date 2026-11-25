package acup.gunfeel.water;

/**
 * Client: where the water's effects go, the version's: a new bit of water into its particle engine, a ring on the
 * surface, and how many of n the player's particle setting lets through; the game's sounds and its own particles
 * (smoke, a block's crumbs), the bodies on the bottom pushed by a blast (WaterSplash).
 */
public interface WaterFxSink {
    /** a new bit put into the version's particles, or null: the budget of the tick or the cap on the living is spent */
    WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha);

    /** a ring on the surface (WaterRingGeometry.add) */
    void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv);

    /** n scaled by the player's particle setting (all, decreased: a half, minimal: a quarter), rounded; 0 for n <= 0 */
    int scaled(int n);

    /** the game's sounds the effects play */
    enum Sound {
        /** a fast splash (26.2: the player's high-speed splash) */
        SPLASH_HIGH,
        /** a small one (a fishing bobber's) */
        BOBBER,
        /** a plain splash */
        SPLASH,
        /** a bubble popping */
        POP,
        /** lava put out */
        EXTINGUISH,
        /** an explosion */
        EXPLODE
    }

    /** a sound at a point, heard here only */
    void sound(Sound sound, double x, double y, double z, float volume, float pitch);

    /** the game's smoke particle */
    void smoke(double x, double y, double z, double vx, double vy, double vz);

    /** a crumb of the block in cell (bx, by, bz) as the game's block particle */
    void crumb(int bx, int by, int bz, double x, double y, double z, double vx, double vy, double vz);

    /** a blast under water of this power (the demo's units) pushes the bullets lying on the bottom away */
    void push(double x, double y, double z, double power, boolean incendiary);
}
