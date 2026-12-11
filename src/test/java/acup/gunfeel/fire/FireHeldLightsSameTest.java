package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/**
 * FireBlockLight on core's FireHeldLights does what OldFireBlockLight (26.2's as it was) did, tick by tick: the same
 * sections built again in the same order, as many marked, the same light at every block round the fires and the same
 * lights handed to Flywheel; through fires coming, going, moving and burning up and down, our light put off and on,
 * the level changed and gone. Core's section keys are the game's (SectionPos).
 */
class FireHeldLightsSameTest {
    @Test
    void sectionKeysAsTheGames() {
        Random r = new Random(7);
        for (int i = 0; i < 200_000; i++) {
            int b = i < 1000 ? i - 500 : r.nextInt();
            assertEquals(SectionPos.blockToSectionCoord(b), FireHeldLights.section(b), "block " + b);
            int x = r.nextInt(1 << 23) - (1 << 22), y = r.nextInt(1 << 21) - (1 << 20), z = r.nextInt(1 << 23) - (1 << 22);
            if (i % 3 == 0) {
                x = r.nextInt(4000) - 2000;
                y = r.nextInt(48) - 8;
                z = r.nextInt(4000) - 2000;
            }
            long k = FireHeldLights.key(x, y, z);
            assertEquals(SectionPos.asLong(x, y, z), k, x + " " + y + " " + z);
            assertEquals(SectionPos.x(k), FireHeldLights.sectionX(k));
            assertEquals(SectionPos.y(k), FireHeldLights.sectionY(k));
            assertEquals(SectionPos.z(k), FireHeldLights.sectionZ(k));
        }
    }

    @Test
    void theSameLightAndSectionsTickByTick() throws Throwable {
        IntArrayList built = new IntArrayList();
        FireHeldLights.Sections record = (x, y, z) -> {
            built.add(x);
            built.add(y);
            built.add(z);
        };
        long sections = 0, lit = 0, sorted = 0;
        for (long seed = 1; seed <= 6; seed++) {
            Random r = new Random(seed);
            Object level = new Object();
            FireLight.clear();
            double[][] fires = new double[60][];
            for (int k = 0; k < fires.length; k++)
                fires[k] = new double[] {-60 + r.nextDouble() * 120, 60 + r.nextDouble() * 12, -60 + r.nextDouble() * 120, 0.05 + r.nextDouble() * 4};
            for (int t = 0; t < 1500; t++) {
                // the fires drift, burn up and down, some go out and come back
                int n = (int) (30 + 29 * Math.sin(t * 0.01 + seed));
                for (int k = 0; k < n; k++) {
                    double[] c = fires[k];
                    if (r.nextInt(40) == 0) {
                        c[0] += r.nextGaussian() * 3;
                        c[2] += r.nextGaussian() * 3;
                    }
                    if (r.nextInt(25) == 0) c[3] = Math.max(0.02, c[3] * (0.5 + r.nextDouble()));
                    FireLight.candidate(c[0], c[1], c[2], c[3], k % 5);
                }
                Vec3 eye = new Vec3(Math.sin(t * 0.004) * 50, 70 + r.nextInt(3), Math.cos(t * 0.004) * 50);
                FireLight.pick(eye.x, eye.y, eye.z, false);
                // our light off a while, the level changed, gone a tick
                boolean on = t % 400 < 340;
                if (t % 500 == 499) level = new Object();
                Object at = t % 700 == 650 ? null : level;
                OldFireBlockLight.BUILT.clear();
                built.clear();
                long oldMarked = OldFireBlockLight.marked, newMarked = FireBlockLight.marked;
                OldFireBlockLight.tick(at, eye, on);
                FireBlockLight.tick(at, on, eye.x, eye.y, eye.z, record);
                String where = "seed " + seed + " tick " + t;
                assertEquals(OldFireBlockLight.BUILT, built, where + ": sections built again");
                assertEquals(OldFireBlockLight.marked - oldMarked, FireBlockLight.marked - newMarked, where + ": marked");
                sections += built.size() / 3;
                if (built.size() / 3 == FireHeldLights.PER_TICK) sorted++;
                // the light round the fires, block by block, and Flywheel's lights
                if (t % 7 == 0) {
                    for (int k = 0; k < fires.length; k += 3) {
                        int bx = (int) Math.floor(fires[k][0]), by = (int) Math.floor(fires[k][1]), bz = (int) Math.floor(fires[k][2]);
                        for (int dx = -14; dx <= 14; dx += 2) for (int dy = -14; dy <= 14; dy += 3) for (int dz = -14; dz <= 14; dz += 2) {
                            int o = OldFireBlockLight.level(bx + dx, by + dy, bz + dz);
                            assertEquals(o, FireBlockLight.level(bx + dx, by + dy, bz + dz), where + " at " + (bx + dx) + " " + (by + dy) + " " + (bz + dz));
                            if (o > 0) lit++;
                        }
                    }
                    StringBuilder a = new StringBuilder(), b = new StringBuilder();
                    OldFireBlockLight.each((x, y, z, l) -> a.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(l).append(';'));
                    FireBlockLight.each((x, y, z, l) -> b.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(l).append(';'));
                    assertEquals(a.toString(), b.toString(), where + ": Flywheel's lights");
                }
            }
            OldFireBlockLight.drop(false);
            FireBlockLight.drop(false);
        }
        FireLight.clear();
        // the comparison saw lights, sections, and ticks with more marked than a tick builds (the nearest first)
        assertTrue(lit > 10_000 && sections > 1000 && sorted > 50, "lit " + lit + ", sections " + sections + ", full ticks " + sorted);
    }
}
