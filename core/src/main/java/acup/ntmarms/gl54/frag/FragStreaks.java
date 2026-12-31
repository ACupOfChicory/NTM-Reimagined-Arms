package acup.ntmarms.gl54.frag;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import acup.ntmarms.QualityTable;
import acup.ntmarms.gl54.GrenadeKind;

/**
 * The client's side of the fragment bursts, without the game: a burst's rays from its seed (FragPattern, the server's own),
 * how far each goes, which of them leave a hole, and the bright streaks flying out along them. The host clips the rays
 * against its blocks, makes the holes and draws the quads. One per client; the packets' and the frame's thread may differ.
 */
public final class FragStreaks {
    /** streak speed and length, blocks per second and blocks */
    static final double SPEED = 30.0, TAIL = 2.5;
    // the colours of the streak's head and tail (RGB) per kind, by the grenade's tint
    private static final int[] PLAIN = {0xFFF0B0, 0xFF9020}, AP = {0xCFE0FF, 0x4468FF}, INCENDIARY = {0xFFC060, 0xFF3000};

    /**
     * most stops of one burst taken for holes, and every how-many-th of them has the hit's particles and sound; how many
     * are made of those taken is the quality's (QualityTable.FRAG_HOLES: a burst costs its holes)
     */
    static final int MAX_HOLES = 24, FX_EVERY = 8;
    /** the scale of a bullet's hole they are made at */
    public static final float HOLE_SCALE = 0.4F;

    /** the game's side of a burst */
    public interface Host {
        /** ray i to (x, y, z): how far the block it stops on is from the burst, negative when it meets none */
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

    private record Burst(int[] colors, long born, float[] dir, float[] len, double px, double py, double pz) {
    }

    private final List<Burst> live = new ArrayList<>();

    /** a burst at (px, py, pz) of a grenade flying along (dx, dy, dz); the holes handed over */
    public int burst(FragSpec spec, long seed, double px, double py, double pz, double dx, double dy, double dz, long now, Host host) {
        return burst(spec, seed, px, py, pz, dx, dy, dz, now, QualityTable.FRAG_HOLES.count(), host);
    }

    int burst(FragSpec spec, long seed, double px, double py, double pz, double dx, double dy, double dz, long now, int most, Host host) {
        int n = Math.min(spec.rays(), FragSpec.MAX_RAYS), stopped = 0;
        float[] dir = new float[n * 3], len = new float[n];
        boolean[] stops = new boolean[n];
        double[] d = new double[3];
        for (int i = 0; i < n; i++) {
            FragPattern.direction(spec, seed, i, dx, dy, dz, d);
            for (int a = 0; a < 3; a++) dir[i * 3 + a] = (float) d[a];
            double far = host.clip(i, px + d[0] * FragSpec.RANGE, py + d[1] * FragSpec.RANGE, pz + d[2] * FragSpec.RANGE);
            stops[i] = far >= 0;
            len[i] = (float) (stops[i] ? far : FragSpec.RANGE);
            if (stops[i]) stopped++;
        }
        int made = 0;
        if (stopped > 0 && host.holes()) {
            // more stops than MAX_HOLES: every k-th, so cone and ring both leave marks
            int every = (stopped + MAX_HOLES - 1) / MAX_HOLES, seen = 0, taken = 0;
            int all = (stopped + every - 1) / every;
            for (int i = 0; i < n; i++) {
                if (!stops[i] || seen++ % every != 0) continue;
                int at = taken++;
                if (!made(at, all, most)) continue;
                host.hole(i, dir[i * 3], dir[i * 3 + 1], dir[i * 3 + 2], at % FX_EVERY == 0);
                made++;
            }
        }
        synchronized (live) {
            live.add(new Burst(colors(spec.kind()), now, dir, len, px, py, pz));
        }
        return made;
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

    public void clear() {
        synchronized (live) {
            live.clear();
        }
    }

    private static int[] colors(GrenadeKind kind) {
        return switch (kind) {
            case AP -> AP;
            case INCENDIARY -> INCENDIARY;
            default -> PLAIN;
        };
    }

    /**
     * The streaks of this frame seen from (cx, cy, cz), for {@link #streak}; a burst whose streaks are past the range is
     * dropped. held: the age of every burst in seconds, NaN for the real one; pixel: a screen pixel's size a block away.
     */
    public List<float[]> frame(long now, double held, double cx, double cy, double cz, float pixel) {
        List<float[]> out = new ArrayList<>();
        synchronized (live) {
            for (Iterator<Burst> it = live.iterator(); it.hasNext();) {
                Burst b = it.next();
                double age = Double.isNaN(held) ? (now - b.born) / 1e9 : held;
                double flown = SPEED * age, tail = Math.max(0, flown - TAIL);
                if (tail > FragSpec.RANGE) {
                    it.remove();
                    continue;
                }
                for (int i = 0; i < b.len.length; i++) {
                    double head = Math.min(b.len[i], flown), back = Math.min(head, tail);
                    if (head - back < 1e-3) continue;
                    float dx = b.dir[i * 3], dy = b.dir[i * 3 + 1], dz = b.dir[i * 3 + 2];
                    out.add(new float[] {(float) (b.px + dx * head - cx), (float) (b.py + dy * head - cy), (float) (b.pz + dz * head - cz),
                            (float) (b.px + dx * back - cx), (float) (b.py + dy * back - cy), (float) (b.pz + dz * back - cz),
                            Float.intBitsToFloat(b.colors[0]), Float.intBitsToFloat(b.colors[1]), pixel});
                }
            }
        }
        return out;
    }

    /** one streak as a flat strip facing the camera (two quads, both windings), never thinner than about a pixel */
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
        float wh = Math.max(0.025F, 1.5F * k[8] * hd), wt = Math.max(0.0125F, 1.5F * k[8] * td);
        int light = Float.floatToRawIntBits(k[6]) | 0xFF000000, dark = (Float.floatToRawIntBits(k[7]) & 0x00FFFFFF) | 0x30000000;
        for (int j = 0; j < 8; j++) {
            int i = j < 4 ? j : 7 - j;
            boolean head = i < 2;
            float w = (i == 0 || i == 3 ? 1 : -1) * (head ? wh : wt);
            int at = head ? 0 : 3;
            out.vertex(k[at] + sx * w, k[at + 1] + sy * w, k[at + 2] + sz * w, head ? light : dark);
        }
    }
}
