package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * K8: the holes' upkeep (HoleUpkeep) and the casings' limit (CasingLimits) against the frozen 26.2 bodies (Tracers.holes,
 * follow, trimHoles; CasingCull.begin, body) on the same fakes: random frames, the journals of what the game is asked,
 * the holes left and the casings drawn compared after each.
 */
class HoleUpkeepSameTest {
    private int holeMax, holeMaxMachines;
    private float holeLife;

    @BeforeEach
    void keep() {
        holeMax = Config.holeMax;
        holeMaxMachines = Config.holeMaxMachines;
        holeLife = Config.holeLife;
        HoleDecals.HOLES.clear();
    }

    @AfterEach
    void restore() {
        Config.holeMax = holeMax;
        Config.holeMaxMachines = holeMaxMachines;
        Config.holeLife = holeLife;
        HoleDecals.HOLES.clear();
    }

    // a hole as the fakes see it: when its block changes, when it is no longer drawn, its moving part (-1 none)
    record Host(int n, long changedAt, long undrawnAt, int part, long partGoneAt) {
    }

    static HoleDecal decal(long born, boolean machine, Host host) {
        return new HoleDecal(0.5, 0.5, 0, 2, -1, 0, born, 0, 0, 0.2F, new double[] {0, 1, 0, 1}, 0, 0, 0, 0, null, Double.NaN, false, false,
                null, false, false, machine, false, host);
    }

    abstract static class Upkeep {
        final StringBuilder log = new StringBuilder();
        List<HoleDecal> holes = new ArrayList<>();
        Object level = "A";

        void j(Object... parts) {
            for (Object p : parts) log.append(p).append(' ');
            log.append('\n');
        }

        boolean blockChanged(Object lvl, Object host, long now) {
            Host h = (Host) host;
            j("block", lvl, h.n());
            return now > h.changedAt();
        }

        boolean undrawn(Object lvl, Object host, long now) {
            Host h = (Host) host;
            j("drawn", lvl, h.n());
            return now > h.undrawnAt();
        }

        int follow(Object lvl, HoleDecal d, long now) {
            Host h = (Host) d.host;
            j("follow", lvl, h.n(), now);
            if (h.part() < 0) return -1;
            return now > h.partGoneAt() ? 0 : 1;
        }

        abstract boolean frame(long now);
        abstract void following();
        abstract void trim();

        // the deque is one for all (HoleDecals.HOLES): each side's holes are put in it for its turn
        boolean run(long now) {
            HoleDecals.HOLES.clear();
            HoleDecals.HOLES.addAll(holes);
            boolean r = frame(now);
            holes = new ArrayList<>(HoleDecals.HOLES);
            return r;
        }

        void runTrim() {
            HoleDecals.HOLES.clear();
            HoleDecals.HOLES.addAll(holes);
            trim();
            holes = new ArrayList<>(HoleDecals.HOLES);
        }
    }

    /** Tracers.holes (less decals() and the drawing), follow, trimHoles as they were, on the fakes */
    static final class Old extends Upkeep {
        boolean following;
        long blocksChecked, drawnChecked;
        int trimmedMax = -1, trimmedMachines = -1;

        @Override void following() { following = true; }

        @Override
        boolean frame(long now) {
            if (!HoleDecals.any()) return false;
            long life = HoleDecals.life();
            HoleDecals.expire(now, life);
            if (Config.holeMax != trimmedMax || Config.holeMaxMachines != trimmedMachines) trim();
            var lvl = level;
            boolean checkBlocks = lvl != null && now - blocksChecked > 250_000_000L;
            if (checkBlocks) blocksChecked = now;
            if (checkBlocks) HoleDecals.HOLES.removeIf(d -> blockChanged(lvl, d.host, now));
            if (lvl != null && now - drawnChecked > 300_000_000L) {
                drawnChecked = now;
                HoleDecals.HOLES.removeIf(d -> undrawn(lvl, d.host, now));
            }
            if (lvl != null) follow(lvl, now);
            return true;
        }

        private void follow(Object level, long now) {
            if (!following) return;
            boolean[] any = {false};
            HoleDecals.HOLES.removeIf(d -> {
                Host h = (Host) d.host;
                j("follow", level, h.n(), now);
                if (h.part() < 0) return false;
                if (now > h.partGoneAt()) return true;
                any[0] = true;
                return false;
            });
            following = any[0];
        }

        @Override
        void trim() {
            trimmedMax = Config.holeMax;
            trimmedMachines = Config.holeMaxMachines;
            HoleLimits.trim(HoleDecals.HOLES, d -> d.machine, d -> d.born, false, Config.holeMax);
            HoleLimits.trim(HoleDecals.HOLES, d -> d.machine, d -> d.born, true, Config.holeMaxMachines);
        }
    }

    static final class New extends Upkeep {
        long now;
        final HoleUpkeep<Object> upkeep = new HoleUpkeep<>(new HoleUpkeep.Staff<>() {
            public Object level() { return level; }
            public boolean blockChanged(Object lvl, Object host) { return New.this.blockChanged(lvl, host, now); }
            public boolean undrawn(Object lvl, Object host) { return New.this.undrawn(lvl, host, now); }
            public int follow(Object lvl, HoleDecal hole, long t) { return New.this.follow(lvl, hole, t); }
        });

        @Override void following() { upkeep.following(); }

        @Override
        boolean frame(long t) {
            now = t;
            return upkeep.frame(t);
        }

        @Override void trim() { upkeep.trim(); }
    }

    @Test
    void randomFramesMatch() {
        int[] seen = new int[6];
        for (long seed = 1; seed <= 300; seed++) {
            Random r = new Random(seed);
            Old o = new Old();
            New n = new New();
            Config.holeLife = 0.5F + r.nextFloat() * 3;
            Config.holeMax = 1 + r.nextInt(20);
            Config.holeMaxMachines = 1 + r.nextInt(10);
            long now = 1_000_000_000L + r.nextInt(1_000_000_000);
            int made = 0;
            boolean wasFollowing = false;
            for (int step = 0; step < 300; step++) {
                int kind = r.nextInt(10);
                String what;
                if (kind < 3) {
                    // a hit: one or more holes born together
                    int count = 1 + (r.nextInt(4) == 0 ? r.nextInt(6) : 0);
                    boolean machine = r.nextInt(3) == 0;
                    boolean anyPart = false;
                    for (int k = 0; k < count; k++) {
                        int part = r.nextInt(4) == 0 ? k : -1;
                        anyPart |= part >= 0;
                        Host h = new Host(made++, now + (long) (r.nextDouble() * 3e9), now + (long) (r.nextDouble() * 3e9), part,
                                now + (long) (r.nextDouble() * 2e9));
                        HoleDecal d = decal(now, machine, h);
                        o.holes.add(d);
                        n.holes.add(d);
                    }
                    if (anyPart) {
                        o.following();
                        n.following();
                    }
                    what = "hit " + count;
                } else if (kind < 8) {
                    // now and then exactly at a check's period, as the frames may fall
                    now += switch (r.nextInt(10)) {
                        case 0 -> 250_000_000L;
                        case 1 -> 300_000_000L;
                        case 2 -> 50_000_000L;
                        default -> r.nextInt(r.nextInt(8) == 0 ? 900_000_000 : 120_000_000);
                    };
                    boolean a = o.run(now), b = n.run(now);
                    assertEquals(a, b, "seed " + seed + " step " + step + ": any");
                    if (!a) seen[0]++;
                    what = "frame " + now;
                } else if (kind < 9) {
                    switch (r.nextInt(3)) {
                        case 0 -> Config.holeMax = 1 + r.nextInt(20);
                        case 1 -> Config.holeMaxMachines = 1 + r.nextInt(10);
                        default -> o.level = n.level = r.nextInt(3) == 0 ? null : r.nextBoolean() ? "A" : "B";
                    }
                    what = "settings";
                } else {
                    o.runTrim();
                    n.runTrim();
                    what = "trim";
                }
                String at = "seed " + seed + " step " + step + " (" + what + ")";
                assertEquals(o.log.toString(), n.log.toString(), at + ": journal");
                assertEquals(o.holes, n.holes, at + ": holes");
                if (o.log.indexOf("block") >= 0) seen[1]++;
                if (o.log.indexOf("drawn") >= 0) seen[2]++;
                if (o.log.indexOf("follow") >= 0) seen[3]++;
                if (o.following) seen[4]++;
                // following went off: the parts' holes all gone, the pass skipped from then
                if (!o.following && wasFollowing) seen[5]++;
                wasFollowing = o.following;
                o.log.setLength(0);
                n.log.setLength(0);
            }
        }
        for (int i = 0; i < seen.length; i++) assertTrue(seen[i] > 0, "case " + i + " never happened: " + Arrays.toString(seen));
    }

    // ---- casings

    record Casing(double relX, double relY, double relZ, float heightQuarter, float scaleLift) {
    }

    static boolean inView(float x, float y, float z) {
        int h = Float.floatToIntBits(x) * 31 + Float.floatToIntBits(y) * 17 + Float.floatToIntBits(z);
        h ^= h >>> 13;
        return Math.floorMod(h, 5) != 0;
    }

    /** CasingCull.begin, body as they were (the frustum the fake inView, the camera's place 0) */
    static final class OldCull {
        static final double FAR = 48;
        boolean cam;
        double limit2;
        int left, drawn, alive;
        double[] d2 = new double[256];

        void begin(List<?> instances, int max) {
            cam = true;
            int n = 0;
            if (d2.length < instances.size()) d2 = new double[instances.size() * 2];
            if (max >= 0 && instances.size() > max) {
                for (Object o : instances) {
                    if (!(o instanceof Casing i)) {
                        cam = false;
                        return;
                    }
                    float x = (float) i.relX(), y = (float) (i.relY() - i.heightQuarter() + i.scaleLift()), z = (float) i.relZ();
                    double d = distance2(x, y, z);
                    if (d <= FAR * FAR && inView(x, y, z)) d2[n++] = d;
                }
            }
            limit2 = Math.min(FAR * FAR, nearest(d2, n, max));
            left = max < 0 ? Integer.MAX_VALUE : max;
            alive = instances.size();
            drawn = 0;
        }

        static double distance2(float x, float y, float z) {
            return (double) x * x + (double) y * y + (double) z * z;
        }

        static double nearest(double[] d2, int n, int max) {
            if (max < 0 || n <= max) return Double.MAX_VALUE;
            if (max == 0) return -1;
            double[] s = Arrays.copyOf(d2, n);
            Arrays.sort(s);
            return s[max - 1];
        }

        boolean body(float x, float y, float z) {
            if (!cam) return true;
            if (distance2(x, y, z) > limit2 || left <= 0 || !inView(x, y, z)) return false;
            left--;
            drawn++;
            return true;
        }
    }

    @Test
    void randomCasingFramesMatch() {
        OldCull o = new OldCull();
        boolean[] cam = {true};
        CasingLimits<Object> limits = new CasingLimits<>(new CasingLimits.Staff<>() {
            public boolean known(Object c) { return c instanceof Casing; }
            public float x(Object c) { return (float) ((Casing) c).relX(); }
            public float y(Object c) { Casing i = (Casing) c; return (float) (i.relY() - i.heightQuarter() + i.scaleLift()); }
            public float z(Object c) { return (float) ((Casing) c).relZ(); }
            public boolean inView(float x, float y, float z) { return HoleUpkeepSameTest.inView(x, y, z); }
        });
        Random r = new Random(11);
        int cut = 0, unknown = 0;
        for (int frame = 0; frame < 3000; frame++) {
            int count = r.nextInt(r.nextInt(10) == 0 ? 900 : 200);
            List<Object> all = new ArrayList<>();
            for (int i = 0; i < count; i++)
                all.add(new Casing((r.nextDouble() - 0.5) * 140, r.nextDouble() * 6 - 3, (r.nextDouble() - 0.5) * 140, r.nextFloat() * 0.05F,
                        r.nextFloat() * 0.01F));
            if (count > 0 && r.nextInt(30) == 0) {
                all.set(r.nextInt(count), "not a casing");
                unknown++;
            }
            int max = switch (r.nextInt(6)) {
                case 0 -> -1;
                case 1 -> 0;
                default -> r.nextInt(150);
            };
            o.begin(all, max);
            cam[0] = limits.begin(all, max);
            assertEquals(o.cam, cam[0], "frame " + frame + ": begin");
            StringBuilder a = new StringBuilder(), b = new StringBuilder();
            for (Object c : all) {
                float x, y, z;
                if (c instanceof Casing i) {
                    x = (float) i.relX();
                    y = (float) (i.relY() - i.heightQuarter() + i.scaleLift());
                    z = (float) i.relZ();
                } else {
                    x = y = z = 1;
                }
                a.append(o.body(x, y, z) ? '1' : '0');
                b.append(!cam[0] || limits.body(x, y, z) ? '1' : '0');
            }
            // more bodies than were laid out for (NTM draws one more after the limit's count): the count still holds
            for (int k = r.nextInt(4); k > 0; k--) {
                float x = (float) (r.nextGaussian() * 3), y = (float) r.nextGaussian(), z = (float) (r.nextGaussian() * 3);
                a.append(o.body(x, y, z) ? '1' : '0');
                b.append(!cam[0] || limits.body(x, y, z) ? '1' : '0');
            }
            assertEquals(a.toString(), b.toString(), "frame " + frame + ": bodies");
            assertEquals(o.drawn, limits.drawn(), "frame " + frame + ": drawn");
            assertEquals(o.alive, limits.alive(), "frame " + frame + ": alive");
            if (o.cam && max > 0 && o.drawn == max) cut++;
        }
        assertTrue(cut > 0 && unknown > 0, "cut " + cut + ", unknown " + unknown);
    }
}
