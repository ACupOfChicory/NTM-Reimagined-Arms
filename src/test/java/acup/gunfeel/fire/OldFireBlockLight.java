package acup.gunfeel.fire;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/**
 * The fires' light without LambDynamicLights (the owner 11-19: the way LDL lights, our own code, cheaper): the fires'
 * light mixed into the blocks' light where the world's sections are built, the sections round a light built again when
 * it changes. Our own throughout; LDL's code is not read.
 * <ul>
 * <li>The lights are {@link FireLight}'s (fires within 4 blocks one light, at most 8), each held to a block and a
 * whole level: it moves when the fire's middle is a block or more from where it stands, its level changes when the new
 * one has held two looks running. It never flickers: a still fire, once lit, rebuilds nothing.
 * <li>A light's level at a block: its level less the blocks between (each axis apart, as block light spreads through
 * open air); walls do not stop it (no flood fill through the blocks: the light is short). A block takes the world's
 * light or the fires', whichever is the more; sky light is left as it is.
 * <li>Looked at a fixed {@link #EVERY} ticks (3 times a second); only the sections round a light that came, went,
 * moved or changed are built again, those near the eye first, at most {@link #PER_TICK} a tick (the rest the ticks
 * after).
 * <li>The world's sections are built on other threads (Sodium's too): they read {@link #snap}, a still copy of the
 * lights, put in whole.
 * </ul>
 * Entities, particles and block entities take the light every frame through the same reading ({@link #level}).
 */
/**
 * FireBlockLight as it was in 26.2 before its numbers went to core (fd26003), word for word but its name and the game's
 * reads: the tick takes the level and the eye (it read the game's level and camera), the sections built again go to
 * {@link #BUILT} (the level extractor's setSectionDirty), and the Flywheel's Each is core's (FireHeldLightsSameTest's
 * reference).
 */
public final class OldFireBlockLight {
    /** The sections built again, in order: x, y, z each. */
    static final it.unimi.dsi.fastutil.ints.IntArrayList BUILT = new it.unimi.dsi.fastutil.ints.IntArrayList();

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

    /** The stand: sections we marked to be built again; rebuilds Sodium was asked for, by anyone (MixinSodiumRebuilds). */
    public static long marked, rebuilds;
    // the level the lights are in
    private static Object world;

    private OldFireBlockLight() {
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

    /** Each light lit now, from its block's middle (Flywheel's dynamic lights take them too, FireFlywheelLight). */
    static void each(FireHeldLights.Each each) throws Throwable {
        Snap s = snap;
        for (int i = 0; i < s.n; i++) each.light(s.x[i] + 0.5, s.y[i] + 0.5, s.z[i] + 0.5, s.lvl[i]);
    }

    /** The fires' block light at a block. */
    public static int level(BlockPos p) {
        return snap.n == 0 ? 0 : level(p.getX(), p.getY(), p.getZ());
    }

    /** A packed light (sky and block, as LightCoordsUtil packs it) with the fires' block light in it. */
    public static int lit(int packed, BlockPos p) {
        if (snap.n == 0) return packed;
        int d = level(p.getX(), p.getY(), p.getZ());
        return d > net.minecraft.util.LightCoordsUtil.block(packed) ? net.minecraft.util.LightCoordsUtil.withBlock(packed, d) : packed;
    }

    /** The client's tick: {@code on}, our light lights the world (no LDL, the new fire drawn). */
    static void tick(Object level, Vec3 eye, boolean on) {
        if (level != world) {
            // another level (or none): the lights were the old one's
            drop(false);
            world = level;
        }
        if (level == null) return;
        if (!on) {
            if (lit) drop(true);
        } else if (++ticks % EVERY == 0) look();
        flush(eye);
    }

    // the lights FireLight picked last, held to blocks and whole levels; those that changed mark their sections
    private static void look() {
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
        int sx0 = SectionPos.blockToSectionCoord(bx - r), sx1 = SectionPos.blockToSectionCoord(bx + r);
        int sy0 = SectionPos.blockToSectionCoord(by - r), sy1 = SectionPos.blockToSectionCoord(by + r);
        int sz0 = SectionPos.blockToSectionCoord(bz - r), sz1 = SectionPos.blockToSectionCoord(bz + r);
        for (int sx = sx0; sx <= sx1; sx++) for (int sy = sy0; sy <= sy1; sy++) for (int sz = sz0; sz <= sz1; sz++) {
            // the section's nearest block to the light, each axis apart: past the light's reach, nothing there changes
            int dx = Math.max(0, Math.max(sx * 16 - bx, bx - (sx * 16 + 15)));
            int dy = Math.max(0, Math.max(sy * 16 - by, by - (sy * 16 + 15)));
            int dz = Math.max(0, Math.max(sz * 16 - bz, bz - (sz * 16 + 15)));
            if (dx + dy + dz > r) continue;
            DIRTY.add(SectionPos.asLong(sx, sy, sz));
        }
    }

    // the marked sections built again, those nearest the eye first, at most PER_TICK a tick
    private static void flush(Vec3 eye) {
        if (DIRTY.isEmpty()) return;
        int ex = SectionPos.blockToSectionCoord((int) Math.floor(eye.x)), ey = SectionPos.blockToSectionCoord((int) Math.floor(eye.y)),
                ez = SectionPos.blockToSectionCoord((int) Math.floor(eye.z));
        LongArrayList all = new LongArrayList(DIRTY);
        if (all.size() > PER_TICK) all.sort((a, b) -> Integer.compare(far(a, ex, ey, ez), far(b, ex, ey, ez)));
        for (int i = 0; i < Math.min(PER_TICK, all.size()); i++) {
            long s = all.getLong(i);
            DIRTY.remove(s);
            BUILT.add(SectionPos.x(s));
            BUILT.add(SectionPos.y(s));
            BUILT.add(SectionPos.z(s));
            marked++;
        }
    }

    private static int far(long s, int ex, int ey, int ez) {
        return Math.abs(SectionPos.x(s) - ex) + Math.abs(SectionPos.y(s) - ey) + Math.abs(SectionPos.z(s) - ez);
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
}
