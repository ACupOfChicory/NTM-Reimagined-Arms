package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

// What the surface's reads allocate per call, on real water block states: a still pool and a flowing slope.
class WaterSurfaceAllocTest {
    @BeforeAll
    static void bootstrapOnce() throws Exception {
        bootstrap();
    }

    static void bootstrap() throws Exception {
        // Bootstrap needs a production flag and an empty mod list in the unit JVM (as BulletBlocks26Test).
        Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        Class<?> loaderClass = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field currentField = loaderClass.getDeclaredField("current");
        currentField.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) currentField.get(null);
        Object previous = current.get();
        Object loader = unsafe.allocateInstance(loaderClass);
        Field production = loaderClass.getDeclaredField("production");
        production.setAccessible(true);
        production.setBoolean(loader, true);
        Field modList = loaderClass.getDeclaredField("loadingModList");
        modList.setAccessible(true);
        modList.set(loader, net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.List.of(), Map.of()));
        current.set(loader);
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        } finally {
            current.set(previous);
        }
    }

    // A box of blocks read without allocating: sources 60..63 under a surface layer at 64, air above and outside.
    static final class World implements BlockGetter {
        static final int R = 24, Y0 = 56, H = 16, S = 2 * R + 1;
        final BlockState[] blocks = new BlockState[S * S * H];

        World(boolean slope) {
            BlockState air = Blocks.AIR.defaultBlockState(), source = Blocks.WATER.defaultBlockState();
            java.util.Arrays.fill(blocks, air);
            for (int x = -R; x <= R; x++)
                for (int z = -R; z <= R; z++) {
                    for (int y = 60; y < 64; y++) set(x, y, z, source);
                    // the slope: flowing water whose level falls along x, 1..7
                    set(x, 64, z, slope ? source.setValue(LiquidBlock.LEVEL, 1 + Math.floorMod(x, 7)) : source);
                }
        }

        void set(int x, int y, int z, BlockState s) {
            blocks[((y - Y0) * S + z + R) * S + x + R] = s;
        }

        @Override public BlockState getBlockState(BlockPos p) {
            int x = p.getX() + R, y = p.getY() - Y0, z = p.getZ() + R;
            if (x < 0 || z < 0 || y < 0 || x >= S || z >= S || y >= H) return Blocks.AIR.defaultBlockState();
            return blocks[(y * S + z) * S + x];
        }

        @Override public FluidState getFluidState(BlockPos p) {
            return getBlockState(p).getFluidState();
        }

        @Override public @Nullable BlockEntity getBlockEntity(BlockPos p) {
            return null;
        }

        @Override public int getHeight() {
            return 384;
        }

        @Override public int getMinY() {
            return -64;
        }
    }

    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
    static volatile Object sink;

    // bytes a call, the least of five windows (a GC or a JIT compile in one window does not count)
    static double perCall(int n, Runnable call) {
        for (int i = 0; i < 20_000; i++) call.run();
        long tid = Thread.currentThread().threadId();
        double least = Double.MAX_VALUE;
        for (int w = 0; w < 5; w++) {
            long a = THREADS.getThreadAllocatedBytes(tid);
            for (int i = 0; i < n; i++) call.run();
            least = Math.min(least, (THREADS.getThreadAllocatedBytes(tid) - a) / (double) n);
        }
        return least;
    }

    @Test void bytesPerCall() {
        World pool = new World(false), slope = new World(true);
        double[][] allow = new double[625][];
        StringBuilder out = new StringBuilder();
        out.append("top pool ").append(perCall(20_000, () -> sink = WaterSurface.top(pool, 3, 4, 64.5, 2))).append('\n');
        out.append("top slope ").append(perCall(20_000, () -> sink = WaterSurface.top(slope, 3, 4, 64.5, 2))).append('\n');
        out.append("top air ").append(perCall(20_000, () -> sink = WaterSurface.top(pool, 100, 4, 64.5, 2))).append('\n');
        out.append("at pool ").append(perCall(20_000, () -> sink = WaterSurface.at(pool, 3.3, 64.9, 4.6, false))).append('\n');
        out.append("at slope ").append(perCall(20_000, () -> sink = WaterSurface.at(slope, 3.3, 64.9, 4.6, false))).append('\n');
        out.append("at slope depth ").append(perCall(20_000, () -> sink = WaterSurface.at(slope, 3.3, 64.9, 4.6, true))).append('\n');
        out.append("connected pool span 12 ").append(perCall(200, () -> sink = WaterSurface.connected(pool, 0, 0, 64.9, allow, 12))).append('\n');
        out.append("connected slope span 12 ").append(perCall(200, () -> sink = WaterSurface.connected(slope, 0, 0, 64.9, allow, 12))).append('\n');
        out.append("cells pool ").append(WaterSurface.connected(pool, 0, 0, 64.9, allow, 12)).append(" slope ").append(WaterSurface.connected(slope, 0, 0, 64.9, allow, 12)).append('\n');
        System.out.print(out);
        assertNotNull(WaterSurface.top(pool, 3, 4, 64.5, 2));
        // before WS-c: top 368 (pool) / 464 (slope) / 24 (air), at 368 / 408, connected 170 016 bytes a call
        assertTrue(perCall(20_000, () -> sink = WaterSurface.top(pool, 3, 4, 64.5, 2)) <= 56, out.toString());
        assertTrue(perCall(20_000, () -> sink = WaterSurface.top(slope, 3, 4, 64.5, 2)) <= 56, out.toString());
        assertEquals(0, perCall(20_000, () -> sink = WaterSurface.top(pool, 100, 4, 64.5, 2)), out.toString());
        assertTrue(perCall(200, () -> sink = WaterSurface.connected(pool, 0, 0, 64.9, allow, 12)) <= 625 * 56 + 1024, out.toString());
    }
}
