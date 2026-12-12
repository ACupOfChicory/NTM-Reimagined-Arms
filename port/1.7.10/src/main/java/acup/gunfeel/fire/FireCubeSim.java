package acup.gunfeel.fire;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.World;

/**
 * NTM's fire's cubes from where they are born to the frame's instance buffer: the motion is worked out behind this and
 * nowhere else. On the CPU ({@link CpuCubes}); moved to the GPU it would be another implementation of this alone,
 * the emitters ({@link VoxelFire}) and the draw ({@link FireDraw}) left as they are.
 */
interface FireCubeSim extends FireSpawn {
    /**
     * A cube's instance in the buffer: its centre from the camera (3 floats), its colour (RGBA8: glowing cubes'
     * premultiplied by their alpha, their alpha times their day; black fire's with their alpha, laid over the frame).
     */
    int STRIDE = FireCubes.STRIDE;

    /** Cubes alive. */
    int count();

    /** The cubes risen off the ground of one of {@code blocks} gone (FireCubes.killOver); how many. */
    int killOver(LongSet blocks);

    /** The cubes of a ramp in the box gone (FireCubes.killIn: a lingering fire put out); how many. */
    int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp);

    /** Cubes at most. */
    int capacity();

    @Override
    default float density() {
        return FireSpawn.density(count(), capacity());
    }

    /**
     * The frame's motion begun early, on another thread, while the world is drawn (dt, t as {@link #frame}'s; level the
     * blocks the stream's cubes meet; before run first there, as the burning ground's spawning, after once the cubes have
     * moved, as the stream: its cubes are drawn where they are born): {@link #frame} then only waits for it. Anything
     * else asked meanwhile waits too.
     */
    void begin(float dt, float t, World level, Runnable before, Runnable after);

    /** What {@link #begin} began done. */
    void sync();

    /**
     * The frame: {@code dt} seconds moved on ({@code t} the fire's clock, seconds) and, when {@code out}, the living
     * cubes into the instance buffer as the camera at {@code cx, cy, cz} looking along {@code fx, fy, fz} sees them.
     */
    Batch frame(float dt, float t, double cx, double cy, double cz, float fx, float fy, float fz, boolean out);

    void clear();

    /** The frame's instances, in a GL buffer (0 none): glowing ones from {@code glowAt} (bytes), black fire's from {@code darkAt}. */
    record Batch(int buffer, long glowAt, int glow, long darkAt, int dark) {
        static final Batch NONE = new Batch(0, 0, 0, 0, 0);

        int total() {
            return glow + dark;
        }
    }
}
