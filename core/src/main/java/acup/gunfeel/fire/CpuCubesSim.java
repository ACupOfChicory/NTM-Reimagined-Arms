package acup.gunfeel.fire;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

/**
 * The cubes moved on the CPU ({@link FireCubes}: the demo's step) on their own thread, a frame's motion begun at the
 * frame's start and waited for before the cubes are read or changed again. 26.2's CpuCubes writes them each frame into
 * a ring of mapped buffers (the GPU reads one while the next is written) and gives the game's blocks ({@link Ground}).
 */
final class CpuCubesSim {
    /** The stand's: cubes born by ramp. */
    static final long[] BORN = new long[8];

    private final FireCubes cubes;
    // the stand's counts kept (26.2: ParticleStandHooks.ON)
    private final boolean stand;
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

    /** The game's blocks for the cubes in a level (null none): their walls and air set on them (FireCubes.obstacles, open). */
    @FunctionalInterface
    interface Ground {
        void set(FireCubes cubes, @Nullable Object level);
    }

    CpuCubesSim(int capacity, boolean stand) {
        cubes = new FireCubes(capacity);
        this.stand = stand;
    }

    /** The stand's: the cubes themselves (where they are, of what ramp, held or free). */
    FireCubes cubes() {
        await();
        return cubes;
    }

    boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
        await();
        if (!cubes.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, held)) return false;
        if (stand) BORN[ramp & 7]++;
        return true;
    }

    void sized(float size) {
        cubes.sized(size);
    }

    boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age,
            float t) {
        await();
        return cubes.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, age, t);
    }

    boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day) {
        return spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, 1F);
    }

    boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale) {
        if (!spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, 1F, day, 0F)) return false;
        cubes.stream[cubes.count - 1] = true;
        cubes.timeScale[cubes.count - 1] = timeScale;
        return true;
    }

    boolean spawnTongueFrom(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float from) {
        if (from <= 0F) return spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, 1F);
        float whole = life / (1F - Math.min(from, 0.95F));
        if (!spawnTongue(x, y, z, vx, vy, vz, whole, floor, ramp, seed, day, 1F)) return false;
        cubes.age[cubes.count - 1] = whole - life;
        return true;
    }

    int[] fuel() {
        await();
        int[] n = new int[3];
        for (int i = 0; i < cubes.count; i++) {
            float h = cubes.held[i];
            if (h > 0F) n[0]++;
            else if (h < 0F) n[cubes.rise[i] == 0F ? 2 : 1]++;
        }
        return n;
    }

    int killIn(double x0, double y0, double z0, double x1, double y1, double z1, int ramp) {
        await();
        return cubes.killIn(x0, y0, z0, x1, y1, z1, ramp);
    }

    int killOver(it.unimi.dsi.fastutil.longs.LongSet blocks) {
        await();
        return cubes.killOver(blocks);
    }

    int count() {
        await();
        return cubes.count;
    }

    int capacity() {
        return cubes.capacity;
    }

    /**
     * The frame's motion begun on the cubes' thread, in the level (null none) whose blocks {@code ground} sets: {@code
     * before} run there first, {@code after} once the cubes have moved (the stream's: its spawns drawn unmoved).
     */
    void begin(float dt, float t, @Nullable Object level, @Nullable Runnable before, @Nullable Runnable after, Ground ground) {
        await();
        stepped = true;
        if (cubes.count == 0 && before == null && after == null) return;
        ground.set(cubes, level);
        pending = WORKER.submit(() -> {
            if (before != null) before.run();
            cubes.step(dt, t);
            if (after != null) after.run();
        });
    }

    void sync() {
        await();
    }

    /**
     * {@code part} run on the cubes' thread while {@code here} runs on this one (the frame's writing in two: the cubes'
     * thread idle then, its motion waited for); both done on return, the part's failure this thread's.
     */
    void alongside(Runnable part, Runnable here) {
        await();
        var f = WORKER.submit(part);
        try {
            here.run();
        } finally {
            try {
                f.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("interrupted waiting for the fire's cubes", e);
            } catch (java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException("the fire's cubes' writing failed", e.getCause());
            }
        }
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

    /**
     * The frame's cubes ready to be written, the camera at cx, cy, cz: the motion begun done, or (none begun) made here
     * in the level {@code here} gives (read only then); false when there is nothing to write ({@code out} false, or no
     * cube and no snap).
     */
    boolean frame(float dt, float t, double cx, double cy, double cz, boolean out, Ground ground, Supplier<@Nullable Object> here) {
        // the motion begun done first: the anchor moves every cube, which the cubes' thread may still be stepping
        await();
        // the anchor kept within 512 blocks of the camera (floats exact to a hundredth of a pixel there)
        if (Math.abs(cx - cubes.ax) > 512 || Math.abs(cy - cubes.ay) > 512 || Math.abs(cz - cubes.az) > 512)
            cubes.anchor(Math.floor(cx), Math.floor(cy), Math.floor(cz));
        if (!stepped) {
            ground.set(cubes, here.get());
            cubes.step(dt, t);
        }
        stepped = false;
        return !(!out || cubes.count == 0 && cubes.snaps == 0);
    }

    /** The cubes as they are now (the frame's writing: after {@link #frame}, on the frame's thread). */
    FireCubes now() {
        return cubes;
    }

    void clear() {
        await();
        stepped = false;
        cubes.clear();
    }
}
