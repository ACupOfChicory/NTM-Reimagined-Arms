package acup.gunfeel.fire;

import java.nio.ByteBuffer;
import java.util.function.Supplier;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

/**
 * The cubes moved on the CPU (core's {@link CpuCubesSim}: {@link FireCubes}, on its own thread) and written each frame
 * into the card's buffer ({@link CubeBuffer}). Here the game's: the buffer, its blocks for the cubes, the client's level.
 */
final class CpuCubes implements FireCubeSim {
    /** A cube within this many blocks of the eye fades out. */
    static final float NEAR = 0.35F;

    private final CpuCubesSim sim;
    private final int maxDark;
    private CubeBuffer buffer;

    // the game's blocks for the cubes in a level (null none)
    private static final CpuCubesSim.Ground GROUND = (cubes, at) -> {
        FireWorld world = at == null ? null : FireWorld.of((World) at);
        cubes.obstacles = world == null ? null : world.walls();
        cubes.open = world == null ? null : world::air;
    };
    // the client's level, read when no motion was begun
    private static final Supplier<Object> HERE = () -> Minecraft.getMinecraft().theWorld;

    CpuCubes(int capacity, int maxDark) {
        sim = new CpuCubesSim(capacity, false);
        this.maxDark = maxDark;
    }

    /** The cubes themselves (the view's cone is told them). */
    FireCubes cubes() {
        return sim.cubes();
    }

    @Override
    public boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
        return sim.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, held);
    }

    @Override
    public void sized(float size) {
        sim.sized(size);
    }

    @Override
    public boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age,
            float t) {
        return sim.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, age, t);
    }

    @Override
    public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day) {
        return sim.spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day);
    }

    @Override
    public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale) {
        return sim.spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, timeScale);
    }

    @Override
    public boolean spawnTongueFrom(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float from) {
        return sim.spawnTongueFrom(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, from);
    }

    @Override
    public int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp) {
        return sim.killIn(x0, y0, z0, x1, y1, z1, ramp);
    }

    @Override
    public int killOver(LongSet blocks) {
        return sim.killOver(blocks);
    }

    @Override
    public int count() {
        return sim.count();
    }

    @Override
    public int capacity() {
        return sim.capacity();
    }

    @Override
    public void begin(float dt, float t, World level, Runnable before, Runnable after) {
        sim.begin(dt, t, level, before, after, GROUND);
    }

    @Override
    public void sync() {
        sim.sync();
    }

    @Override
    public Batch frame(float dt, float t, double cx, double cy, double cz, float fx, float fy, float fz, boolean out) {
        if (!sim.frame(dt, t, cx, cy, cz, out, GROUND, HERE)) return Batch.NONE;
        FireCubes cubes = sim.now();
        int darkAt = cubes.capacity * STRIDE;
        if (buffer == null) buffer = new CubeBuffer((cubes.capacity + maxDark) * STRIDE);
        ByteBuffer all = buffer.map();
        if (all == null) return Batch.NONE;
        long n = 0;
        int id;
        try {
            n = write(cubes, all, darkAt, maxDark, cx, cy, cz, fx, fy, fz, NEAR);
        } finally {
            id = buffer.unmap();
        }
        return id == 0 ? Batch.NONE : new Batch(id, 0, (int) n, darkAt, (int) (n >>> 32));
    }

    /**
     * {@link FireCubes#write} into one buffer (native order): the glowing cubes from its start, up to {@code darkAt}, the
     * black fire's from there, {@code darkRoom} at most. Returns its counts. Core's addresses are the buffer's bytes.
     */
    static long write(FireCubes cubes, ByteBuffer all, int darkAt, int darkRoom, double cx, double cy, double cz, float fx, float fy, float fz, float near) {
        return cubes.write((at, v) -> all.putInt((int) at, v), 0, darkAt / STRIDE, darkAt, darkRoom, cx, cy, cz, fx, fy, fz, near);
    }

    @Override
    public void clear() {
        sim.clear();
    }
}
