package acup.gunfeel.water;

/**
 * Client: where the water's effects go, the version's: a new bit of water into its particle engine, a ring on the
 * surface, and how many of n the player's particle setting lets through.
 */
public interface WaterFxSink {
    /** a new bit put into the version's particles, or null: the budget of the tick or the cap on the living is spent */
    WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha);

    /** a ring on the surface (WaterRingGeometry.add) */
    void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv);

    /** n scaled by the player's particle setting (all, decreased: a half, minimal: a quarter), rounded; 0 for n <= 0 */
    int scaled(int n);
}
