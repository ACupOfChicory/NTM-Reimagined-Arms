package acup.gunfeel.fire;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.buffers.GpuBuffer;

import acup.gunfeel.ParticleStandHooks;
import net.minecraft.client.renderer.MappableRingBuffer;

/**
 * The cubes moved on the CPU ({@link FireCubes}: the demo's step) and written each frame into a ring of mapped buffers
 * (the GPU reads one while the next is written).
 */
/**
 * CpuCubes as it was in 26.2 before its motion went to core (fd26003), word for word but its name, its own BORN, and two
 * reads of the game's made fields the test sets: ParticleStandHooks.ON ({@link #stand}) and the client's level when no
 * motion was begun ({@link #level}) (CpuCubesSimSameTest's reference).
 */
final class OldCpuCubes implements FireCubeSim {
    static boolean stand;
    static net.minecraft.world.level.Level level;

    /** A cube within this many blocks of the eye fades out. */
    static final float NEAR = 0.35F;

    private final FireCubes cubes;
    private final int maxDark;
    private MappableRingBuffer ring;
    private boolean used;
    /** The frame's motion on {@link #WORKER} (begun at the frame's start), and whether this frame's is done or doing. */
    private volatile java.util.concurrent.Future<?> pending;
    private boolean stepped;
    private static volatile Thread worker;
    /** The cubes' own thread: the motion is plain arithmetic on their arrays (and the client's blocks, read only). */
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "NTM fire cubes");
        t.setDaemon(true);
        worker = t;
        return t;
    });

    static {
        FireCubes.standCount = ParticleStandHooks.ON;
    }

    OldCpuCubes(int capacity, int maxDark) {
        cubes = new FireCubes(capacity);
        this.maxDark = maxDark;
    }

    /** The stand's: the cubes themselves (where they are, of what ramp, held or free). */
    FireCubes cubes() {
        await();
        return cubes;
    }

    /** The stand's: cubes born by ramp. */
    static final long[] BORN = new long[8];

    @Override
    public boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
        await();
        if (!cubes.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, held)) return false;
        if (stand) BORN[ramp & 7]++;
        return true;
    }

    @Override
    public void sized(float size) {
        cubes.sized(size);
    }

    @Override
    public boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age,
            float t) {
        await();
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
        await();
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
        await();
        return cubes.killIn(x0, y0, z0, x1, y1, z1, ramp);
    }

    @Override
    public int killOver(it.unimi.dsi.fastutil.longs.LongSet blocks) {
        await();
        return cubes.killOver(blocks);
    }

    @Override
    public int count() {
        await();
        return cubes.count;
    }

    @Override
    public int capacity() {
        return cubes.capacity;
    }

    @Override
    public void begin(float dt, float t, net.minecraft.world.level.Level level, Runnable before) {
        begin(dt, t, level, before, null);
    }

    /** {@link #begin}, and {@code after} run there once the cubes have moved (the stream's: its spawns drawn unmoved). */
    public void begin(float dt, float t, net.minecraft.world.level.Level level, Runnable before, Runnable after) {
        await();
        stepped = true;
        if (cubes.count == 0 && before == null && after == null) return;
        cubes.obstacles = level == null ? null : walls((a, b) -> acup.gunfeel.PassableClip.clip(level, a, b));
        cubes.open = level == null ? null : air(level);
        pending = WORKER.submit(() -> {
            if (before != null) before.run();
            cubes.step(dt, t);
            if (after != null) after.run();
        });
    }

    // whether a block is air (a position of its own: each frame's on the one thread that steps)
    private static FireCubes.Open air(net.minecraft.world.level.Level level) {
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        return (x, y, z) -> level.getBlockState(p.set(x, y, z)).isAir();
    }

    @Override
    public void sync() {
        await();
    }

    // the motion begun on the worker done (its arrays this thread's again); its failure this thread's
    private void await() {
        var f = pending;
        // (the worker's own spawns: it is what is waited for)
        if (f == null || Thread.currentThread() == worker) return;
        pending = null;
        try {
            f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted waiting for the fire's cubes", e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException("the fire's cubes' motion failed", e.getCause());
        }
    }

    @Override
    public Batch frame(float dt, float t, double cx, double cy, double cz, float fx, float fy, float fz, boolean out) {
        // the anchor kept within 512 blocks of the camera (floats exact to a hundredth of a pixel there)
        if (Math.abs(cx - cubes.ax) > 512 || Math.abs(cy - cubes.ay) > 512 || Math.abs(cz - cubes.az) > 512)
            cubes.anchor(Math.floor(cx), Math.floor(cy), Math.floor(cz));
        await();
        if (!stepped) {
            var level = OldCpuCubes.level;
            cubes.obstacles = level == null ? null : walls((a, b) -> acup.gunfeel.PassableClip.clip(level, a, b));
            cubes.open = level == null ? null : air(level);
            cubes.step(dt, t);
        }
        stepped = false;
        if (!out || cubes.count == 0 && cubes.snaps == 0) return Batch.NONE;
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
            n = write(cubes, glow, dark, cx, cy, cz, fx, fy, fz, NEAR);
        }
        return new Batch(buffer, 0, (int) n, darkAt, (int) (n >>> 32));
    }

    /** The game's blocks met going from one point to the other (the client's level, the server's, a test's). */
    @FunctionalInterface
    interface Clip {
        net.minecraft.world.phys.BlockHitResult clip(net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to);
    }

    /** The game's blocks for the cubes ({@link FireCubes.Walls}): what {@code clip} meets, its face and point. */
    static FireCubes.Walls walls(Clip clip) {
        return (fx, fy, fz, tx, ty, tz, hit) -> hit(clip.clip(new net.minecraft.world.phys.Vec3(fx, fy, fz), new net.minecraft.world.phys.Vec3(tx, ty, tz)), hit);
    }

    /** {@link #walls}, keeping its last clip's own result (the block it met, for the server's lumps). */
    static final class Recorded implements FireCubes.Walls {
        private final Clip clip;
        net.minecraft.world.phys.BlockHitResult last;

        Recorded(Clip clip) {
            this.clip = clip;
        }

        @Override
        public boolean clip(double fx, double fy, double fz, double tx, double ty, double tz, FireCubes.Hit hit) {
            last = clip.clip(new net.minecraft.world.phys.Vec3(fx, fy, fz), new net.minecraft.world.phys.Vec3(tx, ty, tz));
            return hit(last, hit);
        }
    }

    // a clip's result into core's hit: true when it met a block
    private static boolean hit(net.minecraft.world.phys.BlockHitResult r, FireCubes.Hit hit) {
        if (r.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return false;
        var d = r.getDirection();
        var at = r.getLocation();
        hit.x = at.x;
        hit.y = at.y;
        hit.z = at.z;
        hit.stepX = d.getStepX();
        hit.stepY = d.getStepY();
        hit.stepZ = d.getStepZ();
        hit.inside = r.isInside();
        return true;
    }

    /**
     * {@link FireCubes#write} into two buffers (native order, from their positions, which stay): as many cubes as they
     * have room for. Returns its counts.
     */
    // the frame's ints straight into the buffers' memory (the one Memory in the game: inlined)
    private static final FireCubes.Memory MEMORY = MemoryUtil::memPutInt;

    static long write(FireCubes cubes, ByteBuffer glow, ByteBuffer dark, double cx, double cy, double cz, float fx, float fy, float fz, float near) {
        return cubes.write(MEMORY, MemoryUtil.memAddress(glow), glow.remaining() / STRIDE, MemoryUtil.memAddress(dark), dark.remaining() / STRIDE,
                cx, cy, cz, fx, fy, fz, near);
    }

    @Override
    public void clear() {
        await();
        stepped = false;
        cubes.clear();
    }
}
