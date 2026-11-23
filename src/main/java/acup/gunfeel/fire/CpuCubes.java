package acup.gunfeel.fire;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.mojang.blaze3d.buffers.GpuBuffer;

import acup.gunfeel.ParticleStandHooks;
import net.minecraft.client.renderer.MappableRingBuffer;

/**
 * The cubes moved on the CPU ({@link FireCubes}: the demo's step) and written each frame into a ring of mapped buffers
 * (the GPU reads one while the next is written).
 */
final class CpuCubes implements FireCubeSim {
    /** A cube within this many blocks of the eye fades out. */
    static final float NEAR = 0.35F;

    private final FireCubes cubes;
    private final int maxDark;
    private MappableRingBuffer ring;
    private boolean used;

    CpuCubes(int capacity, int maxDark) {
        cubes = new FireCubes(capacity);
        this.maxDark = maxDark;
    }

    /** The stand's: the cubes themselves (where they are, of what ramp, held or free). */
    FireCubes cubes() {
        return cubes;
    }

    /** The stand's: cubes born by ramp. */
    static final long[] BORN = new long[8];

    @Override
    public boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
        if (!cubes.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, held)) return false;
        if (ParticleStandHooks.ON) BORN[ramp & 7]++;
        return true;
    }

    @Override
    public boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age,
            float t) {
        return cubes.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, age, t);
    }

    @Override
    public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day) {
        return spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, 1F);
    }

    @Override
    public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale) {
        if (!spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, 1F, day, 0F)) return false;
        cubes.stream[cubes.count - 1] = true;
        cubes.timeScale[cubes.count - 1] = timeScale;
        return true;
    }

    @Override
    public boolean spawnTongueFrom(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float from) {
        if (from <= 0F) return spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, 1F);
        float whole = life / (1F - Math.min(from, 0.95F));
        if (!spawnTongue(x, y, z, vx, vy, vz, whole, floor, ramp, seed, day, 1F)) return false;
        cubes.age[cubes.count - 1] = whole - life;
        return true;
    }

    @Override
    public int[] fuel() {
        int[] n = new int[3];
        for (int i = 0; i < cubes.count; i++) {
            float h = cubes.held[i];
            if (h > 0F) n[0]++;
            else if (h < 0F) n[cubes.rise[i] == 0F ? 2 : 1]++;
        }
        return n;
    }

    @Override
    public int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp) {
        return cubes.killIn(x0, y0, z0, x1, y1, z1, ramp);
    }

    @Override
    public int killOver(it.unimi.dsi.fastutil.longs.LongSet blocks) {
        return cubes.killOver(blocks);
    }

    @Override
    public int count() {
        return cubes.count;
    }

    @Override
    public int capacity() {
        return cubes.capacity;
    }

    @Override
    public Batch frame(float dt, float t, double cx, double cy, double cz, float fx, float fy, float fz, boolean out) {
        // the anchor kept within 512 blocks of the camera (floats exact to a hundredth of a pixel there)
        if (Math.abs(cx - cubes.ax) > 512 || Math.abs(cy - cubes.ay) > 512 || Math.abs(cz - cubes.az) > 512)
            cubes.anchor(Math.floor(cx), Math.floor(cy), Math.floor(cz));
        var level = net.minecraft.client.Minecraft.getInstance().level;
        cubes.obstacles = level == null ? null : (a, b) -> acup.gunfeel.PassableClip.clip(level, a, b);
        cubes.step(dt, t);
        if (!out || cubes.count == 0) return Batch.NONE;
        int darkAt = cubes.capacity * STRIDE;
        if (ring == null) ring = new MappableRingBuffer(() -> "NTM fire cubes", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, (cubes.capacity + maxDark) * STRIDE);
        // the last frame's buffer left to the GPU
        if (used) ring.rotate();
        used = true;
        GpuBuffer buffer = ring.currentBuffer();
        long n;
        try (var mapped = buffer.map(false, true)) {
            ByteBuffer all = mapped.data().order(ByteOrder.nativeOrder());
            ByteBuffer glow = all.duplicate().order(ByteOrder.nativeOrder()).position(0).limit(darkAt);
            ByteBuffer dark = all.duplicate().order(ByteOrder.nativeOrder()).position(darkAt).limit(all.capacity());
            n = cubes.write(glow, dark, cx, cy, cz, fx, fy, fz, NEAR);
        }
        return new Batch(buffer, 0, (int) n, darkAt, (int) (n >>> 32));
    }

    @Override
    public void clear() {
        cubes.clear();
    }
}
