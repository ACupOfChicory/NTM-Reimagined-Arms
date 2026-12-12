package acup.gunfeel.fire;

//? if >=26 {
import com.mojang.blaze3d.buffers.GpuBuffer;
//?}

/**
 * NTM's fire's cubes from where they are born to the frame's instance buffer: the motion is worked out behind this and
 * nowhere else. On the CPU now ({@link CpuCubes}); moved to the GPU it would be another implementation of this alone,
 * the emitters ({@link VoxelFire}) and the draw ({@link FireDraw}) left as they are (the owner 11-19: the CPU's until
 * he says otherwise).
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
    int killOver(it.unimi.dsi.fastutil.longs.LongSet blocks);

    /** The cubes of a ramp in the box gone (FireCubes.killIn: a lingering fire put out); how many. */
    int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp);

    /** The stand's: the burning fuel's own cubes alive (the stream's core, drops falling, lumps lying). */
    int[] fuel();

    /** Cubes at most. */
    int capacity();

    @Override
    default float density() {
        return FireSpawn.density(count(), capacity());
    }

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
    // 1.21.1: the buffer is a GL buffer's name (CubeBuffer), 0 none
    //? if >=26 {
    record Batch(GpuBuffer buffer, long glowAt, int glow, long darkAt, int dark) {
        static final Batch NONE = new Batch(null, 0, 0, 0, 0);
    //?} else {
    /*record Batch(int buffer, long glowAt, int glow, long darkAt, int dark) {
        static final Batch NONE = new Batch(0, 0, 0, 0, 0);
    *///?}

        int total() {
            return glow + dark;
        }
    }
}
