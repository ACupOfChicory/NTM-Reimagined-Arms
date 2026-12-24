package acup.gunfeel.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

// The wasteland pass's rays (WasteRaysBase.waste) against NTM's whole ones (rays): the same ground within the waste's
// edge, block for block and in one order, while nothing past the edge and no chunk that is not loaded is read
class WasteEdgeTest {
    /** Hills of earth and stone, plants and tree tops here and there, the odd hard block; air above. */
    private static float block(int x, int y, int z) {
        int ground = 64 + (int) Math.round(5 * Math.sin(x / 17.0) + 4 * Math.cos(z / 13.0));
        long h = (x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL) * 0xFF51AFD7ED558CCDL;
        h ^= h >>> 31;
        if (y > ground) {
            boolean tree = y <= ground + 6 && Math.floorMod(h, 40L) == 0, plant = y == ground + 1 && Math.floorMod(h, 3L) == 0;
            return tree ? 0.2F : plant ? 0F : WasteRaysBase.AIR;
        }
        if (y > ground - 3) return 0.5F;
        return Math.floorMod(h + y, 50L) == 0 ? 1200F : 6F;
    }

    /** What a pass asked of the world: the chunks, and how far across the ground from the blast it went. */
    private static final class Asked implements WasteRaysBase.Resistance {
        final double x, z;
        final LongOpenHashSet chunks = new LongOpenHashSet();
        double farthest;

        Asked(double x, double z) {
            this.x = x;
            this.z = z;
        }

        @Override
        public float at(int bx, int by, int bz) {
            chunks.add(PosLong.block(bx >> 4, 0, bz >> 4));
            farthest = Math.max(farthest, Math.hypot(bx + 0.5 - x, bz + 0.5 - z));
            return block(bx, by, bz);
        }

        boolean chunk(int cx, int cz) {
            return chunks.contains(PosLong.block(cx, 0, cz));
        }
    }

    private static boolean air(long key) {
        return Float.isNaN(block(PosLong.blockX(key), PosLong.blockY(key), PosLong.blockZ(key)));
    }

    /** The chunks the ground within {@code reach} of the blast is in. */
    private static int chunksWithin(double x, double z, double reach) {
        int n = 0;
        for (int cx = (int) Math.floor(x - reach) >> 4; cx <= (int) Math.floor(x + reach) >> 4; cx++)
            for (int cz = (int) Math.floor(z - reach) >> 4; cz <= (int) Math.floor(z + reach) >> 4; cz++) {
                double dx = Math.max(0, Math.max(cx * 16 - x, x - (cx * 16 + 16))), dz = Math.max(0, Math.max(cz * 16 - z, z - (cz * 16 + 16)));
                if (Math.hypot(dx, dz) <= reach) n++;
            }
        return n;
    }

    @Test
    void theGroundWithinTheEdgeIsTheSameAndNothingPastItIsRead() {
        // a Fat Mine's, the Fat Man's strong shell's, a charged creeper's (its rays thinner here, for the test's time)
        float[] blasts = {10F, 35F, 50F};
        int[] resolutions = {64, 64, 32};
        for (int n = 0; n < blasts.length; n++) {
            float reach = MiniNukeCloudBase.wasteRadius(blasts[n]);
            double x = 104.37, y = 70.5, z = -211.81;
            Random a = new Random(5), b = new Random(5);
            Asked whole = new Asked(x, z), cut = new Asked(x, z);
            LongArrayList all = WasteRaysBase.rays(resolutions[n], reach, x, y, z, a::nextFloat, whole);
            LongArrayList want = new LongArrayList();
            for (int i = 0; i < all.size(); i++) {
                long key = all.getLong(i);
                if (!air(key) && Math.hypot(PosLong.blockX(key) + 0.5 - x, PosLong.blockZ(key) + 0.5 - z) < reach) want.add(key);
            }
            LongArrayList got = WasteRaysBase.waste(resolutions[n], reach, x, y, z, reach, b::nextFloat, (cx, cz) -> true, cut);
            String what = "a blast of " + blasts[n];
            assertTrue(want.size() > 1000, what + ": a pass over nothing, " + want.size());
            assertEquals(want.size(), got.size(), what + ": as many blocks within the edge");
            assertEquals(want, got, what + ": the ground within the edge");
            assertEquals(a.nextLong(), b.nextLong(), what + ": the world's random drawn as often");
            // the last block a ray is in when it goes over the edge: its middle is within a block and a half of it
            assertTrue(whole.farthest > reach * 1.4, what + ": NTM's rays go to " + whole.farthest);
            assertTrue(cut.farthest < reach + 1.5, what + ": read out to " + cut.farthest + ", the edge is " + reach);
            int needed = chunksWithin(x, z, reach + 1.5);
            assertTrue(cut.chunks.size() <= needed, what + ": chunks read " + cut.chunks.size() + ", within the edge " + needed + ", by whole rays " + whole.chunks.size());
        }
    }

    @Test
    void chunksThatAreNotLoadedAreNotReadNorLaid() {
        double x = 8.3, y = 71.5, z = 7.9;
        float reach = MiniNukeCloudBase.wasteRadius(20F);
        // loaded up to x 48: the rays go outward, so what is short of that is as with every chunk loaded
        WasteRaysBase.Chunks loaded = (cx, cz) -> cx < 3;
        Random a = new Random(9), b = new Random(9);
        Asked asked = new Asked(x, z);
        LongArrayList full = WasteRaysBase.waste(64, reach, x, y, z, reach, a::nextFloat, (cx, cz) -> true, new Asked(x, z));
        LongArrayList got = WasteRaysBase.waste(64, reach, x, y, z, reach, b::nextFloat, loaded, asked);
        for (int cx = 3; cx < 12; cx++) for (int cz = -12; cz < 12; cz++) assertFalse(asked.chunk(cx, cz), "chunk " + cx + " " + cz + " is not loaded, and read");
        // a block laid updates the ones beside it: at the last loaded chunk's edge that would load the next chunk, so
        // the last column stays as it is
        LongArrayList want = new LongArrayList();
        boolean past = false;
        for (int i = 0; i < full.size(); i++) {
            long key = full.getLong(i);
            if (PosLong.blockX(key) < 47) want.add(key);
            else past = true;
        }
        assertTrue(past, "the waste goes past the loaded chunks");
        assertEquals(want.size(), got.size());
        assertEquals(want, got);
    }

    @Test
    void withNoEdgeItIsNtmsGroundLessTheAir() {
        double x = 0.5, y = 68.5, z = 0.5;
        Random a = new Random(3), b = new Random(3);
        LongArrayList all = WasteRaysBase.rays(32, 24F, x, y, z, a::nextFloat, WasteEdgeTest::block), want = new LongArrayList();
        for (int i = 0; i < all.size(); i++) if (!air(all.getLong(i))) want.add(all.getLong(i));
        assertEquals(want, WasteRaysBase.waste(32, 24F, x, y, z, Double.MAX_VALUE, b::nextFloat, (cx, cz) -> true, WasteEdgeTest::block));
    }
}
