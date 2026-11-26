package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.phys.Vec3;

// e598af8's BulletFx word for word where core took its decisions (Old below: the reflection off the face, a bit's
// velocity, the sound families, a hit's volume and pitch, a far sound's place and copies, the pass, the whizz and the
// crack, a drawn crumb's colour and Crumbs.find/of) against core's BulletFxBase and CrumbPick, with the game's Vec3 and
// generators. The same seed on both sides; after each call the result by raw bits (a NaN as NaN) and the generators'
// next draw, so the draws were the same in number and order.
class BulletFxSameTest {
    static final class Old {
        // blockHit: Vec3 out = dir.subtract(n.scale(2 * dir.dot(n))).normalize();
        static Vec3 out(Vec3 dir, Vec3 n) {
            return dir.subtract(n.scale(2 * dir.dot(n))).normalize();
        }

        // blockHit's loops: double sp = ...; emit(..., (out.x + r.nextGaussian() * 0.35) * sp, ...)
        static double[] scatter(Vec3 out, RandomSource r) {
            double sp = 0.05 + r.nextDouble() * 0.15;
            return new double[] {(out.x + r.nextGaussian() * 0.35) * sp, (out.y + r.nextGaussian() * 0.35) * sp + 0.03,
                    (out.z + r.nextGaussian() * 0.35) * sp};
        }

        private static final long FAMILY_MS = 80L;
        static final java.util.Map<String, long[]> FAMILY = new java.util.HashMap<>();

        // familyOf after its count of the families (n)
        static String familyOf(String id, int n, RandomSource r) {
            if (n == 0) return id;
            long now = GunClock.millis();
            long[] last = FAMILY.get(id);
            if (last == null || now - last[0] > FAMILY_MS || last[1] >= n) {
                last = new long[] {now, r.nextInt(n)};
                FAMILY.put(id, last);
            }
            return id + ".f" + (last[1] + 1);
        }

        static float volume(float sv, boolean explosive) {
            float volume = sv * (explosive ? Math.min(1F, Config.hitVolume) : Config.hitVolume);
            return volume;
        }

        static float pitch(float sp, RandomSource r) {
            return sp * (0.9F + r.nextFloat() * 0.2F);
        }

        // play: where (null: not played) and how many copies
        static @Nullable Vec3 placed(Vec3 at, Vec3 ear, float range, float fade) {
            Vec3 p = at;
            if (range > fade) {
                double d = at.distanceTo(ear);
                if (d >= range) return null;
                p = ear.add(at.subtract(ear).scale(fade / range));
            }
            return p;
        }

        static int copies(float volume) {
            int copies = Math.min(4, Math.max(1, (int) Math.ceil(volume - 1e-3F)));
            return copies;
        }

        record Pass(Vec3 near, double d) {
        }

        static @Nullable Pass pass(Vec3 a, Vec3 b, Vec3 eye) {
            Vec3 ab = b.subtract(a);
            double l2 = ab.lengthSqr();
            double k = l2 < 1e-9 ? 0.0 : Math.clamp(eye.subtract(a).dot(ab) / l2, 0.0, 1.0);
            if (l2 >= 1e-9 && (k <= 0.0 || k >= 1.0)) return null;
            Vec3 near = a.add(ab.scale(k));
            return new Pass(near, near.distanceTo(eye));
        }

        // whizz: {close, vol, pitch, crack volume, crack pitch} (the crack's only when within its radius)
        static float[] whizz(BulletRuleText.Whizz w, double d, double speed, RandomSource r) {
            float close = (float) (1.0 - d / w.radius());
            float vol = w.sound().volume() * (0.4F + 0.6F * close);
            float fast = (float) Math.clamp(Math.pow(speed / 10.0, 0.25), 0.9, 1.15);
            float pitch = w.sound().pitch() * fast * (0.9F + 0.15F * close) * (0.88F + r.nextFloat() * 0.24F);
            if (w.crack() != null && d <= w.crackRadius()) {
                float cv = w.crack().volume() * (float) (0.6 + 0.4 * (1.0 - d / Math.max(0.01, w.crackRadius())));
                return new float[] {close, vol, pitch, cv, w.crack().pitch() * (0.9F + r.nextFloat() * 0.2F)};
            }
            return new float[] {close, vol, pitch};
        }

        record Crumbs(RenderedMesh.Tri tri, float u, float v, double du, double dv) {
            // make: the colour and its shading
            float[] make(RandomSource r) {
                int c = 0;
                for (int i = 0; i < 4 && (c >>> 24) < 26; i++)
                    c = tri.tex().color(u + (float) ((r.nextInt(5) - 2) * du), v + (float) ((r.nextInt(5) - 2) * dv));
                if ((c >>> 24) < 26) c = tri.tex().color(u, v);
                return new float[] {Float.intBitsToFloat(c), 0.6F * ((c >> 16) & 255) / 255F, 0.6F * ((c >> 8) & 255) / 255F, 0.6F * (c & 255) / 255F};
            }

            static String why = "";

            static @Nullable Crumbs find(List<RenderedMesh.Tri> near, Vec3 at, Vec3 dir) {
                if (near.isEmpty()) return null;
                Vec3 nd = dir.normalize();
                org.joml.Vector3d o = new org.joml.Vector3d(at.x - nd.x * 0.3, at.y - nd.y * 0.3, at.z - nd.z * 0.3), dv = new org.joml.Vector3d(nd.x, nd.y, nd.z);
                Crumbs first = null;
                double firstT = 3.3;
                int crossing = 0, clear = 0, noColour = 0;
                for (RenderedMesh.Tri t : near) {
                    double k = t.cross(o, dv);
                    if (Double.isNaN(k) || k < 0 || k >= 3.3) continue;
                    crossing++;
                    org.joml.Vector3d pt0 = new org.joml.Vector3d(dv).mul(k).add(o);
                    double[] w0 = t.weights(pt0, 1e-3);
                    if (w0 == null || !t.opaqueAt(w0)) {
                        clear++;
                        continue;
                    }
                    Crumbs c = of(t, pt0);
                    if (c == null) {
                        noColour++;
                        if (noColour == 1) why = "first colourless: " + RenderedMesh.texName(t.tex());
                        continue;
                    }
                    if (k >= firstT) continue;
                    firstT = k;
                    first = c;
                }
                why = String.format(java.util.Locale.ROOT, "%d crossings (%d on clear pixels, %d without colour%s), first shown at %.2f",
                        crossing, clear, noColour, noColour > 0 ? "; " + why : "", first == null ? Double.NaN : firstT - 0.3);
                if (first != null) return first;
                org.joml.Vector3d pt = new org.joml.Vector3d(at.x, at.y, at.z);
                Crumbs best = null;
                double bestD = 1.0;
                for (RenderedMesh.Tri t : near) {
                    org.joml.Vector3d tn = t.normal();
                    if (tn == null) continue;
                    double d = Math.abs(tn.dot(new org.joml.Vector3d(pt).sub(t.corner(0))));
                    if (d >= bestD) continue;
                    double[] w = t.weights(pt, 1e-3);
                    if (w == null || !t.opaqueAt(w)) continue;
                    float u = (float) (w[0] * t.uv()[0] + w[1] * t.uv()[2] + w[2] * t.uv()[4]);
                    float v = (float) (w[0] * t.uv()[1] + w[1] * t.uv()[3] + w[2] * t.uv()[5]);
                    if (t.tex().color(u, v) == 0) continue;
                    double[] g = t.tex().grid();
                    bestD = d;
                    best = new Crumbs(t, u, v, g == null ? 0.01 : g[1], g == null ? 0.01 : g[3]);
                }
                return best;
            }

            private static @Nullable Crumbs of(RenderedMesh.Tri t, org.joml.Vector3d pt) {
                double[] w = t.weights(pt, 1e-3);
                if (w == null || !t.opaqueAt(w)) return null;
                float u = (float) (w[0] * t.uv()[0] + w[1] * t.uv()[2] + w[2] * t.uv()[4]);
                float v = (float) (w[0] * t.uv()[1] + w[1] * t.uv()[3] + w[2] * t.uv()[5]);
                if (t.tex().color(u, v) == 0) return null;
                double[] g = t.tex().grid();
                return new Crumbs(t, u, v, g == null ? 0.01 : g[1], g == null ? 0.01 : g[3]);
            }
        }
    }

    // a texture with colours: shown and coloured by a hash of its pixel; alpha anywhere (some under 26), some colourless (0)
    record CTex(long salt, double share, double @Nullable [] grid, int alphaLow) implements RenderedMesh.Tex {
        private long h(float u, float v) {
            double cu = grid == null ? 1 / 16.0 : grid[1], cv = grid == null ? 1 / 16.0 : grid[3];
            long h = salt ^ (long) Math.floor(u / cu) * 0x9E3779B97F4A7C15L ^ (long) Math.floor(v / cv) * 0xC2B2AE3D27D4EB4FL;
            h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
            return h ^ (h >>> 29);
        }

        public boolean opaque(float u, float v) {
            if (share >= 1) return true;
            if (share <= 0) return false;
            return ((h(u, v) >>> 11) & 1023) < share * 1024;
        }

        public boolean seeThrough() {
            return share < 1;
        }

        public double @Nullable [] grid() {
            return grid;
        }

        public int color(float u, float v) {
            long h = h(u, v);
            int k = (int) ((h >>> 40) & 15);
            if (k == 0) return 0;
            int a = k < alphaLow ? (int) ((h >>> 32) & 31) : 26 + (int) ((h >>> 32) & 127) + (k == 1 ? 0 : 100);
            return Math.min(255, a) << 24 | (int) (h & 0xFFFFFF);
        }
    }

    private final HolePiecesSameTest g = new HolePiecesSameTest();
    private SplittableRandom r;
    private final StringBuilder a = new StringBuilder(), b = new StringBuilder();
    private long checks, zeroOut, nanOut, nearZero, families, newFamily, sameFamily, placedFar, placedNear, placedOff, rangeEdge,
            twins, nearEdge, far, passes, passEnds, passShort, passNull, whizzes, cracks, colours, colourBack, found, foundFirst, foundNearest, foundNone, colourless;

    private double d(double lo, double hi) {
        return lo + (hi - lo) * r.nextDouble();
    }

    // a number round x: x itself, x an ulp either side, NaN, ±0, infinite now and then
    private double odd(double x) {
        return switch (r.nextInt(40)) {
            case 0 -> Double.NaN;
            case 1 -> -0.0;
            case 2 -> 0.0;
            case 3 -> Math.nextUp(x);
            case 4 -> Math.nextDown(x);
            case 5 -> r.nextBoolean() ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
            default -> x;
        };
    }

    private float oddF(float x) {
        return switch (r.nextInt(30)) {
            case 0 -> Float.NaN;
            case 1 -> -0F;
            case 2 -> 0F;
            case 3 -> Math.nextUp(x);
            case 4 -> Math.nextDown(x);
            default -> x;
        };
    }

    private Vec3 vec(double s) {
        return new Vec3(odd(d(-s, s)), odd(d(-s, s)), odd(d(-s, s)));
    }

    private Vec3 axis() {
        int i = r.nextInt(3);
        double s = r.nextBoolean() ? 1 : -1;
        return new Vec3(i == 0 ? s : 0, i == 1 ? s : 0, i == 2 ? s : 0);
    }

    private RandomSource[] pair() {
        long seed = r.nextLong();
        return r.nextBoolean() ? new RandomSource[] {RandomSource.create(seed), RandomSource.create(seed)}
                : new RandomSource[] {new XoroshiroRandomSource(seed), new XoroshiroRandomSource(seed)};
    }

    private void same(String what, RandomSource[] rs) {
        HolePiecesSameTest.put(a, rs[0].nextLong());
        HolePiecesSameTest.put(b, rs[1].nextLong());
        check(what);
    }

    private void check(String what) {
        checks++;
        if (!a.toString().equals(b.toString())) assertEquals(a.toString(), b.toString(), what + " at check " + checks);
        a.setLength(0);
        b.setLength(0);
    }

    private static void put(StringBuilder s, @Nullable Vec3 v) {
        if (v == null) {
            s.append("null;");
            return;
        }
        HolePiecesSameTest.put(s, v.x);
        HolePiecesSameTest.put(s, v.y);
        HolePiecesSameTest.put(s, v.z);
    }

    private static void put(StringBuilder s, double[] v, int n) {
        for (int i = 0; i < n; i++) HolePiecesSameTest.put(s, v[i]);
    }

    private static void putF(StringBuilder s, float x) {
        HolePiecesSameTest.put(s, x);
    }

    private long now;

    @Test
    void bulletFxAsBefore() throws Exception {
        float hv = Config.hitVolume;
        var family = BulletFxBase.class.getDeclaredField("FAMILY");
        family.setAccessible(true);
        ((Map<?, ?>) family.get(null)).clear();
        Old.FAMILY.clear();
        now = 5_000_000_000L;
        GunClock.use(() -> now);
        try {
            for (int run = 0; run < 400; run++) {
                r = new SplittableRandom(run * 7919L + 13);
                g.r = r;
                for (int step = 0; step < 50; step++) {
                    switch (r.nextInt(9)) {
                        case 0 -> out();
                        case 1 -> scatter();
                        case 2 -> family();
                        case 3 -> volume();
                        case 4 -> placed();
                        case 5 -> pass();
                        case 6 -> whizz();
                        case 7 -> colour();
                        default -> find();
                    }
                }
            }
        } finally {
            GunClock.use(null);
            Config.hitVolume = hv;
        }
        System.out.println("BulletFxSameTest: " + checks + " checks; out: zero " + zeroOut + ", NaN " + nanOut + ", length within an ulp of the threshold "
                + nearZero + "; families " + families + " (rolled " + newFamily + ", kept " + sameFamily + "); placed: far " + placedFar + ", near "
                + placedNear + ", not played " + placedOff + ", d on range ± ulp " + rangeEdge + "; passes " + passes + " (none " + passNull
                + ", at an end exactly " + passEnds + ", l2 by 1e-9 " + passShort + "); whizzes " + whizzes + " (crack " + cracks + "); colours "
                + colours + " (fell back " + colourBack + "); find " + found + ": first shown " + foundFirst + ", nearest " + foundNearest
                + ", none " + foundNone + ", with a colourless crossing " + colourless + "; twins " + twins + ", aimed past an edge " + nearEdge + ", from 2.6 to 3.1 back " + far);
        assertTrue(zeroOut > 200 && nanOut > 200 && nearZero > 100 && newFamily > 500 && sameFamily > 500 && placedOff > 300 && rangeEdge > 100
                && passEnds > 100 && passShort > 100 && passNull > 500 && cracks > 500 && colourBack > 100 && foundFirst > 300
                && foundNearest > 100 && foundNone > 100 && colourless > 100 && twins > 300 && nearEdge > 300 && far > 300, "coverage");
    }

    private void out() {
        Vec3 n = r.nextInt(4) == 0 ? vec(1) : axis();
        Vec3 dir;
        int k = r.nextInt(5);
        if (k == 0) {
            // the reflection is as long as dir: its length right at the threshold to zero, an ulp either side
            double t = switch (r.nextInt(3)) {
                case 0 -> (double) 1.0E-5F;
                case 1 -> Math.nextUp((double) 1.0E-5F);
                default -> Math.nextDown((double) 1.0E-5F);
            };
            nearZero++;
            dir = new Vec3(n.x * t, n.y * t, n.z * t);
        } else if (k == 1) {
            dir = vec(1e-5);
        } else {
            dir = vec(k == 2 ? 1 : 30);
        }
        Vec3 o = Old.out(dir, n);
        double[] q = new double[3];
        BulletFxBase.out(dir.x, dir.y, dir.z, n.x, n.y, n.z, q);
        if (o == Vec3.ZERO) zeroOut++;
        if (Double.isNaN(o.x)) nanOut++;
        put(a, o);
        put(b, q, 3);
        check("out");
    }

    private void scatter() {
        RandomSource[] rs = pair();
        Vec3 o = r.nextInt(5) == 0 ? (r.nextBoolean() ? Vec3.ZERO : vec(1)) : vec(1).normalize();
        double[] q = {o.x, o.y, o.z}, v = new double[3];
        GameRandom gr = GameRandoms.of(rs[1]);
        for (int i = r.nextInt(4) + 1; i > 0; i--) {
            put(a, Old.scatter(o, rs[0]), 3);
            BulletFxBase.scatter(q, gr, v);
            put(b, v, 3);
        }
        same("scatter", rs);
    }

    private static final String[] IDS = {"hbm:hit.metal", "hbm:hit.wood", "minecraft:block.stone.hit", "x"};

    private String lastId;
    private int lastN;

    private void family() {
        RandomSource[] rs = pair();
        GameRandom gr = GameRandoms.of(rs[1]);
        for (int i = r.nextInt(6) + 1; i > 0; i--) {
            // the clock moves by up to 200 ms, often right round FAMILY_MS; the families' count may change
            long ms = switch (r.nextInt(5)) {
                case 0 -> 80;
                case 1 -> 81;
                case 2 -> 0;
                default -> r.nextInt(200);
            };
            now += ms * 1_000_000L + (r.nextBoolean() ? r.nextInt(1_000_000) : 0);
            // often the same event again with the same families: one shot's pellets
            boolean again = lastId != null && r.nextInt(5) < 2;
            String id = again ? lastId : IDS[r.nextInt(IDS.length)];
            int n = again ? lastN : r.nextInt(4) == 0 ? 0 : r.nextInt(r.nextBoolean() ? 3 : 17);
            lastId = id;
            lastN = n;
            long[] before = Old.FAMILY.get(id);
            long seen = before == null ? -1 : before[0];
            String x = Old.familyOf(id, n, rs[0]), y = BulletFxBase.family(id, n, gr);
            families++;
            long[] after = Old.FAMILY.get(id);
            if (n > 0 && after != null && after[0] != seen) newFamily++;
            else if (n > 0) sameFamily++;
            a.append(x).append(';');
            b.append(y).append(';');
        }
        same("family", rs);
    }

    private void volume() {
        RandomSource[] rs = pair();
        GameRandom gr = GameRandoms.of(rs[1]);
        Config.hitVolume = switch (r.nextInt(6)) {
            case 0 -> 0F;
            case 1 -> 0.5F;
            case 2 -> 1F;
            case 3 -> 2F;
            case 4 -> 4F;
            default -> oddF((float) d(0, 4));
        };
        float sv = oddF(switch (r.nextInt(5)) {
            case 0 -> 1F;
            case 1 -> 0F;
            case 2 -> 1.001F;
            default -> (float) d(0, 3);
        });
        boolean ex = r.nextBoolean();
        float v0 = Old.volume(sv, ex), v1 = BulletFxBase.hitVolume(sv, ex);
        putF(a, v0);
        putF(b, v1);
        float p = oddF((float) d(0.5, 2));
        putF(a, Old.pitch(p, rs[0]));
        putF(b, BulletFxBase.pitch(p, gr));
        // copies: whole volumes and 1e-3 round them
        float c = switch (r.nextInt(4)) {
            case 0 -> v0;
            case 1 -> oddF(r.nextInt(6) + 1e-3F);
            case 2 -> oddF((float) r.nextInt(6));
            default -> oddF((float) d(-1, 6));
        };
        a.append(Old.copies(c)).append(';');
        b.append(BulletFxBase.copies(c)).append(';');
        same("volume", rs);
    }

    private void placed() {
        Vec3 at = vec(40), ear = vec(40);
        float range = oddF((float) d(1, 64)), fade = switch (r.nextInt(4)) {
            case 0 -> range;
            case 1 -> 16F;
            default -> oddF((float) d(1, 64));
        };
        if (r.nextInt(4) == 0) {
            // the ear range away along an axis, exactly or an ulp off
            rangeEdge++;
            double dd = switch (r.nextInt(3)) {
                case 0 -> range;
                case 1 -> Math.nextUp((double) range);
                default -> Math.nextDown((double) range);
            };
            at = new Vec3(0, d(-8, 8), d(-8, 8));
            ear = new Vec3(dd, at.y, at.z);
        }
        Vec3 p = Old.placed(at, ear, range, fade);
        double[] q = new double[3];
        boolean on = BulletFxBase.placed(at.x, at.y, at.z, ear.x, ear.y, ear.z, range, fade, q);
        if (p == null) placedOff++;
        else if (range > fade) placedNear++;
        else placedFar++;
        put(a, p);
        if (on) put(b, q, 3);
        else b.append("null;");
        check("placed");
    }

    private void pass() {
        Vec3 pa = vec(20), pb, eye;
        int k = r.nextInt(6);
        if (k == 0) {
            // a stretch along an axis, the eyes square off its start or its end: k exactly 0 or 1
            passEnds++;
            Vec3 ax = axis();
            pb = pa.add(ax.scale(d(0.5, 10)));
            Vec3 side = ax.x != 0 ? new Vec3(0, d(-2, 2), 0) : new Vec3(d(-2, 2), 0, 0);
            eye = (r.nextBoolean() ? pa : pb).add(side);
        } else if (k == 1) {
            // a stretch of l2 round 1e-9
            passShort++;
            double l = Math.sqrt(1e-9) * (r.nextBoolean() ? 1 : 1 + (r.nextBoolean() ? 1e-15 : -1e-15));
            Vec3 ax = axis();
            pb = pa.add(ax.scale(l));
            eye = pa.add(vec(1));
        } else {
            pb = k == 2 ? pa : pa.add(vec(12));
            eye = pa.add(pb).scale(0.5).add(vec(3));
        }
        Old.Pass p = Old.pass(pa, pb, eye);
        double[] q = new double[4];
        boolean on = BulletFxBase.pass(pa.x, pa.y, pa.z, pb.x, pb.y, pb.z, eye.x, eye.y, eye.z, q);
        passes++;
        if (p == null) {
            passNull++;
            a.append("null;");
        } else {
            put(a, p.near());
            HolePiecesSameTest.put(a, p.d());
        }
        if (on) put(b, q, 4);
        else b.append("null;");
        check("pass");
    }

    private void whizz() {
        RandomSource[] rs = pair();
        GameRandom gr = GameRandoms.of(rs[1]);
        float radius = oddF((float) d(0.5, 6)), cr = r.nextInt(5) == 0 ? 0F : oddF((float) d(0, 3));
        BulletRuleText.Sound s = new BulletRuleText.Sound("w", oddF((float) d(0, 2)), oddF((float) d(0.5, 2)));
        BulletRuleText.Sound c = r.nextInt(4) == 0 ? null : new BulletRuleText.Sound("c", oddF((float) d(0, 2)), oddF((float) d(0.5, 2)));
        BulletRuleText.Whizz w = new BulletRuleText.Whizz(s, radius, c, cr);
        double d = switch (r.nextInt(5)) {
            case 0 -> cr;
            case 1 -> radius;
            case 2 -> odd(0);
            default -> odd(d(0, radius));
        };
        double speed = switch (r.nextInt(5)) {
            case 0 -> 10;
            case 1 -> odd(0);
            default -> odd(d(0, 40));
        };
        float[] o = Old.whizz(w, d, speed, rs[0]);
        for (float x : o) putF(a, x);
        float close = BulletFxBase.close(d, w.radius());
        putF(b, close);
        putF(b, BulletFxBase.whizzVolume(w.sound().volume(), close));
        putF(b, BulletFxBase.whizzPitch(w.sound().pitch(), speed, close, gr));
        if (w.crack() != null && d <= w.crackRadius()) {
            cracks++;
            putF(b, BulletFxBase.crackVolume(w.crack().volume(), d, w.crackRadius()));
            putF(b, BulletFxBase.pitch(w.crack().pitch(), gr));
        }
        whizzes++;
        same("whizz", rs);
    }

    private CTex ctex() {
        double share = switch (r.nextInt(4)) {
            case 0 -> 1;
            case 1 -> 0;
            default -> d(0.1, 0.9);
        };
        double[] grid = switch (r.nextInt(3)) {
            case 0 -> null;
            case 1 -> new double[] {0, 1 / 16.0, 0, 1 / 16.0};
            default -> new double[] {d(-0.1, 0.1), 1 / d(8, 64), d(-0.1, 0.1), 1 / d(8, 64)};
        };
        return new CTex(r.nextLong(), share, grid, r.nextInt(17));
    }

    private void colour() {
        RandomSource[] rs = pair();
        GameRandom gr = GameRandoms.of(rs[1]);
        CTex t = ctex();
        float u = (float) odd(d(-1, 2)), v = (float) odd(d(-1, 2));
        double du = r.nextBoolean() ? 0.01 : t.grid() == null ? odd(d(0, 0.1)) : t.grid()[1], dv = r.nextBoolean() ? 0.01 : t.grid() == null ? odd(d(0, 0.1)) : t.grid()[3];
        RenderedMesh.Tri tri = new RenderedMesh.Tri(new double[9], new float[6], t, false, false, null, null);
        float[] o = new Old.Crumbs(tri, u, v, du, dv).make(rs[0]);
        int c = BulletFxBase.crumbColor(t, u, v, du, dv, gr);
        for (float x : o) putF(a, x);
        putF(b, Float.intBitsToFloat(c));
        putF(b, BulletFxBase.shade(c, 16));
        putF(b, BulletFxBase.shade(c, 8));
        putF(b, BulletFxBase.shade(c, 0));
        colours++;
        if (c == t.color(u, v)) colourBack++;
        same("colour", rs);
    }

    private final Map<RenderedMesh.Tri, Integer> idx = new IdentityHashMap<>();

    private void find() {
        Vector3d n = g.unit(), t1 = new Vector3d(n).cross(Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0)).normalize();
        Vector3d[] f = {new Vector3d(d(-9, 9), d(0, 9), d(-9, 9)), t1, new Vector3d(n).cross(t1), n};
        double half = d(0.1, 0.6);
        List<RenderedMesh.Tri> tris = new ArrayList<>();
        idx.clear();
        int count = r.nextInt(8) == 0 ? 0 : r.nextInt(12) + 1;
        for (int i = 0; i < count; i++) {
            RenderedMesh.Tri x = g.tri(f, half);
            float[] uv = x.uv().clone();
            for (int j = 0; j < 6; j++) if (r.nextInt(30) == 0) uv[j] = (float) d(-1, 2);
            RenderedMesh.Tri y = new RenderedMesh.Tri(x.p(), uv, r.nextInt(6) == 0 ? x.tex() : ctex(), x.oneSided(), false, null, null);
            idx.put(y, tris.size());
            tris.add(y);
            if (r.nextInt(5) == 0) {
                // the same triangle again with another texture: ties in distance, the first one kept
                twins++;
                RenderedMesh.Tri z = new RenderedMesh.Tri(x.p(), uv, ctex(), x.oneSided(), false, null, null);
                idx.put(z, tris.size());
                tris.add(z);
            }
        }
        // from in front of the face along -n, turned, along it, or nowhere much; the hit on the face or off it
        Vec3 at = new Vec3(f[0].x, f[0].y, f[0].z).add(new Vec3(t1.x, t1.y, t1.z).scale(d(-half, half)))
                .add(new Vec3(n.x, n.y, n.z).scale(r.nextBoolean() ? 0 : d(-0.5, 0.5)));
        Vec3 dir = switch (r.nextInt(6)) {
            case 0 -> new Vec3(-n.x, -n.y, -n.z).scale(d(0.1, 5));
            case 1 -> vec(1);
            case 2 -> r.nextBoolean() ? Vec3.ZERO : new Vec3(-n.x, -n.y, -n.z).scale(1.0E-5F);
            default -> new Vec3(-n.x + d(-0.5, 0.5), -n.y + d(-0.5, 0.5), -n.z + d(-0.5, 0.5));
        };
        if (!tris.isEmpty() && r.nextInt(3) == 0) {
            // at a hair past an edge of one triangle (its weights' 1e-3 decides), from in front of it
            nearEdge++;
            double[] p = tris.get(r.nextInt(tris.size())).p();
            int i = r.nextInt(3), j = (i + 1) % 3, k3 = (i + 2) % 3;
            Vec3 ci = new Vec3(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]), cj = new Vec3(p[j * 3], p[j * 3 + 1], p[j * 3 + 2]);
            Vec3 ck = new Vec3(p[k3 * 3], p[k3 * 3 + 1], p[k3 * 3 + 2]);
            Vec3 e = ci.lerp(cj, d(0.05, 0.95));
            e = e.add(e.subtract(ck).scale(Math.pow(10, -d(1.5, 5)) * (r.nextBoolean() ? 1 : -1)));
            at = e.add(new Vec3(n.x, n.y, n.z).scale(d(-0.5, 0.5)));
            dir = r.nextBoolean() ? e.subtract(at) : new Vec3(-n.x, -n.y, -n.z).add(vec(0.05));
            if (dir.lengthSqr() < 1e-12) dir = new Vec3(-n.x, -n.y, -n.z);
        }
        if (r.nextInt(4) == 0) {
            // the face 2.6 to 3.1 along the line from the hit: crossings round the 3.3 the search reaches
            far++;
            Vec3 nd = dir.normalize();
            at = at.subtract(nd.scale(d(2.6, 3.1)));
        }
        if (r.nextInt(30) == 0) at = new Vec3(Double.NaN, at.y, at.z);
        Old.Crumbs.why = "w0";
        CrumbPick.why = "w0";
        Old.Crumbs o = Old.Crumbs.find(tris, at, dir);
        CrumbPick.At<RenderedMesh.Tri> c = CrumbPick.find(tris, at.x, at.y, at.z, dir.x, dir.y, dir.z, t -> RenderedMesh.texName(t.tex()));
        found++;
        if (o == null) foundNone++;
        else if (Old.Crumbs.why.contains("first shown at NaN")) foundNearest++;
        else foundFirst++;
        if (Old.Crumbs.why.contains("first colourless")) colourless++;
        a.append(Old.Crumbs.why).append(';');
        b.append(CrumbPick.why).append(';');
        if (o == null) a.append("null;");
        else {
            a.append(idx.get(o.tri())).append(';');
            putF(a, o.u());
            putF(a, o.v());
            HolePiecesSameTest.put(a, o.du());
            HolePiecesSameTest.put(a, o.dv());
        }
        if (c == null) b.append("null;");
        else {
            b.append(idx.get(c.tri())).append(';');
            putF(b, c.u());
            putF(b, c.v());
            HolePiecesSameTest.put(b, c.du());
            HolePiecesSameTest.put(b, c.dv());
        }
        check("find");
    }

    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("BulletFxSameTest: bytes for 1000 calls each interpreted (out, scatter, placed, pass, colour, find): old "
                + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            BulletFxSameTest x = new BulletFxSameTest();
            x.stages(0);
            x.stages(1);
            System.out.println(x.stages(0));
            System.out.println(x.stages(1));
        }
    }

    private static volatile Object sink;
    private long csum;

    String stages(int side) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long t = Thread.currentThread().getId();
        r = new SplittableRandom(5);
        g.r = r;
        int m = 1000;
        Vec3[] dirs = new Vec3[m], ns = new Vec3[m], ats = new Vec3[m], ears = new Vec3[m], bs = new Vec3[m];
        for (int i = 0; i < m; i++) {
            dirs[i] = new Vec3(d(-1, 1), d(-1, 1), d(-1, 1));
            ns[i] = axis();
            ats[i] = new Vec3(d(-9, 9), d(-9, 9), d(-9, 9));
            ears[i] = new Vec3(d(-9, 9), d(-9, 9), d(-9, 9));
            bs[i] = ats[i].add(d(-9, 9), d(-9, 9), d(-9, 9));
        }
        CTex tex = new CTex(3, 0.7, null, 8);
        List<List<RenderedMesh.Tri>> finds = new ArrayList<>();
        List<Vec3[]> lines = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            Vector3d n = g.unit(), t1 = new Vector3d(n).cross(Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0)).normalize();
            Vector3d[] f = {new Vector3d(d(-9, 9), d(0, 9), d(-9, 9)), t1, new Vector3d(n).cross(t1), n};
            List<RenderedMesh.Tri> tris = new ArrayList<>();
            for (int j = 0; j < 8; j++) {
                RenderedMesh.Tri x = g.tri(f, 0.3);
                tris.add(new RenderedMesh.Tri(x.p(), x.uv(), tex, x.oneSided(), false, null, null));
            }
            finds.add(tris);
            lines.add(new Vec3[] {new Vec3(f[0].x, f[0].y, f[0].z), new Vec3(-n.x, -n.y, -n.z)});
        }
        RandomSource rs = RandomSource.create(9);
        GameRandom gr = GameRandoms.of(rs);
        double[] q = new double[3], v = new double[3], p4 = new double[4];
        long[] stage = new long[6];
        long s0 = bean.getThreadAllocatedBytes(t);
        for (int i = 0; i < m; i++) {
            if (side == 0) sink = Old.out(dirs[i], ns[i]);
            else BulletFxBase.out(dirs[i].x, dirs[i].y, dirs[i].z, ns[i].x, ns[i].y, ns[i].z, q);
        }
        long s1 = bean.getThreadAllocatedBytes(t);
        stage[0] = s1 - s0;
        // the loops' velocities went straight into emit's arguments: none made (Old.scatter's array is only how this
        // test hands them back, so it is taken off)
        long arr = 0;
        for (int i = 0; i < m; i++) {
            if (side == 0) {
                long z0 = bean.getThreadAllocatedBytes(t);
                double[] o = Old.scatter(dirs[i], rs);
                long z1 = bean.getThreadAllocatedBytes(t);
                arr += z1 - z0;
                sink = o;
            } else BulletFxBase.scatter(q, gr, v);
        }
        long s2 = bean.getThreadAllocatedBytes(t);
        stage[1] = s2 - s1 - (side == 0 ? arr : 0);
        for (int i = 0; i < m; i++) {
            if (side == 0) sink = Old.placed(ats[i], ears[i], 32F, 16F);
            else BulletFxBase.placed(ats[i].x, ats[i].y, ats[i].z, ears[i].x, ears[i].y, ears[i].z, 32F, 16F, q);
        }
        long s3 = bean.getThreadAllocatedBytes(t);
        stage[2] = s3 - s2;
        for (int i = 0; i < m; i++) {
            if (side == 0) sink = Old.pass(ats[i], bs[i], ears[i]);
            else {
                // 26.2 makes its Pass of the point
                if (BulletFxBase.pass(ats[i].x, ats[i].y, ats[i].z, bs[i].x, bs[i].y, bs[i].z, ears[i].x, ears[i].y, ears[i].z, p4))
                    sink = new Old.Pass(new Vec3(p4[0], p4[1], p4[2]), p4[3]);
            }
        }
        long s4 = bean.getThreadAllocatedBytes(t);
        stage[3] = s4 - s3;
        RenderedMesh.Tri tri = finds.get(0).get(0);
        for (int i = 0; i < m; i++) {
            if (side == 0) sink = new Old.Crumbs(tri, (float) i / m, 0.5F, 0.01, 0.01).make(rs);
            else {
                int c = BulletFxBase.crumbColor(tex, (float) i / m, 0.5F, 0.01, 0.01, gr);
                csum += c + (long) BulletFxBase.shade(c, 16) + (long) BulletFxBase.shade(c, 8) + (long) BulletFxBase.shade(c, 0);
            }
        }
        long s5 = bean.getThreadAllocatedBytes(t);
        // Old.make's float[] is the test's way out of it (26.2 set the colour straight): taken off
        stage[4] = s5 - s4 - (side == 0 ? m * 32L : 0);
        for (int i = 0; i < 100; i++) {
            Vec3[] l = lines.get(i);
            if (side == 0) sink = Old.Crumbs.find(finds.get(i), l[0], l[1]);
            else sink = CrumbPick.find(finds.get(i), l[0].x, l[0].y, l[0].z, l[1].x, l[1].y, l[1].z, x -> RenderedMesh.texName(x.tex()));
        }
        long s6 = bean.getThreadAllocatedBytes(t);
        stage[5] = s6 - s5;
        StringBuilder s = new StringBuilder();
        for (long x : stage) s.append(x).append(' ');
        return s.toString().trim();
    }
}
