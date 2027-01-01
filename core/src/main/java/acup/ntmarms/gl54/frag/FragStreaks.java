package acup.ntmarms.gl54.frag;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import acup.ntmarms.QualityTable;
import acup.ntmarms.gl54.GrenadeKind;

/**
 * The client's side of the fragment bursts, without the game. The burst's rays are the server's own, from its seed
 * (FragPattern): each is looked for in the blocks, some leave a hole, and sparks jump where one strikes. Round them fly
 * many more that are only for the eye: each goes as far as the ray nearest to it, so none of them costs a look at the
 * blocks. A fragment is a bright streak that reddens as it goes out; it flies straight and hardly slows until a block stops
 * it or it is REACH away. Only the sparks where one strikes slow down and fall. The host clips the rays, makes the holes
 * and draws the quads. One per client; the packets' and the frame's thread may differ.
 */
public final class FragStreaks {
    /**
     * most stops of one burst taken for holes, and every how-many-th of them has the hit's particles and sound; how many
     * are made of those taken is the quality's (QualityTable.FRAG_HOLES: a burst costs its holes)
     */
    static final int MAX_HOLES = 24, FX_EVERY = 8;
    /** the scale of a bullet's hole they are made at */
    public static final float HOLE_SCALE = 0.4F;
    /** puffs of dark smoke a burst leaves: the same at every quality, smoke hides */
    public static final int PUFFS = 10;
    /** how far they are seen to fly, in blocks, whatever the kind; what they hurt ends sooner (FragSpec.range) */
    public static final double REACH = 12.0;
    // the seed of those for the eye only, and of the sparks
    private static final long EYE = 0x3C6E_F372_FE94_F82AL, SPARK = 0x510E_527F_ADE6_82D1L;
    // the air's hold on a fragment: a seventh of its speed or less over the whole way
    private static final double DRAG = 0.25;
    private static final double SPARK_FALL = 18.0;

    /** How a kind's fragments look: three colours from hot to cold, the speed (blocks a second) from and to, the trail's length in seconds. */
    private record Look(int hot, int warm, int cold, double slow, double fast, double trail) {
    }

    private static final Look STEEL = new Look(0xFFF8E0, 0xFFB848, 0xC83408, 36, 64, 0.038),
            AP = new Look(0xF4F9FF, 0x9CC8FF, 0x3450D8, 56, 84, 0.046),
            FIRE = new Look(0xFFEFB0, 0xFF8A18, 0xB01800, 22, 38, 0.044);

    /** the game's side of a burst */
    public interface Host {
        /** ray i to (x, y, z), REACH away: how far the block it stops on is from the burst, negative when it meets none */
        double clip(int i, double x, double y, double z);

        /** holes are wanted now */
        boolean holes();

        /** a hole where ray i stopped, flying along (dx, dy, dz); fx: with the hit's particles and sound */
        void hole(int i, double dx, double dy, double dz, boolean fx);
    }

    /** a corner of a quad, from the camera */
    public interface Out {
        void vertex(float x, float y, float z, int argb);
    }

    /** A flying bright thing from (x, y, z) along (dx, dy, dz): stop, how far off a block ends its way, infinite for none. */
    private record Bit(double x, double y, double z, float dx, float dy, float dz, double stop, double speed, double drag, double fall, double born,
            double life, double trail, float width) {
        // how far along its way at that age
        double way(double age) {
            return age <= 0 ? 0 : Math.min(stop, speed / drag * (1 - Math.exp(-drag * age)));
        }

        // where it is then
        void at(double age, double[] out) {
            double s = way(age), t = Math.max(0, age);
            out[0] = x + dx * s;
            out[1] = y + dy * s - fall * t * t / 2;
            out[2] = z + dz * s;
        }
    }

    private record Burst(Look look, long born, double ends, Bit[] bits) {
    }

    private final List<Burst> live = new ArrayList<>();

    /** a burst at (px, py, pz) of a grenade flying along (dx, dy, dz); the holes handed over */
    public int burst(FragSpec spec, long seed, double px, double py, double pz, double dx, double dy, double dz, long now, Host host) {
        return burst(spec, seed, px, py, pz, dx, dy, dz, now, QualityTable.FRAG_HOLES.count(), QualityTable.FRAG_STREAKS.count(),
                QualityTable.FRAG_SPARKS.count(), host);
    }

    int burst(FragSpec spec, long seed, double px, double py, double pz, double dx, double dy, double dz, long now, int most, int streaks, int sparks, Host host) {
        int n = FragSpec.RAYS, stopped = 0;
        double[] dir = new double[n * 3], d = new double[3], stop = new double[n];
        for (int i = 0; i < n; i++) {
            FragPattern.direction(spec, seed, i, n, dx, dy, dz, d);
            System.arraycopy(d, 0, dir, i * 3, 3);
            double far = host.clip(i, px + d[0] * REACH, py + d[1] * REACH, pz + d[2] * REACH);
            stop[i] = far >= 0 ? far : Double.POSITIVE_INFINITY;
            if (far >= 0) stopped++;
        }
        int made = 0;
        if (stopped > 0 && host.holes()) {
            // more stops than MAX_HOLES: every k-th, so all sides have marks
            int every = (stopped + MAX_HOLES - 1) / MAX_HOLES, seen = 0, taken = 0;
            int all = (stopped + every - 1) / every;
            for (int i = 0; i < n; i++) {
                if (stop[i] == Double.POSITIVE_INFINITY || seen++ % every != 0) continue;
                int at = taken++;
                if (!made(at, all, most)) continue;
                host.hole(i, dir[i * 3], dir[i * 3 + 1], dir[i * 3 + 2], at % FX_EVERY == 0);
                made++;
            }
        }
        Look look = look(spec.kind());
        List<Bit> bits = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Bit b = bit(look, seed, i, px, py, pz, dir, i * 3, stop[i], 0.016F);
            bits.add(b);
            if (b.stop == Double.POSITIVE_INFINITY) continue;
            double hit = when(b.stop, b.speed);
            for (int k = 0; k < sparks; k++) bits.add(spark(seed, i * 8 + k, b, hit));
        }
        int eye = Math.max(0, streaks - n);
        for (int i = 0; i < eye; i++) {
            FragPattern.direction(spec, seed ^ EYE, i, eye, dx, dy, dz, d);
            bits.add(bit(look, seed ^ EYE, i, px, py, pz, d, 0, stop[nearest(dir, d)], 0.010F));
        }
        double ends = 0;
        for (Bit b : bits) ends = Math.max(ends, b.born + b.life);
        synchronized (live) {
            live.add(new Burst(look, now, ends, bits.toArray(new Bit[0])));
        }
        return made;
    }

    private static int nearest(double[] dir, double[] d) {
        int best = 0;
        double most = -2;
        for (int i = 0; i < dir.length / 3; i++) {
            double c = dir[i * 3] * d[0] + dir[i * 3 + 1] * d[1] + dir[i * 3 + 2] * d[2];
            if (c > most) {
                most = c;
                best = i;
            }
        }
        return best;
    }

    // when one of that speed has flown so far: Bit.way turned round
    private static double when(double way, double speed) {
        return -Math.log(1 - way * DRAG / speed) / DRAG;
    }

    private static Bit bit(Look look, long seed, int i, double x, double y, double z, double[] dir, int o, double stop, float width) {
        double v = look.slow + (look.fast - look.slow) * FragPattern.unit(seed, i, 2);
        return new Bit(x, y, z, (float) dir[o], (float) dir[o + 1], (float) dir[o + 2], stop, v, DRAG, 0, 0, when(REACH, v), look.trail, width);
    }

    // a spark off the block the fragment strikes: back the way it came and to any side
    private static Bit spark(long seed, int i, Bit from, double born) {
        double c = 2 * FragPattern.unit(seed ^ SPARK, i, 0) - 1, a = 2 * Math.PI * FragPattern.unit(seed ^ SPARK, i, 1), s = Math.sqrt(1 - c * c);
        double x = s * Math.cos(a) - 0.7 * from.dx, y = c - 0.7 * from.dy, z = s * Math.sin(a) - 0.7 * from.dz, l = Math.max(1e-6, Math.sqrt(x * x + y * y + z * z));
        double at = Math.max(0, from.stop - 0.03);
        return new Bit(from.x + from.dx * at, from.y + from.dy * at, from.z + from.dz * at, (float) (x / l), (float) (y / l), (float) (z / l),
                Double.POSITIVE_INFINITY, 3 + 5 * FragPattern.unit(seed ^ SPARK, i, 2), 3, SPARK_FALL, born, 0.14 + 0.22 * FragPattern.unit(seed ^ SPARK, i, 3), 0.035, 0.007F);
    }

    /**
     * Whether hole {@code at} of the {@code all} taken is made when at most {@code most} are: the ones with the sound
     * always, so a burst sounds the same whatever the quality, and of the others as many as are left, spread evenly.
     */
    static boolean made(int at, int all, int most) {
        if (all <= most || at % FX_EVERY == 0) return true;
        int loud = (all + FX_EVERY - 1) / FX_EVERY, quiet = all - loud, left = Math.max(0, most - loud);
        int k = at - at / FX_EVERY - 1;
        return (k + 1) * left / quiet > k * left / quiet;
    }

    /** Puff {@code i} of the burst's smoke, of {@link #PUFFS}: its speed, blocks a tick, out every way and a little up. */
    public static void puff(long seed, int i, double[] out) {
        FragPattern.turned(seed ^ EYE, i, i, PUFFS, -1, 3, 0, 1, 0, out);
        double v = 0.05 + 0.06 * FragPattern.unit(seed ^ EYE, i, 2);
        for (int a = 0; a < 3; a++) out[a] *= v;
        out[1] += 0.03;
    }

    public void clear() {
        synchronized (live) {
            live.clear();
        }
    }

    private static Look look(GrenadeKind kind) {
        return switch (kind) {
            case AP -> AP;
            case INCENDIARY -> FIRE;
            default -> STEEL;
        };
    }

    // how strongly one that has lived the share u of its life still glows: it goes out over the last third
    private static float strength(double u) {
        return (float) Math.min(1, (1 - u) / 0.35);
    }

    // the colour (RGB) of one that has lived the share u of its life, 0..1
    private static int glow(Look look, double u) {
        boolean early = u < 0.4;
        int a = early ? look.hot : look.warm, b = early ? look.warm : look.cold;
        double f = early ? u / 0.4 : (u - 0.4) / 0.6;
        int rgb = 0;
        for (int s = 0; s <= 16; s += 8) {
            int from = a >> s & 0xFF, to = b >> s & 0xFF;
            rgb |= (int) Math.round(from + (to - from) * f) << s;
        }
        return rgb;
    }

    /**
     * The streaks of this frame seen from (cx, cy, cz), for {@link #streak}; a burst that has gone out is dropped. held:
     * the age of every burst in seconds, NaN for the real one; pixel: a screen pixel's size a block away.
     */
    public List<float[]> frame(long now, double held, double cx, double cy, double cz, float pixel) {
        List<float[]> out = new ArrayList<>();
        double[] h = new double[3], t = new double[3];
        synchronized (live) {
            for (Iterator<Burst> it = live.iterator(); it.hasNext();) {
                Burst b = it.next();
                double all = Double.isNaN(held) ? (now - b.born) / 1e9 : held;
                if (all >= b.ends) {
                    it.remove();
                    continue;
                }
                for (Bit bit : b.bits) {
                    double age = all - bit.born, u = age / bit.life;
                    // it has struck and its trail has come up to the block
                    if (age <= 0 || u >= 1 || bit.way(age - bit.trail) >= bit.stop) continue;
                    bit.at(age, h);
                    bit.at(age - bit.trail, t);
                    out.add(new float[] {(float) (h[0] - cx), (float) (h[1] - cy), (float) (h[2] - cz), (float) (t[0] - cx), (float) (t[1] - cy), (float) (t[2] - cz),
                            Float.intBitsToFloat(glow(b.look, u)), Float.intBitsToFloat(glow(b.look, Math.min(1, u + 0.3))), pixel, bit.width,
                            strength(u), 0.15F * strength(u)});
                }
            }
        }
        return out;
    }

    /** one streak as a flat strip facing the camera (two quads, both windings), of its own width; where that is less than a pixel, a pixel wide and as much fainter */
    public static void streak(float[] k, Out out) {
        float ax = k[0] - k[3], ay = k[1] - k[4], az = k[2] - k[5];
        if (ax * ax + ay * ay + az * az < 1e-8F) return;
        // side = along x head
        float sx = ay * k[2] - az * k[1], sy = az * k[0] - ax * k[2], sz = ax * k[1] - ay * k[0];
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-5F) return;
        sx /= sl;
        sy /= sl;
        sz /= sl;
        float hd = (float) Math.sqrt(k[0] * k[0] + k[1] * k[1] + k[2] * k[2]), td = (float) Math.sqrt(k[3] * k[3] + k[4] * k[4] + k[5] * k[5]);
        // far off it is thinner than a pixel: drawn a pixel wide it would grow with the distance, so it fades by as much
        float ph = k[8] * hd / 2, pt = k[8] * td / 2, wh = Math.max(k[9], ph), wt = Math.max(k[9] / 2, pt);
        int light = Float.floatToRawIntBits(k[6]) | Math.round(255 * k[10] * k[9] / wh) << 24, dark = Float.floatToRawIntBits(k[7]) | Math.round(255 * k[11] * k[9] / 2 / wt) << 24;
        for (int j = 0; j < 8; j++) {
            int i = j < 4 ? j : 7 - j;
            boolean head = i < 2;
            float w = (i == 0 || i == 3 ? 1 : -1) * (head ? wh : wt);
            int at = head ? 0 : 3;
            out.vertex(k[at] + sx * w, k[at + 1] + sy * w, k[at + 2] + sz * w, head ? light : dark);
        }
    }
}
