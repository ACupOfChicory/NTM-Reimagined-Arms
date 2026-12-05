package acup.gunfeel.fire;

/**
 * Where NTM's fire's cubes are born: the spawning side of 26.2's FireCubeSim (its cubes' motion and frame behind it),
 * for core's emitters (FireMuzzleLook, FireAmbient) to give their cubes to.
 */
interface FireSpawn {
    /**
     * A new cube at a world point; false when there is no room. {@code floor}: the world height it bounces off;
     * {@code rise} its buoyancy (1 the demo's); {@code day} 0 in the dark (its light added to the frame) to 1 under the
     * noon sky (laid over the frame).
     */
    default boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day) {
        return spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, 0F);
    }

    /**
     * As above, {@code held} not 0: burning fuel in flight (the demo's kind 1), its colour held at age {@code |held|}
     * and its alpha full. Above 0 a render snapshot managed by the stream or Daybreaker: drawn this frame only;
     * below 0 a drop: it falls ({@code rise} its gravity, blocks a second²) and on the ground becomes a small tongue.
     */
    boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held);

    /** The cube spawned last drawn {@code size} cubes a side (FireCubes.code: a sixteenth to ten): a lump of size³ as one. */
    default void sized(float size) { }

    /** A stream's ordinary tongue, swept against the same blocks as its fuel drop. */
    default boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day) {
        return spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, 1F, day);
    }

    /** The same tongue on the fuel's distance clock (gas at 50 blocks/s runs 2.5 times faster). */
    boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale);

    /** The same tongue, its colour starting {@code from} (0..1) along its fuel's ramp, as long seen (FireMuzzleLook). */
    default boolean spawnTongueFrom(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float from) {
        return spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, 1F);
    }

    /**
     * As {@link #spawn}, a cube {@code age} seconds into its life already, where it would have moved by then: a fire
     * first seen already burning ({@code t} the fire's clock).
     */
    boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age,
            float t);

    /** How many of the cubes to be born are: fewer as the pool fills (1 with no pool to fill: the tests'). */
    default float density() {
        return 1F;
    }

    /** Fewer cubes born as a pool fills: {@code count} of {@code capacity}, from three quarters full to full. */
    static float density(int count, int capacity) {
        float fill = count / (float) capacity;
        return fill < 0.75F ? 1F : Math.max(0F, (1F - fill) * 4F);
    }

    /** {@link #sized} the cube just born ({@code born}), when it is not 1. */
    default void sized(boolean born, float s) {
        if (born && s != 1F) sized(s);
    }
}
