package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

// W5: the surface's column walk, height, flow and depth in core (WaterSurfaceBase.top / at over 26.2's Cells) against
// WaterSurface as it was (WaterSurfaceOld5, main 664bd39): on random boxes of water (still, flowing, falling), lava,
// stone, glass, slabs and air, the same corners, the same Info bit for bit, and the same reads of the world in the same
// order at the same cells (every getFluidState and getBlockState, the flow's and the corners' own reads included).
class WaterSurfaceCellsSameTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        WaterSurfaceAllocTest.bootstrap();
    }

    // the box behind it, every read written down: kind and cell
    static class Logged implements BlockGetter {
        final BlockGetter in;
        final StringBuilder log = new StringBuilder();

        Logged(BlockGetter in) {
            this.in = in;
        }

        @Override public BlockState getBlockState(BlockPos p) {
            log.append('B').append(p.getX()).append(',').append(p.getY()).append(',').append(p.getZ()).append(' ');
            return in.getBlockState(p);
        }

        @Override public FluidState getFluidState(BlockPos p) {
            log.append('F').append(p.getX()).append(',').append(p.getY()).append(',').append(p.getZ()).append(' ');
            return in.getFluidState(p);
        }

        @Override public @Nullable BlockEntity getBlockEntity(BlockPos p) {
            log.append('E');
            return in.getBlockEntity(p);
        }

        @Override public int getHeight() {
            return in.getHeight();
        }

        @Override public int getMinY() {
            return in.getMinY();
        }
    }

    @Test void sameAnswersAndReads() {
        int found = 0, infos = 0, deep = 0, reads = 0;
        for (long seed = 0; seed < 4_000; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            WaterSurfaceSameTest.Box box = new WaterSurfaceSameTest.Box(r);
            Logged old = new Logged(box), now = new Logged(box);
            for (int k = 0; k < 40; k++) {
                int bx = box.x0 - 1 + r.nextInt(WaterSurfaceSameTest.Box.S + 2), bz = box.z0 - 1 + r.nextInt(WaterSurfaceSameTest.Box.S + 2);
                double y = box.y0 - 1 + r.nextDouble() * (WaterSurfaceSameTest.Box.H + 2);
                int below = r.nextInt(4);
                String at = "seed " + seed + " k " + k;
                old.log.setLength(0);
                now.log.setLength(0);
                double[] a = WaterSurfaceOld5.top(old, bx, bz, y, below), b = WaterSurface.top(now, bx, bz, y, below);
                WaterSurfaceSameTest.sameCorners(a, b, at + " top");
                assertEquals(old.log.toString(), now.log.toString(), at + " top reads");
                if (a != null) found++;
                double x = bx + r.nextDouble(), z = bz + r.nextDouble();
                boolean depth = r.nextBoolean();
                old.log.setLength(0);
                now.log.setLength(0);
                WaterSurfaceBase.Info i = r.nextInt(4) == 0 && depth ? WaterSurfaceOld5.at(old, x, y, z) : WaterSurfaceOld5.at(old, x, y, z, depth);
                WaterSurfaceBase.Info j = i != null && !Double.isNaN(i.depth()) && r.nextBoolean() ? WaterSurface.at(now, x, y, z) : WaterSurface.at(now, x, y, z, depth);
                WaterSurfaceSameTest.sameInfo(i, j, at + " at " + depth);
                assertEquals(old.log.toString(), now.log.toString(), at + " at reads");
                reads += old.log.length();
                if (i != null) infos++;
                if (i != null && depth && i.depth() > 1) deep++;
            }
        }
        // the boxes do reach the surface, flowing and deep water often enough for the comparison to mean something
        assertTrue(found > 40_000 && infos > 40_000 && deep > 10_000 && reads > 1_000_000, found + " " + infos + " " + deep + " " + reads);
    }

    // A sea deeper than the walk down the column (64 cells): water under y 100 to y -64, flowing at the top in places,
    // stone under it; the depth stops where the old one did, with the same reads.
    @Test void sameOnADeepSea() {
        BlockState water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        BlockGetter sea = new BlockGetter() {
            @Override public BlockState getBlockState(BlockPos p) {
                if (p.getY() >= 100 || p.getY() < -64) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
                if (p.getY() == 99 && ((p.getX() ^ p.getZ()) & 3) == 0)
                    return water.setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 1 + ((p.getX() * 7 + p.getZ()) & 7));
                return p.getY() < 100 - 66 - (p.getX() & 1) ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : water;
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
        };
        Logged old = new Logged(sea), now = new Logged(sea);
        SplittableRandom r = new SplittableRandom(11);
        int capped = 0;
        for (int k = 0; k < 400; k++) {
            double x = r.nextInt(-20, 20) + r.nextDouble(), z = r.nextInt(-20, 20) + r.nextDouble(), y = 99 + r.nextDouble() * 1.5;
            old.log.setLength(0);
            now.log.setLength(0);
            WaterSurfaceBase.Info i = WaterSurfaceOld5.at(old, x, y, z, true), j = WaterSurface.at(now, x, y, z, true);
            WaterSurfaceSameTest.sameInfo(i, j, "sea " + k);
            assertEquals(old.log.toString(), now.log.toString(), "sea " + k + " reads");
            if (i != null && i.depth() > 64) capped++;
        }
        assertTrue(capped > 100, "" + capped);
    }

    // The cells keep no level after a call (no ClientLevel held past its world), a call made inside another puts the
    // outer one's level back rather than clearing it.
    @Test void theLevelIsPutBack() throws ReflectiveOperationException {
        var f = WaterSurface.class.getDeclaredField("CELLS");
        f.setAccessible(true);
        Object cells = f.get(null);
        var level = cells.getClass().getDeclaredField("level");
        level.setAccessible(true);
        WaterSurfaceSameTest.Box box = new WaterSurfaceSameTest.Box(new SplittableRandom(7));
        WaterSurface.at(box, box.x0 + 5.3, box.y0 + 4.5, box.z0 + 5.6, true);
        WaterSurface.top(box, box.x0 + 5, box.z0 + 5, box.y0 + 4.5, 2);
        assertEquals(null, level.get(cells));
        BlockGetter outer = new Logged(box);
        level.set(cells, outer);
        try {
            WaterSurface.top(box, box.x0 + 5, box.z0 + 5, box.y0 + 4.5, 2);
            WaterSurface.at(box, box.x0 + 5.3, box.y0 + 4.5, box.z0 + 5.6, false);
            assertEquals(outer, level.get(cells));
        } finally {
            level.set(cells, null);
        }
    }
}
