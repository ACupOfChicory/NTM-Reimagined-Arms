package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;

/**
 * FireFuel in core keeps the burning fuel's cells as it did on 26.2 (FireFuelOld): cells of several ramps made on
 * ground of all heights, fuel added, flared over the cap, held by fires (one at a time and added up in a tick, some
 * gone), burnt down, cells dropped on blocks, by keys and in boxes, all cleared now and then, the arrays grown; every
 * cell's every number the same, its index too; the blot, a fire's random and a cell's noise the same.
 */
class FireFuelCoreTest {
    private static void same(FireFuelOld a, FireFuel b, String at) {
        assertEquals(a.count, b.count, at + " count");
        for (int i = 0; i < a.count; i++) {
            String w = at + " cell " + i;
            assertEquals(a.cx[i], b.cx[i], w);
            assertEquals(a.cz[i], b.cz[i], w);
            assertEquals(a.y[i], b.y[i], 0, w);
            assertEquals(Float.floatToRawIntBits(a.fuel[i]), Float.floatToRawIntBits(b.fuel[i]), w + " fuel");
            assertEquals(Float.floatToRawIntBits(a.held[i]), Float.floatToRawIntBits(b.held[i]), w + " held");
            assertEquals(a.base[i], b.base[i], 0F, w);
            assertEquals(a.rise[i], b.rise[i], 0F, w);
            assertEquals(a.sky[i], b.sky[i], 0F, w);
            assertEquals(a.ramp[i], b.ramp[i], w);
            assertEquals(a.key[i], b.key[i], w);
            assertEquals(a.seen[i], b.seen[i], w);
            assertEquals(a.at[i], b.at[i], w);
            assertEquals(Float.floatToRawIntBits(a.sum[i]), Float.floatToRawIntBits(b.sum[i]), w + " sum");
            assertEquals(Float.floatToRawIntBits(a.last[i]), Float.floatToRawIntBits(b.last[i]), w + " last");
            assertEquals(a.find(a.key[i]), b.find(b.key[i]), w + " index");
        }
    }

    @Test
    void fuelAsOn262() {
        Random r = new Random(43);
        var a = new FireFuelOld();
        var b = new FireFuel();
        float now = 0;
        long tick = 100;
        int dropped = 0, grown = 0, gone = 0;
        // a wide fire first: past the arrays' first size (grow)
        for (int k = 0; k < 700; k++) {
            assertEquals(a.touch(k % 40, k / 40, 64, k % 3), b.touch(k % 40, k / 40, 64, k % 3), "wide " + k);
            a.add(k, 0.01F * (k % 50));
            b.add(k, 0.01F * (k % 50));
            same(a, b, "wide " + k);
        }
        for (int k = 0; k < 40000; k++) {
            String at = "step " + k;
            int op = r.nextInt(20);
            int n = a.count;
            if (op < 7) {
                // a cell near the others (or far), on ground of some height, of one of the ramps
                int cx = r.nextInt(48) - 24 + (r.nextInt(30) == 0 ? r.nextInt(2000000) - 1000000 : 0), cz = r.nextInt(48) - 24;
                double ground = 60 + r.nextInt(8) * 0.5 + (r.nextInt(4) == 0 ? r.nextDouble() * 0.4 : 0);
                int ramp = r.nextInt(5);
                int i = a.touch(cx, cz, ground, ramp);
                assertEquals(i, b.touch(cx, cz, ground, ramp), at + " touch");
                assertEquals(FireFuelOld.key(cx, cz, ground, ramp), FireFuel.key(cx, cz, ground, ramp), at + " key");
                if (r.nextBoolean()) {
                    float base = r.nextFloat() * 1.2F, rise = 0.5F + r.nextFloat(), sky = r.nextFloat();
                    a.base[i] = b.base[i] = base;
                    a.rise[i] = b.rise[i] = rise;
                    a.sky[i] = b.sky[i] = sky;
                    a.seen[i] = b.seen[i] = (byte) r.nextInt(3);
                }
                float amount = r.nextFloat() * 0.8F;
                if (r.nextInt(5) == 0) {
                    a.flare(i, amount * 3);
                    b.flare(i, amount * 3);
                } else {
                    a.add(i, amount);
                    b.add(i, amount);
                }
            } else if (op < 12 && n > 0) {
                int i = r.nextInt(n);
                if (r.nextInt(3) == 0) {
                    a.hold(i, now);
                    b.hold(i, now);
                } else {
                    float laid = r.nextFloat() * 1.4F, grow = r.nextFloat() * 1.2F - 0.1F;
                    long t = tick - (r.nextInt(6) == 0 ? 2 : 0);
                    a.hold(i, now, laid, grow, t);
                    b.hold(i, now, laid, grow, t);
                }
            } else if (op < 16) {
                // time on (now and then a big gap, now and then none)
                float dt = r.nextInt(10) == 0 ? r.nextFloat() * 3 : r.nextInt(10) == 0 ? 0F : 0.05F;
                now += dt;
                if (r.nextInt(3) == 0) tick++;
                if (r.nextInt(50) == 0) FireFuelOld.flare = FireFuel.flare = r.nextBoolean() ? FireFuel.FLARE : 1F;
                a.step(dt, now);
                b.step(dt, now);
                gone += n - a.count;
            } else if (op == 16 && n > 0) {
                var blocks = new LongOpenHashSet();
                for (int j = 0; j < 1 + r.nextInt(6); j++) {
                    int i = r.nextInt(n);
                    int bx = Math.floorDiv(a.cx[i], FireFuel.PER_BLOCK), bz = Math.floorDiv(a.cz[i], FireFuel.PER_BLOCK);
                    blocks.add(BlockPos.asLong(bx, (int) Math.floor(a.y[i]) - r.nextInt(2), bz));
                }
                int d = a.dropOn(blocks);
                assertEquals(d, b.dropOn(blocks), at + " dropOn");
                dropped += d;
            } else if (op == 17 && n > 0) {
                long[] keys = new long[8];
                int m = r.nextInt(8);
                for (int j = 0; j < m; j++) keys[j] = r.nextInt(4) == 0 ? r.nextLong() : a.key[r.nextInt(n)];
                assertEquals(a.dropKeys(keys, m), b.dropKeys(keys, m), at + " dropKeys");
            } else if (op == 18) {
                double x0 = r.nextInt(8) - 4 + r.nextDouble(), z0 = r.nextInt(8) - 4 + r.nextDouble(), y0 = 60 + r.nextDouble() * 3;
                double x1 = x0 + r.nextDouble() * 2, z1 = z0 + r.nextDouble() * 2, y1 = y0 + r.nextDouble() * 3;
                int ramp = r.nextInt(5);
                assertEquals(a.dropIn(x0, y0, z0, x1, y1, z1, ramp), b.dropIn(x0, y0, z0, x1, y1, z1, ramp), at + " dropIn");
            } else if (op == 19 && r.nextInt(40) == 0) {
                a.clear();
                b.clear();
            }
            if (a.count > 256) grown++;
            assertEquals(a.fuel.length, b.fuel.length, at + " size");
            same(a, b, at);
        }
        for (int k = 0; k < 20000; k++) {
            double half = 0.3 + r.nextDouble() * 4, dx = r.nextGaussian() * half, dz = r.nextGaussian() * half;
            int cx = r.nextInt(), cz = r.nextInt();
            long seed = r.nextLong();
            assertEquals(Float.floatToRawIntBits(FireFuelOld.blot(dx, dz, half, cx, cz, seed)), Float.floatToRawIntBits(FireFuel.blot(dx, dz, half, cx, cz, seed)), "blot");
            assertEquals(FireFuelOld.noise(cx, cz), FireFuel.noise(cx, cz), 0, "noise");
            assertEquals(FireFuelOld.rnd(seed, cx), FireFuel.rnd(seed, cx), 0, "rnd");
        }
        assertTrue(dropped > 50 && grown > 0 && gone > 300, dropped + " " + grown + " " + gone);
    }
}
