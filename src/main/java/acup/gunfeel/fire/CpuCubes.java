package acup.gunfeel.fire;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.lwjgl.system.MemoryUtil;

//? if >=26 {
import com.mojang.blaze3d.buffers.GpuBuffer;
//?}

import acup.gunfeel.ParticleStandHooks;
//? if >=26 {
import net.minecraft.client.renderer.MappableRingBuffer;
//?}

/**
 * The cubes moved on the CPU (core's {@link CpuCubesSim}: {@link FireCubes}, the demo's step, on its own thread) and
 * written each frame into a ring of mapped buffers (the GPU reads one while the next is written). Here the game's: the
 * buffers, its blocks for the cubes, the client's level.
 */
final class CpuCubes implements FireCubeSim {
    /** A cube within this many blocks of the eye fades out. */
    static final float NEAR = 0.35F;

    private final CpuCubesSim sim;
    private final int maxDark;
    // 1.21.1: one GL buffer of its own, mapped with its contents invalidated (CubeBuffer)
    //? if >=26 {
    private MappableRingBuffer ring;
    //?} else {
    /*private CubeBuffer ring;
    *///?}
    private boolean used;

    static {
        FireCubes.standCount = ParticleStandHooks.ON;
    }

    /** The stand's: cubes born by ramp (core's). */
    static final long[] BORN = CpuCubesSim.BORN;

    // the game's blocks for the cubes in a level (null none)
    static final CpuCubesSim.Ground GROUND = (cubes, at) -> {
        var level = (net.minecraft.world.level.Level) at;
        // (asked on the cubes' own thread)
        cubes.obstacles = level == null ? null : walls((a, b) -> acup.gunfeel.PassableClip.still(level, a, b));
        cubes.open = level == null ? null : air(level);
    };
    // the client's level, read when no motion was begun
    private static final java.util.function.Supplier<Object> HERE = () -> net.minecraft.client.Minecraft.getInstance().level;

    CpuCubes(int capacity, int maxDark) {
        sim = new CpuCubesSim(capacity, ParticleStandHooks.ON);
        this.maxDark = maxDark;
    }

    /** The stand's: the cubes themselves (where they are, of what ramp, held or free). */
    FireCubes cubes() {
        return sim.cubes();
    }

    /** Core's motion (the test's). */
    CpuCubesSim sim() {
        return sim;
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
    public int[] fuel() {
        return sim.fuel();
    }

    @Override
    public int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp) {
        return sim.killIn(x0, y0, z0, x1, y1, z1, ramp);
    }

    @Override
    public int killOver(it.unimi.dsi.fastutil.longs.LongSet blocks) {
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
    public void begin(float dt, float t, net.minecraft.world.level.Level level, Runnable before) {
        begin(dt, t, level, before, null);
    }

    /** {@link #begin}, and {@code after} run there once the cubes have moved (the stream's: its spawns drawn unmoved). */
    public void begin(float dt, float t, net.minecraft.world.level.Level level, Runnable before, Runnable after) {
        sim.begin(dt, t, level, before, after, GROUND);
    }

    // whether a block is air (a position of its own: each frame's on the one thread that steps)
    private static FireCubes.Open air(net.minecraft.world.level.Level level) {
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        return (x, y, z) -> level.getBlockState(p.set(x, y, z)).isAir();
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
        //? if >=26 {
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
            n = split(cubes, glow, dark, cx, cy, cz, fx, fy, fz, NEAR);
        }
        //?} else {
        /*if (ring == null) ring = new CubeBuffer((cubes.capacity + maxDark) * STRIDE);
        used = true;
        int buffer;
        long n;
        ByteBuffer all = ring.map().order(ByteOrder.nativeOrder());
        try {
            ByteBuffer glow = all.duplicate().order(ByteOrder.nativeOrder()).position(0).limit(darkAt);
            ByteBuffer dark = all.duplicate().order(ByteOrder.nativeOrder()).position(darkAt).limit(all.capacity());
            n = split(cubes, glow, dark, cx, cy, cz, fx, fy, fz, NEAR);
        } finally {
            buffer = ring.unmap();
        }
        *///?}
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
    /** From this many cubes the frame's are written in two at once ({@link #split}). */
    static final int SPLIT_FROM = 4096;
    // the cubes' thread's half of the frame, written here first (its counts) and then copied on after this thread's
    private ByteBuffer half;
    private long halfN;

    /**
     * {@link #write}, the same bytes, from {@link #SPLIT_FROM} cubes in two at once: the first half of the cubes here,
     * straight into the buffers, the rest and the snapshots on the cubes' thread into a buffer of its own, then copied
     * on after the first half's, each kind cut to the room the first half left (as written in one).
     */
    long split(FireCubes cubes, ByteBuffer glow, ByteBuffer dark, double cx, double cy, double cz, float fx, float fy, float fz, float near) {
        if (cubes.count < SPLIT_FROM) return write(cubes, glow, dark, cx, cy, cz, fx, fy, fz, near);
        int glowRoom = glow.remaining() / STRIDE, darkRoom = dark.remaining() / STRIDE, k = cubes.count / 2;
        int bytes = (glowRoom + darkRoom) * STRIDE;
        if (half == null || half.capacity() < bytes) half = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
        long halfAt = MemoryUtil.memAddress(half, 0), halfDark = halfAt + (long) glowRoom * STRIDE;
        long glowAt = MemoryUtil.memAddress(glow), darkAt = MemoryUtil.memAddress(dark);
        long[] mine = new long[1];
        sim.alongside(() -> halfN = cubes.write(MEMORY, k, cubes.count, true, halfAt, glowRoom, halfDark, darkRoom, cx, cy, cz, fx, fy, fz, near),
                () -> mine[0] = cubes.write(MEMORY, 0, k, false, glowAt, glowRoom, darkAt, darkRoom, cx, cy, cz, fx, fy, fz, near));
        int g = (int) mine[0], d = (int) (mine[0] >>> 32);
        int g2 = Math.min((int) halfN, glowRoom - g), d2 = Math.min((int) (halfN >>> 32), darkRoom - d);
        MemoryUtil.memCopy(halfAt, glowAt + (long) g * STRIDE, (long) g2 * STRIDE);
        MemoryUtil.memCopy(halfDark, darkAt + (long) d * STRIDE, (long) d2 * STRIDE);
        return (long) (d + d2) << 32 | g + g2;
    }

    // the frame's ints straight into the buffers' memory (the one Memory in the game: inlined)
    private static final FireCubes.Memory MEMORY = MemoryUtil::memPutInt;

    static long write(FireCubes cubes, ByteBuffer glow, ByteBuffer dark, double cx, double cy, double cz, float fx, float fy, float fz, float near) {
        return cubes.write(MEMORY, MemoryUtil.memAddress(glow), glow.remaining() / STRIDE, MemoryUtil.memAddress(dark), dark.remaining() / STRIDE,
                cx, cy, cz, fx, fy, fz, near);
    }

    @Override
    public void clear() {
        sim.clear();
    }
}
