package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.util.SplittableRandom;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

// WaterSurface's column reads without their per-call cells (WS-c) against the code they came from (WaterSurfaceOld):
// on random boxes of water, lava, stone, glass and air, the same corners, the same Info and the same connected surface,
// bit for bit.
class WaterSurfaceSameTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        WaterSurfaceAllocTest.bootstrap();
    }

    // A box 11 x 11 x 7 at a far corner of the world, air round it; reads allocate nothing and keep no cell.
    static final class Box implements BlockGetter {
        static final int S = 11, H = 7;
        final int x0, y0, z0;
        final BlockState[] blocks = new BlockState[S * S * H];

        Box(SplittableRandom r) {
            x0 = r.nextInt(-29_000_000, 29_000_000);
            y0 = r.nextInt(-60, 300);
            z0 = r.nextInt(-29_000_000, 29_000_000);
            BlockState water = Blocks.WATER.defaultBlockState(), lava = Blocks.LAVA.defaultBlockState();
            BlockState[] solid = {Blocks.STONE.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.OAK_SLAB.defaultBlockState(),
                    Blocks.AIR.defaultBlockState()};
            int style = r.nextInt(3);
            // a still sea with a few changes, a ragged mix, or a staircase of flowing levels
            for (int y = 0; y < H; y++)
                for (int z = 0; z < S; z++)
                    for (int x = 0; x < S; x++) {
                        BlockState b;
                        double u = r.nextDouble();
                        if (style == 0) b = y < 4 ? (u < 0.9 ? water : u < 0.95 ? water.setValue(LiquidBlock.LEVEL, r.nextInt(1, 16)) : solid[r.nextInt(4)])
                                : y == 4 && u < 0.2 ? water.setValue(LiquidBlock.LEVEL, r.nextInt(16)) : Blocks.AIR.defaultBlockState();
                        else if (style == 1) b = u < 0.55 ? water.setValue(LiquidBlock.LEVEL, r.nextInt(16)) : u < 0.6 ? lava.setValue(LiquidBlock.LEVEL, r.nextInt(16))
                                : solid[r.nextInt(4)];
                        else b = y < 3 ? water : y == 3 ? water.setValue(LiquidBlock.LEVEL, Math.min(15, (x + z) / 2 + (u < 0.1 ? r.nextInt(8) : 0)))
                                : u < 0.1 ? water.setValue(LiquidBlock.LEVEL, 8 + r.nextInt(8)) : Blocks.AIR.defaultBlockState();
                        blocks[(y * S + z) * S + x] = b;
                    }
        }

        @Override public BlockState getBlockState(BlockPos p) {
            int x = p.getX() - x0, y = p.getY() - y0, z = p.getZ() - z0;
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

    static void sameCorners(double @Nullable [] a, double @Nullable [] b, String at) {
        if (a == null) { assertNull(b, at); return; }
        assertNotNull(b, at);
        assertEquals(a.length, b.length, at);
        for (int i = 0; i < a.length; i++) assertEquals(Double.doubleToRawLongBits(a[i]), Double.doubleToRawLongBits(b[i]), at + " [" + i + "]");
    }

    static void sameInfo(WaterSurfaceBase.@Nullable Info a, WaterSurfaceBase.@Nullable Info b, String at) {
        if (a == null) { assertNull(b, at); return; }
        assertNotNull(b, at);
        double[] x = {a.y(), a.fx(), a.fz(), a.depth()}, y = {b.y(), b.fx(), b.fz(), b.depth()};
        sameCorners(x, y, at);
        assertEquals(a.still(), b.still(), at);
    }

    static final double[][] ALLOW_OLD = new double[625][], ALLOW_NEW = new double[625][];

    @Test void sameReadsOnRandomBoxes() {
        int found = 0, infos = 0, cells = 0;
        for (long seed = 0; seed < 4_000; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            Box box = new Box(r);
            for (int k = 0; k < 40; k++) {
                int bx = box.x0 - 1 + r.nextInt(Box.S + 2), bz = box.z0 - 1 + r.nextInt(Box.S + 2);
                double y = box.y0 - 1 + r.nextDouble() * (Box.H + 2);
                int below = r.nextInt(4);
                String at = "seed " + seed + " k " + k;
                double[] a = WaterSurfaceOld.top(box, bx, bz, y, below), b = WaterSurface.top(box, bx, bz, y, below);
                sameCorners(a, b, at + " top");
                if (a != null) found++;
                double x = bx + r.nextDouble(), z = bz + r.nextDouble();
                boolean depth = r.nextBoolean();
                WaterSurfaceBase.Info i = WaterSurfaceOld.at(box, x, y, z, depth), j = WaterSurface.at(box, x, y, z, depth);
                sameInfo(i, j, at + " at " + depth);
                if (i != null) infos++;
                if (k % 8 == 0) {
                    int span = r.nextInt(7);
                    int n = WaterSurfaceConnectedOld26.connected(box, bx, bz, y, ALLOW_OLD, span);
                    assertEquals(n, WaterSurface.connected(box, bx, bz, y, ALLOW_NEW, span), at + " connected");
                    for (int c = 0; c < (2 * span + 1) * (2 * span + 1); c++) sameCorners(ALLOW_OLD[c], ALLOW_NEW[c], at + " allow " + c);
                    cells += n;
                }
            }
        }
        // the boxes do reach the surface often enough for the comparison to mean something
        assertTrue(found > 40_000 && infos > 40_000 && cells > 20_000, found + " " + infos + " " + cells);
    }

    // A corner's mean on heights the game's water never gives (exactly 0.8, either side of it, -1 for a solid side): the
    // new average (core's, WaterSurfaceBase.average) against the old one, every self, a, b of the grid, over boxes so the diagonal cell varies too.
    @Test void sameCornerMeanOnEdgeHeights() throws ReflectiveOperationException {
        var fluid = net.minecraft.world.level.material.Fluid.class;
        var old = WaterSurfaceOld.class.getDeclaredMethod("average", BlockGetter.class, fluid, float.class, float.class, float.class,
                BlockPos.class);
        old.setAccessible(true);
        // the new average: core's over 26.2's cell heights
        WaterSurface.LevelHeights heights = new WaterSurface.LevelHeights();
        heights.type = net.minecraft.world.level.material.Fluids.WATER;
        float[] h = {-1F, 0F, 0.1F, 1F / 9, Math.nextDown(0.8F), 0.8F, Math.nextUp(0.8F), 8F / 9, Math.nextDown(1F), 1F};
        int checked = 0;
        for (long seed = 0; seed < 60; seed++) {
            Box box = new Box(new SplittableRandom(seed));
            BlockPos pos = new BlockPos(box.x0 + 5, box.y0 + 3, box.z0 + 5);
            for (int d = 0; d < 4; d++) {
                int dx = d % 2 == 0 ? -1 : 1, dz = d < 2 ? -1 : 1;
                for (float self : h) for (float a : h) for (float b : h) {
                    float x = (float) old.invoke(null, box, net.minecraft.world.level.material.Fluids.WATER, self, a, b, pos.offset(dx, 0, dz));
                    heights.level = box;
                    float y = WaterSurfaceBase.average(heights, self, a, b, pos.getX(), pos.getY(), pos.getZ(), dx, dz);
                    assertEquals(Float.floatToRawIntBits(x), Float.floatToRawIntBits(y), "seed " + seed + " " + self + " " + a + " " + b);
                    checked++;
                }
            }
        }
        assertEquals(60 * 4 * 1000, checked);
    }

    // connected over the old column reads, through the core's walk (that walk is compared with its old self in core)
    static final class WaterSurfaceConnectedOld26 {
        static int connected(BlockGetter level, int cx, int cz, double y, double[][] allow, int span) {
            return WaterSurfaceBase.connected((x, z, yy, below) -> WaterSurfaceOld.top(level, x, z, yy, below), cx, cz, y, allow, span);
        }
    }
}
