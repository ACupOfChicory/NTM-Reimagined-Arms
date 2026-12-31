package acup.ntmarms.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

// WasteRaysBase against NTM's AttenuatedRayBlockSelector.allocate as it steps (its loop, with the world's block and resistance
// lookups and its random as functions): the same blocks, gone round in the same order
class WasteRaysTest {
    private interface Resistance {
        float at(BlockPos pos);
    }

    // NTM's loop, every step looked up and put in the set
    static HashSet<BlockPos> ntm(int resolution, float size, double x, double y, double z, WasteRaysBase.Random random, Resistance resistance) {
        HashSet<BlockPos> affected = new HashSet<>();
        for (int i = 0; i < resolution; ++i) for (int j = 0; j < resolution; ++j) for (int k = 0; k < resolution; ++k) {
            if (!(i == 0 || i == resolution - 1 || j == 0 || j == resolution - 1 || k == 0 || k == resolution - 1)) continue;
            double d0 = (double) ((float) i / ((float) resolution - 1.0F) * 2.0F - 1.0F);
            double d1 = (double) ((float) j / ((float) resolution - 1.0F) * 2.0F - 1.0F);
            double d2 = (double) ((float) k / ((float) resolution - 1.0F) * 2.0F - 1.0F);
            double d3 = Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
            d0 /= d3;
            d1 /= d3;
            d2 /= d3;
            float power = size * (0.7F + random.next() * 0.6F);
            double cx = x, cy = y, cz = z;
            for (float step = 0.3F; power > 0.0F; power -= step * 0.75F) {
                BlockPos pos = new BlockPos(Mth.floor(cx), Mth.floor(cy), Mth.floor(cz));
                float r = resistance.at(pos);
                if (!Float.isNaN(r)) power -= (r + 0.3F) * step;
                if (power > 0.0F) affected.add(pos);
                cx += d0 * (double) step;
                cy += d1 * (double) step;
                cz += d2 * (double) step;
            }
        }
        return affected;
    }

    // a world of air, earth, stone and the odd hard block, below and above a ground line
    static Resistance world(long seed, int[] lookups) {
        return pos -> {
            lookups[0]++;
            long h = seed ^ pos.asLong() * 0x9E3779B97F4A7C15L;
            h ^= h >>> 29;
            int kind = (int) Math.floorMod(h, 10L);
            if (pos.getY() > 64 + (int) Math.floorMod(h >>> 8, 3L)) return kind == 0 ? 0.5F : WasteRaysBase.AIR;
            return switch (kind) {
                case 0, 1 -> WasteRaysBase.AIR;
                case 2, 3, 4 -> 0.5F;
                case 9 -> 6000F;
                default -> 6F;
            };
        };
    }

    @Test
    void theSameBlocksInTheSameOrder() {
        for (int resolution : new int[] {16, 32, 64}) for (float size : new float[] {4F, 12F, 30F}) for (long seed : new long[] {1, 7}) {
            double x = 10.37, y = 64.5, z = -201.81;
            Random a = new Random(seed), b = new Random(seed);
            int[] slow = {0}, fast = {0};
            var want = ntm(resolution, size, x, y, z, a::nextFloat, world(seed, slow));
            var world = world(seed, fast);
            var got = WasteRays.set(WasteRaysBase.rays(resolution, size, x, y, z, b::nextFloat, (bx, by, bz) -> world.at(new BlockPos(bx, by, bz))));
            assertEquals(new ArrayList<>(want), new ArrayList<>(got), resolution + " " + size + " " + seed);
            // the random drawn as often (the world's random goes on alike)
            assertEquals(a.nextLong(), b.nextLong());
            assertTrue(fast[0] * 3 < slow[0], "lookups " + fast[0] + " of " + slow[0]);
        }
    }
}
