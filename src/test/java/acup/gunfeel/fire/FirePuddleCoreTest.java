package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * FirePuddle in core burns a lingering fire as VoxelFire did on 26.2 (FirePuddleOld): fires on the ground and at walls
 * (their feet burning once their fuel has run down), hit by the stream or not, their cells burnt away and made again,
 * ticks on and missed; every cell's fuel the same, the fire's strength; how far a cell has burnt up at any time and
 * place, the ramps, the first fuel, the rise, a cell's share, a wall's cells.
 */
class FirePuddleCoreTest {
    private static void same(FireFuel a, FireFuel b, String at) {
        assertEquals(a.count, b.count, at + " count");
        for (int i = 0; i < a.count; i++) {
            assertEquals(a.key[i], b.key[i], at + " key " + i);
            assertEquals(Float.floatToRawIntBits(a.fuel[i]), Float.floatToRawIntBits(b.fuel[i]), at + " fuel " + i);
            assertEquals(Float.floatToRawIntBits(a.held[i]), Float.floatToRawIntBits(b.held[i]), at + " held " + i);
            assertEquals(Float.floatToRawIntBits(a.sum[i]), Float.floatToRawIntBits(b.sum[i]), at + " sum " + i);
            assertEquals(Float.floatToRawIntBits(a.last[i]), Float.floatToRawIntBits(b.last[i]), at + " last " + i);
            assertEquals(a.at[i], b.at[i], at + " at " + i);
        }
    }

    @Test
    void puddlesAsOn262() {
        Random r = new Random(61);
        for (int k = 0; k < 200000; k++) {
            float out = r.nextFloat() * 1.3F - 0.1F, tau = r.nextFloat() * 3F - 0.5F, x = r.nextFloat() * 1.6F - 0.3F;
            assertEquals(Float.floatToRawIntBits(FirePuddleOld.spread(out, tau)), Float.floatToRawIntBits(FirePuddle.spread(out, tau)), "spread");
            assertEquals(Float.floatToRawIntBits(FirePuddleOld.smooth(x)), Float.floatToRawIntBits(FirePuddle.smooth(x)), "smooth");
            int type = r.nextInt(7) - 1, cx = r.nextInt(), cz = r.nextInt();
            float width = r.nextFloat() * 9F;
            long seed = r.nextLong();
            assertEquals(FirePuddleOld.puddleRamp(type), FirePuddle.ramp(type), "ramp");
            assertEquals(FirePuddleOld.firstFuel(width), FirePuddle.firstFuel(width), 0F, "first fuel");
            assertEquals(FirePuddleOld.puddleRise(width), FirePuddle.rise(width), 0F, "rise");
            assertEquals(Float.floatToRawIntBits(FirePuddleOld.jitter(cx, cz, seed)), Float.floatToRawIntBits(FirePuddle.jitter(cx, cz, seed)), "jitter");
            assertEquals(FirePuddleOld.wallCells(width), FirePuddle.wallCells(width), "wall cells");
        }
        var fa = new FireFuel();
        var fb = new FireFuel();
        FirePuddleOld.FUEL = fa;
        int remade = 0, feet = 0;
        for (int fire = 0; fire < 150; fire++) {
            var a = new FirePuddleOld.Puddle();
            var b = new FirePuddle();
            long now = 1000 + r.nextInt(100000);
            a.born = b.born = now - r.nextInt(60);
            a.hits = b.hits = r.nextInt(4) == 0 ? r.nextInt(20) : 0;
            a.ramp = b.ramp = r.nextInt(5);
            a.y = b.y = 64 + r.nextInt(4);
            a.wall = b.wall = r.nextInt(3) == 0;
            a.foot = b.foot = a.y - r.nextDouble() * 4;
            int n = 5 + r.nextInt(250), ground = a.wall ? n - r.nextInt(n / 2 + 1) : n;
            a.n = b.n = n;
            a.ground = b.ground = ground;
            a.keys = new long[n];
            b.keys = new long[n];
            a.kx = new int[n];
            b.kx = new int[n];
            a.kz = new int[n];
            b.kz = new int[n];
            a.ky = new double[n];
            b.ky = new double[n];
            a.out = new float[n];
            b.out = new float[n];
            a.fuel = new float[n];
            b.fuel = new float[n];
            int ox = r.nextInt(2000) - 1000, oz = r.nextInt(2000) - 1000;
            for (int c = 0; c < n; c++) {
                int cx = ox + r.nextInt(30), cz = oz + r.nextInt(30);
                double ky = c >= ground ? a.foot : a.y;
                a.kx[c] = b.kx[c] = cx;
                a.kz[c] = b.kz[c] = cz;
                a.ky[c] = b.ky[c] = ky;
                a.keys[c] = b.keys[c] = FireFuel.key(cx, cz, ky, a.ramp);
                a.out[c] = b.out[c] = r.nextFloat() * 1.1F;
                a.fuel[c] = b.fuel[c] = r.nextFloat() * 0.8F;
            }
            if (a.wall && ground < n) feet++;
            for (int t = 0; t < 60; t++) {
                String at = "fire " + fire + " tick " + t;
                now += r.nextInt(10) == 0 ? 2 + r.nextInt(5) : 1;
                float clock = now / 20F + r.nextFloat() * 0.05F;
                FirePuddleOld.clock = clock;
                if (r.nextInt(5) == 0) {
                    // some cells burnt away (the drain), made again by the next tick
                    long[] gone = new long[4];
                    for (int g = 0; g < gone.length; g++) gone[g] = a.keys[r.nextInt(n)];
                    fa.dropKeys(gone, gone.length);
                    fb.dropKeys(gone, gone.length);
                    remade++;
                }
                if (r.nextInt(10) == 0) {
                    a.hits++;
                    b.hits++;
                }
                assertEquals(Float.floatToRawIntBits(FirePuddleOld.tau(a, now)), Float.floatToRawIntBits(b.tau(now)), at + " tau");
                FirePuddleOld.burn(a, now);
                b.burn(fb, clock, now);
                assertEquals(a.strength, b.strength, 0, at + " strength");
                same(fa, fb, at);
                if (r.nextInt(4) == 0) {
                    fa.step(0.05F, clock);
                    fb.step(0.05F, clock);
                }
            }
            if (r.nextInt(10) == 0) {
                fa.clear();
                fb.clear();
            }
        }
        assertTrue(remade > 1000 && feet > 20, remade + " " + feet);
    }
}
