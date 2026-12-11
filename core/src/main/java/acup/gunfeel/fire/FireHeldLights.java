package acup.gunfeel.fire;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;

/**
 * The fires' own block light, its numbers (26.2's FireBlockLight puts it into the game: the sections' builders, entities,
 * particles and Flywheel read {@link #level}, the client's tick looks and builds the marked sections again):
 * <ul>
 * <li>The lights are {@link FireLight}'s (fires within 4 blocks one light, at most 8), each held to a block and a
 * whole level: it moves when the fire's middle is a block or more from where it stands, its level changes when the new
 * one has held two looks running. It never flickers: a still fire, once lit, rebuilds nothing.
 * <li>A light's level at a block: its level less the blocks between (each axis apart, as block light spreads through
 * open air); walls do not stop it (no flood fill through the blocks: the light is short).
 * <li>Looked at a fixed {@link #EVERY} ticks (3 times a second); only the sections round a light that came, went,
 * moved or changed are built again, those near the eye first, at most {@link #PER_TICK} a tick (the rest the ticks
 * after).
 * <li>The world's sections are built on other threads (Sodium's too): they read a still copy of the lights, put in
 * whole.
 * </ul>
 * Sections are keyed as the game keys them (26.2: SectionPos.asLong), blocks to sections as it takes them (x >> 4).
 */
public final class FireHeldLights {
    /** Ticks between looks at the lights. */
    static final int EVERY = 7;
    /** Sections built again at most a tick. */
    static final int PER_TICK = 8;
    /** A light moves when the fire's middle is this far (blocks) from where it stands. */
    static final double MOVE = 1.0;
    /** A light's level changes when the new one has held this many looks. */
    static final int HOLD = 2;
    /**
     * A level less than FireLight's, and at most {@link #CAP}: as bright as LambDynamicLights lights the same fires (the
     * stand 11-19: FireLight's own levels lit the frame 1.2 to 1.7 times LDL's, a level less a burning mob 1.1 times,
     * a big fire 1.3 to 1.5 times).
     */
    static final int DIM = 1, CAP = 13;

    /** The lights as the sections' builders read them. */
    private record Snap(int n, int[] x, int[] y, int[] z, int[] lvl, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        static final Snap EMPTY = new Snap(0, new int[0], new int[0], new int[0], new int[0], 0, 0, 0, -1, -1, -1);
    }

    private static volatile Snap snap = Snap.EMPTY;

    // the lights as held: block, level, a new level waiting and for how many looks; used
    private static final int[] HX = new int[FireLight.MAX], HY = new int[FireLight.MAX], HZ = new int[FireLight.MAX], HL = new int[FireLight.MAX];
    private static final int[] WAIT = new int[FireLight.MAX], WAITED = new int[FireLight.MAX];
    private static final boolean[] USED = new boolean[FireLight.MAX];
    // sections to build again
    private static final LongLinkedOpenHashSet DIRTY = new LongLinkedOpenHashSet();
    private static int ticks;
    private static boolean lit;
    // the marked sections and their distances to the eye, a flush's (kept: nothing made anew a tick)
    private static long[] all = new long[64];
    private static int[] far = new int[64];

    private FireHeldLights() {
    }

    /** One light lit now (Flywheel's dynamic lights take them, 26.2's FireFlywheelLight). */
    @FunctionalInterface
    public interface Each {
        void light(double x, double y, double z, int level) throws Throwable;
    }

    /** A section to be built again (26.2: the level extractor's setSectionDirty). */
    @FunctionalInterface
    public interface Sections {
        void dirty(int x, int y, int z);
    }

    /** No light lit. */
    public static boolean none() {
        return snap.n == 0;
    }

    /** Some light lit (since the last look that lit or put out). */
    static boolean lit() {
        return lit;
    }

    /** The fires' block light at a block, 0 none (the sections' builders, entities, particles: any thread). */
    public static int level(int px, int py, int pz) {
        Snap s = snap;
        if (s.n == 0 || px < s.minX || px > s.maxX || py < s.minY || py > s.maxY || pz < s.minZ || pz > s.maxZ) return 0;
        int best = 0;
        for (int i = 0; i < s.n; i++) {
            int v = s.lvl[i] - Math.abs(px - s.x[i]) - Math.abs(py - s.y[i]) - Math.abs(pz - s.z[i]);
            if (v > best) best = v;
        }
        return best;
    }

    /** Each light lit now, from its block's middle. */
    static void each(Each each) throws Throwable {
        Snap s = snap;
        for (int i = 0; i < s.n; i++) each.light(s.x[i] + 0.5, s.y[i] + 0.5, s.z[i] + 0.5, s.lvl[i]);
    }

    /** A tick of the client's with our light on: whether it is one to look in (every {@link #EVERY}). */
    static boolean due() {
        return ++ticks % EVERY == 0;
    }

    /** The lights FireLight picked last, held to blocks and whole levels; those that changed mark their sections. */
    static void look() {
        double[] l = FireLight.lights();
        int n = l.length / FireLight.STRIDE;
        boolean[] taken = new boolean[FireLight.MAX];
        int[] slotOf = new int[n];
        java.util.Arrays.fill(slotOf, -1);
        // each fire to the held light nearest it (within 3 blocks)
        for (int i = 0; i < n; i++) {
            int o = i * FireLight.STRIDE, best = -1;
            double bd = 9;
            for (int k = 0; k < FireLight.MAX; k++) {
                if (!USED[k] || taken[k]) continue;
                double dx = HX[k] + 0.5 - l[o], dy = HY[k] + 0.5 - l[o + 1], dz = HZ[k] + 0.5 - l[o + 2], dd = dx * dx + dy * dy + dz * dz;
                if (dd < bd) {
                    bd = dd;
                    best = k;
                }
            }
            if (best >= 0) {
                taken[best] = true;
                slotOf[i] = best;
            }
        }
        boolean changed = false;
        for (int k = 0; k < FireLight.MAX; k++) if (USED[k] && !taken[k]) {
            mark(HX[k], HY[k], HZ[k], HL[k]);
            USED[k] = false;
            changed = true;
        }
        for (int i = 0; i < n; i++) {
            int o = i * FireLight.STRIDE, lvl = Math.max(1, Math.min(CAP, (int) Math.round(l[o + 3]) - DIM)), k = slotOf[i];
            if (k < 0) {
                for (k = 0; k < FireLight.MAX && USED[k]; k++);
                if (k == FireLight.MAX) continue;
                USED[k] = true;
                HX[k] = (int) Math.floor(l[o]);
                HY[k] = (int) Math.floor(l[o + 1]);
                HZ[k] = (int) Math.floor(l[o + 2]);
                HL[k] = lvl;
                WAITED[k] = 0;
                mark(HX[k], HY[k], HZ[k], HL[k]);
                changed = true;
                continue;
            }
            double dx = HX[k] + 0.5 - l[o], dy = HY[k] + 0.5 - l[o + 1], dz = HZ[k] + 0.5 - l[o + 2];
            boolean move = dx * dx + dy * dy + dz * dz >= MOVE * MOVE;
            boolean grow = false;
            if (lvl != HL[k]) {
                if (WAIT[k] == lvl) WAITED[k]++;
                else {
                    WAIT[k] = lvl;
                    WAITED[k] = 1;
                }
                grow = WAITED[k] >= HOLD;
            } else WAITED[k] = 0;
            if (!move && !grow) continue;
            mark(HX[k], HY[k], HZ[k], HL[k]);
            if (move) {
                HX[k] = (int) Math.floor(l[o]);
                HY[k] = (int) Math.floor(l[o + 1]);
                HZ[k] = (int) Math.floor(l[o + 2]);
            }
            if (grow) {
                HL[k] = lvl;
                WAITED[k] = 0;
            }
            mark(HX[k], HY[k], HZ[k], HL[k]);
            changed = true;
        }
        if (changed) publish();
    }

    private static void publish() {
        int n = 0;
        for (int k = 0; k < FireLight.MAX; k++) if (USED[k]) n++;
        if (n == 0) {
            snap = Snap.EMPTY;
            lit = false;
            return;
        }
        int[] x = new int[n], y = new int[n], z = new int[n], v = new int[n];
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE,
                maxZ = Integer.MIN_VALUE, j = 0;
        for (int k = 0; k < FireLight.MAX; k++) {
            if (!USED[k]) continue;
            x[j] = HX[k];
            y[j] = HY[k];
            z[j] = HZ[k];
            v[j] = HL[k];
            int r = HL[k] - 1;
            minX = Math.min(minX, HX[k] - r);
            minY = Math.min(minY, HY[k] - r);
            minZ = Math.min(minZ, HZ[k] - r);
            maxX = Math.max(maxX, HX[k] + r);
            maxY = Math.max(maxY, HY[k] + r);
            maxZ = Math.max(maxZ, HZ[k] + r);
            j++;
        }
        snap = new Snap(n, x, y, z, v, minX, minY, minZ, maxX, maxY, maxZ);
        lit = true;
    }

    // the sections a light of this level at this block reaches (and a block more: the faces of the blocks next to it
    // take their light from it)
    private static void mark(int bx, int by, int bz, int lvl) {
        int r = lvl;
        int sx0 = section(bx - r), sx1 = section(bx + r);
        int sy0 = section(by - r), sy1 = section(by + r);
        int sz0 = section(bz - r), sz1 = section(bz + r);
        for (int sx = sx0; sx <= sx1; sx++) for (int sy = sy0; sy <= sy1; sy++) for (int sz = sz0; sz <= sz1; sz++) {
            // the section's nearest block to the light, each axis apart: past the light's reach, nothing there changes
            int dx = Math.max(0, Math.max(sx * 16 - bx, bx - (sx * 16 + 15)));
            int dy = Math.max(0, Math.max(sy * 16 - by, by - (sy * 16 + 15)));
            int dz = Math.max(0, Math.max(sz * 16 - bz, bz - (sz * 16 + 15)));
            if (dx + dy + dz > r) continue;
            DIRTY.add(key(sx, sy, sz));
        }
    }

    /**
     * The marked sections built again through {@code out}, those nearest the eye (at ex, ey, ez) first, at most
     * {@link #PER_TICK} a tick; how many. Alike near ones in the order they were marked (as a stable sort leaves them).
     */
    static int flush(double ex, double ey, double ez, Sections out) {
        if (DIRTY.isEmpty()) return 0;
        int sx = section((int) Math.floor(ex)), sy = section((int) Math.floor(ey)), sz = section((int) Math.floor(ez));
        int m = DIRTY.size();
        if (all.length < m) {
            all = new long[Math.max(m, all.length * 2)];
            far = new int[all.length];
        }
        var it = DIRTY.iterator();
        for (int i = 0; i < m; i++) {
            long s = it.nextLong();
            all[i] = s;
            far[i] = Math.abs(sectionX(s) - sx) + Math.abs(sectionY(s) - sy) + Math.abs(sectionZ(s) - sz);
        }
        int n = Math.min(PER_TICK, m);
        // the nearest n to the front, the order of alike ones kept (a stable selection: what a stable sort's first n are)
        if (m > PER_TICK) for (int i = 0; i < n; i++) {
            int best = i;
            for (int j = i + 1; j < m; j++) if (far[j] < far[best]) best = j;
            long s = all[best];
            int f = far[best];
            System.arraycopy(all, i, all, i + 1, best - i);
            System.arraycopy(far, i, far, i + 1, best - i);
            all[i] = s;
            far[i] = f;
        }
        for (int i = 0; i < n; i++) {
            long s = all[i];
            DIRTY.remove(s);
            out.dirty(sectionX(s), sectionY(s), sectionZ(s));
        }
        return n;
    }

    /** All lights out: {@code rebuild}, their sections built again (else only forgotten: the level is going). */
    static void drop(boolean rebuild) {
        for (int k = 0; k < FireLight.MAX; k++) {
            if (USED[k] && rebuild) mark(HX[k], HY[k], HZ[k], HL[k]);
            USED[k] = false;
        }
        if (!rebuild) DIRTY.clear();
        snap = Snap.EMPTY;
        lit = false;
    }

    /** A block's section (26.2: SectionPos.blockToSectionCoord). */
    static int section(int block) {
        return block >> 4;
    }

    /** A section's key (26.2: SectionPos.asLong). */
    static long key(int x, int y, int z) {
        return ((long) x & 4194303L) << 42 | (long) y & 1048575L | ((long) z & 4194303L) << 20;
    }

    /** A key's section (26.2: SectionPos.x, y, z). */
    static int sectionX(long key) {
        return (int) (key >> 42);
    }

    static int sectionY(long key) {
        return (int) (key << 44 >> 44);
    }

    static int sectionZ(long key) {
        return (int) (key << 22 >> 42);
    }
}
