package acup.gunfeel.fire;

import com.mojang.blaze3d.buffers.GpuBuffer;

/**
 * NTM's fire's cubes from where they are born to the frame's instance buffer: the motion is worked out behind this and
 * nowhere else. On the CPU now ({@link CpuCubes}); moved to the GPU it would be another implementation of this alone,
 * the emitters ({@link VoxelFire}) and the draw ({@link FireDraw}) left as they are (the owner 11-19: the CPU's until
 * he says otherwise).
 */
interface FireCubeSim {
    /**
     * A cube's instance in the buffer: its centre from the camera (3 floats), its colour (RGBA8: glowing cubes'
     * premultiplied by their alpha, their alpha times their day; black fire's with their alpha, laid over the frame).
     */
    int STRIDE = FireCubes.STRIDE;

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

    /** Cubes alive. */
    int count();

    /** The cubes risen off the ground of one of {@code blocks} gone (FireCubes.killOver); how many. */
    int killOver(it.unimi.dsi.fastutil.longs.LongSet blocks);

    /** The cubes of a ramp in the box gone (FireCubes.killIn: a lingering fire put out); how many. */
    int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp);

    /** The stand's: the burning fuel's own cubes alive (the stream's core, drops falling, lumps lying). */
    int[] fuel();

    /** Cubes at most. */
    int capacity();

    /**
     * The frame: {@code dt} seconds moved on ({@code t} the fire's clock, seconds) and, when {@code out}, the living
     * cubes into the instance buffer as the camera at {@code cx, cy, cz} looking along {@code fx, fy, fz} sees them.
     */
    /**
     * The frame's motion begun early, on another thread, while the world is drawn (dt, t as {@link #frame}'s; level the
     * blocks the stream's cubes meet; before run first there, on the same thread, as the burning ground's spawning): {@link #frame}
     * then only waits for it. Anything else asked meanwhile waits too.
     */
    default void begin(float dt, float t, net.minecraft.world.level.Level level, Runnable before) {
    }

    /** What {@link #begin} began done. */
    default void sync() {
    }

    Batch frame(float dt, float t, double cx, double cy, double cz, float fx, float fy, float fz, boolean out);

    void clear();

    /** The frame's instances: glowing ones from {@code glowAt} (bytes), black fire's from {@code darkAt}. */
    record Batch(GpuBuffer buffer, long glowAt, int glow, long darkAt, int dark) {
        static final Batch NONE = new Batch(null, 0, 0, 0, 0);

        int total() {
            return glow + dark;
        }
    }
}
