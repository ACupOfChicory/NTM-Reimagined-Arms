package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameMath;
import acup.gunfeel.LevelMap;
import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Body;

/**
 * A bunker's embrasures as a building's plan has them (N08; the use of them, AiBunker): a slit one block high at head
 * height, in a wall with solid blocks over it and under it, seen out of onto open ground; side by side ones as one.
 * From in there a foe sees out only along a wedge: as wide as the slit at its outer face and wider by the slit's width
 * for each block of the wall's thickness. Read from the cells (CellSource) and the plan (AiRooms); positions packed as
 * the game's (PosLong).
 *
 * <p>And what a side knows of them (N09a): the buildings its foes are in, read now and then, their slits, each
 * soldier's slits to keep out of (near), the cost of a step into their wedges (avoid), the nearest cell out of them
 * (aside), the slit a burst at a foe gone out of sight goes at (slitFor). Kept per level (LevelMap; the version forgets
 * it with the level, AiBunker.forget). The throws at them are the version's still (AiBunker, till N09b).
 */
final class AiBunkerBase {
    /** a foe out of sight this long at most is still in its building; within this far, blocks */
    static final int KNOWN = 1200;
    static final double NEAR = 64;
    /** the slits it keeps out of are worked out again this often, ticks */
    static final int AGAIN = 20;
    /** a step into a slit's wedge costs this much more than one out of it (a step costs 1) */
    static final float AVOID = 9F;
    /** how far it looks round for a cell out of the wedges, blocks */
    static final int ASIDE = 12;

    /** the version's map of the level (26.2: TacticalMap.of) */
    interface Staff {
        CellSource map(Object level);
    }

    /**
     * A level's: the slits of each building read, the building read at a foe's cell and when, each soldier's slits to
     * keep out of and when. The maps' kinds as they were (a WeakHashMap by the plan, HashMaps): the order of values()
     * and removeIf is the former one. The version's own (the throws) extends it.
     */
    static class PerLevelBase {
        final Map<AiRooms.Plan, List<Slit>> slits = new WeakHashMap<>();
        /** a foe's cell: the building read there, when */
        final Map<Long, Object[]> plans = new HashMap<>();
        /** each soldier's slits to keep out of, and when worked out */
        final Map<Integer, Object[]> near = new HashMap<>();
    }

    static final LevelMap<PerLevelBase> LEVELS = new LevelMap<>();

    /** a slit's wall this thick at most, blocks */
    static final int THICK_MAX = 4;
    /** its wedge this long, blocks */
    static final double RANGE = 64;
    /** half a mob's width: the wedge is kept clear of all of it */
    static final double MARGIN = 0.3;
    /** a throw goes this many cells into the room through the slit */
    static final int DEEP = 2;
    /** the thrower's place beside a slit: so many cells past its end along the wall */
    static final int SIDE = 2;

    /**
     * An embrasure: one or more slits side by side. Its outer face's middle (fx, fz), the floor it is seen from (y, the
     * room's), out of the room (dir), wide and thick (blocks), the wedge's widening a block (w / t); the cells before it
     * (front), beside it out of the wedge against the wall (sides), the place a grenade is thrown at (aim), its room.
     */
    record Slit(double fx, double fz, int y, int dir, int width, int thick, double tan, long front, long[] sides, Vec3d aim, int room) {
        /** whether this point (its floor y) is in the wedge, MARGIN wider */
        boolean sees(double px, double py, double pz) {
            int dx = Dirs.DX[dir], dz = Dirs.DZ[dir];
            double along = (px - fx) * dx + (pz - fz) * dz;
            if (along < 0 || along > RANGE) return false;
            double lat = Math.abs((px - fx) * -dz + (pz - fz) * dx);
            return lat <= width * 0.5 + along * tan + MARGIN && Math.abs(py - y) <= 3 + along * 0.6;
        }

        /** the middle of the slit's outer face, at head height */
        Vec3d face() {
            return new Vec3d(fx, y + 1.5, fz);
        }
    }

    /** whether a mob stands in the cell: its feet and head free, a floor under it */
    static boolean stands(CellSource src, int x, int y, int z) {
        return Voxel.open(src.voxel(x, y, z)) && Voxel.open(src.voxel(x, y + 1, z)) && Voxel.floor(src.voxel(x, y - 1, z));
    }

    /** a block a mob does not see nor walk through */
    private static boolean wall(int v) {
        return !Voxel.open(v) && Voxel.sight(v);
    }

    /** the embrasures of a building: its open windows with a wall over them, side by side ones as one */
    static List<Slit> slits(CellSource src, AiRooms.Plan plan) {
        // each open window one high: {x, y (the floor), z, dir, thick, room}
        List<int[]> one = new ArrayList<>();
        PathSearch.Reader reader = new PathSearch.Reader(src);
        for (AiRooms.Window w : plan.windows) {
            if (w.glazed()) continue;
            int wx = PosLong.blockX(w.block()), hy = PosLong.blockY(w.block()), wz = PosLong.blockZ(w.block()), dx = Dirs.DX[w.dir()], dz = Dirs.DZ[w.dir()];
            if (!wall(src.voxel(wx, hy + 1, wz))) continue;
            int t = 1;
            while (t < THICK_MAX) {
                int bx = wx + dx * t, bz = wz + dz * t;
                int head = src.voxel(bx, hy, bz);
                if (!Voxel.open(head) || Voxel.sight(head) || Voxel.open(src.voxel(bx, hy - 1, bz)) || !wall(src.voxel(bx, hy + 1, bz))) break;
                t++;
            }
            // seen out of onto ground one stands on (a slit onto earth, under ground, is none), out in the open: a hole
            // into another room, of this building or under any roof, is none
            int ox = wx + dx * t, oz = wz + dz * t;
            if (!stands(src, ox, hy - 1, oz)) continue;
            long o = PosLong.block(ox, hy - 1, oz);
            if (plan.room(o) != AiRooms.OUTSIDE || (reader.flags(ox, hy - 1, oz) & SectionCells.ROOF) != 0) continue;
            one.add(new int[] {wx, hy - 1, wz, w.dir(), t, w.room()});
        }
        List<Slit> out = new ArrayList<>();
        boolean[] used = new boolean[one.size()];
        for (int i = 0; i < one.size(); i++) {
            if (used[i]) continue;
            int[] a = one.get(i);
            int dir = a[3], dx = Dirs.DX[dir], dz = Dirs.DZ[dir], px = -dz, pz = dx;
            // side by side along the wall, the same floor, the same way out
            List<int[]> row = new ArrayList<>();
            row.add(a);
            used[i] = true;
            for (boolean grew = true; grew;) {
                grew = false;
                for (int j = 0; j < one.size(); j++) {
                    if (used[j]) continue;
                    int[] b = one.get(j);
                    if (b[3] != dir || b[1] != a[1]) continue;
                    for (int[] r : row)
                        if (b[0] == r[0] + px && b[2] == r[2] + pz || b[0] == r[0] - px && b[2] == r[2] - pz) {
                            row.add(b);
                            used[j] = true;
                            grew = true;
                            break;
                        }
                }
            }
            int w = row.size(), t = Integer.MAX_VALUE;
            double cx = 0, cz = 0;
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            int[] loB = a, hiB = a;
            for (int[] r : row) {
                t = Math.min(t, r[4]);
                cx += r[0] + 0.5;
                cz += r[2] + 0.5;
                int along = r[0] * px + r[2] * pz;
                if (along < lo) {
                    lo = along;
                    loB = r;
                }
                if (along > hi) {
                    hi = along;
                    hiB = r;
                }
            }
            cx /= w;
            cz /= w;
            int y = a[1];
            double fx = cx + dx * (t - 0.5), fz = cz + dz * (t - 0.5);
            // before it, the middle slit's; beside it, SIDE cells past each end against the wall (the next one out is in its
            // line: a body half a block wide there is shot from in the room)
            int[] m = row.get(0);
            for (int[] r : row) if (Math.abs(r[0] + 0.5 - cx) + Math.abs(r[2] + 0.5 - cz) < Math.abs(m[0] + 0.5 - cx) + Math.abs(m[2] + 0.5 - cz)) m = r;
            long front = PosLong.block(m[0] + dx * t, y, m[2] + dz * t);
            List<Long> sides = new ArrayList<>(2);
            int[][] ends = {{loB[0] - px * SIDE, loB[2] - pz * SIDE}, {hiB[0] + px * SIDE, hiB[2] + pz * SIDE}};
            for (int[] e : ends) {
                int sx = e[0] + dx * t, sz = e[1] + dz * t;
                if (stands(src, sx, y, sz)) sides.add(PosLong.block(sx, y, sz));
            }
            // a grenade's place: straight in, DEEP cells into the room (fewer if the room is shallower): where the one firing
            // out of it stands, not the far end of the room (a man a few blocks from a burst may live)
            Vec3d aim = null;
            for (int k = 1; k <= DEEP; k++) {
                long c = PosLong.block(m[0] - dx * k, y, m[2] - dz * k);
                if (plan.room(c) == AiRooms.OUTSIDE) break;
                aim = mid(c, 0);
            }
            if (aim == null) continue;
            long[] s = new long[sides.size()];
            for (int k = 0; k < s.length; k++) s[k] = sides.get(k);
            out.add(new Slit(fx, fz, y, dir, w, t, (double) w / t, front, s, aim, m[5]));
        }
        // a place beside one slit in the wedge of any (a wide slit in a thin wall, another slit next to it): none
        List<Slit> kept = new ArrayList<>(out.size());
        for (Slit o : out) {
            long[] ok = java.util.Arrays.stream(o.sides).filter(c -> {
                for (Slit q : out) if (q.sees(PosLong.blockX(c) + 0.5, PosLong.blockY(c), PosLong.blockZ(c) + 0.5)) return false;
                return true;
            }).toArray();
            kept.add(ok.length == o.sides.length ? o : new Slit(o.fx, o.fz, o.y, o.dir, o.width, o.thick, o.tan, o.front, ok, o.aim, o.room));
        }
        return kept;
    }

    private static Vec3d mid(long cell, double up) {
        return new Vec3d(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + up, PosLong.blockZ(cell) + 0.5);
    }


    // ------------------------------------------------------------------ what a side knows of them (N09a)

    /** the building the cell is in (read again every AGAIN ticks at most), or null */
    static AiRooms.@Nullable Plan plan(PerLevelBase l, CellSource src, long cell, long tick) {
        Object[] p = l.plans.get(cell);
        if (p != null && tick - (long) p[0] < AGAIN * 5) return (AiRooms.Plan) p[1];
        if (l.plans.size() > 256) l.plans.values().removeIf(o -> tick - (long) o[0] >= AGAIN * 5);
        // a building read lately for another cell of it: the same one (a foe walking about in it is no new reading)
        for (Object[] o : l.plans.values())
            if (tick - (long) o[0] < AGAIN * 5 && o[1] instanceof AiRooms.Plan known && known.room(cell) != AiRooms.OUTSIDE) {
                l.plans.put(cell, new Object[] {o[0], known});
                return known;
            }
        AiRooms.Plan plan;
        try {
            plan = AiRooms.of(src, cell);
        } catch (RuntimeException e) {
            // not reached while AiRooms.of catches its own faults (it gives null and logs them itself); kept word for
            // word as the former code had it (N09a's check against it: the one branch of its 17 never taken)
            AiRooms.fault("reading a bunker", cell, e);
            plan = null;
        }
        l.plans.put(cell, new Object[] {tick, plan});
        return plan;
    }

    static List<Slit> slitsOf(PerLevelBase l, CellSource src, AiRooms.Plan plan) {
        return l.slits.computeIfAbsent(plan, p -> slits(src, p));
    }

    /** where a contact is (in sight) or was (lost a while ago), as a cell; MIN_VALUE: too long ago */
    static long where(TargetMemory.Contact c, long tick) {
        boolean seen = c.state == TargetMemory.State.VISIBLE || c.state == TargetMemory.State.GLIMPSED;
        if (!seen && tick - c.lostTick > KNOWN) return Long.MIN_VALUE;
        double x = seen ? c.x : c.lostX, y = seen ? c.y : c.lostY, z = seen ? c.z : c.lostZ;
        return PosLong.block(GameMath.floor(x), GameMath.floor(y + 0.2), GameMath.floor(z));
    }

    /** the game's Entity.distanceToSqr(x, y, z): its place less the point's, squared, summed in that order */
    static double distanceToSqr(Body b, double x, double y, double z) {
        double dx = b.x() - x;
        double dy = b.y() - y;
        double dz = b.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** the slits of the buildings its foes are in (known lately, near): {slit, the plan, the foe's lostTick, its state} */
    @SuppressWarnings("unchecked")
    static List<Object[]> near(Staff staff, PerLevelBase l, Object level, AiBotBase bot, long tick) {
        Object[] got = l.near.get(bot.body.id());
        if (got != null && tick - (long) got[0] < AGAIN) return (List<Object[]>) got[1];
        if (l.near.size() > 512) l.near.values().removeIf(o -> tick - (long) o[0] >= AGAIN);
        List<Object[]> out = new ArrayList<>();
        CellSource src = staff.map(level);
        java.util.Set<Slit> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (TargetMemory.Contact c : bot.memory.contacts()) {
            long cell = where(c, tick);
            if (cell == Long.MIN_VALUE || distanceToSqr(bot.body, PosLong.blockX(cell), PosLong.blockY(cell), PosLong.blockZ(cell)) > NEAR * NEAR) continue;
            AiRooms.Plan plan = plan(l, src, cell, tick);
            if (plan == null) continue;
            int room = plan.room(cell);
            if (room == AiRooms.OUTSIDE) continue;
            // the slits of the room the foe is in: another room's fire is not its
            for (Slit s : slitsOf(l, src, plan)) if (s.room == room && seen.add(s)) out.add(new Object[] {s, plan, c.lostTick, c.state});
        }
        l.near.put(bot.body.id(), new Object[] {tick, out});
        return out;
    }

    /** AiMover's second cost for it: a step into a wedge of its foes' slits AVOID more; NONE with none */
    static PathSearch.Cost avoid(Staff staff, PerLevelBase l, Object level, AiBotBase bot, long tick) {
        List<Object[]> near = near(staff, l, level, bot, tick);
        if (near.isEmpty()) return PathSearch.Cost.NONE;
        Slit[] s = new Slit[near.size()];
        for (int i = 0; i < s.length; i++) s[i] = (Slit) near.get(i)[0];
        return (x, y, z) -> {
            for (Slit o : s) if (o.sees(x + 0.5, y, z + 0.5)) return AVOID;
            return 0F;
        };
    }

    /**
     * With no cover, standing in a wedge of a slit its foes are behind: the nearest cell out of all of them it can stand
     * on (about its height, within ASIDE), or MIN_VALUE (out of them already, or none).
     */
    static long aside(Staff staff, PerLevelBase l, Object level, AiBotBase bot, long tick) {
        List<Object[]> near = near(staff, l, level, bot, tick);
        if (near.isEmpty()) return Long.MIN_VALUE;
        Body m = bot.body;
        boolean in = false;
        for (Object[] o : near) if (((Slit) o[0]).sees(m.x(), m.y(), m.z())) in = true;
        if (!in) return Long.MIN_VALUE;
        CellSource src = staff.map(level);
        int bx = GameMath.floor(m.x()), by = GameMath.floor(m.y()), bz = GameMath.floor(m.z());
        long best = Long.MIN_VALUE;
        double bd = Double.MAX_VALUE;
        for (int dx = -ASIDE; dx <= ASIDE; dx++)
            for (int dz = -ASIDE; dz <= ASIDE; dz++) {
                double d = dx * dx + dz * dz;
                if (d >= bd || d > ASIDE * ASIDE) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    int x = bx + dx, y = by + dy, z = bz + dz;
                    if (!stands(src, x, y, z)) continue;
                    boolean seen = false;
                    for (Object[] o : near) if (((Slit) o[0]).sees(x + 0.5, y, z + 0.5)) seen = true;
                    if (seen) continue;
                    bd = d;
                    best = PosLong.block(x, y, z);
                    break;
                }
            }
        return best;
    }

    /** whether the mob stands in a wedge of a slit its side's foes are behind */
    static boolean inWedge(Staff staff, PerLevelBase l, Object level, AiBotBase bot, long tick) {
        for (Object[] o : near(staff, l, level, bot, tick)) if (((Slit) o[0]).sees(bot.body.x(), bot.body.y(), bot.body.z())) return true;
        return false;
    }

    /**
     * Where its burst at a foe gone out of sight goes: the middle of the face of the slit of that foe's building it
     * stands in the wedge of (it sees it), nearest it, as the version's vector; or null (none: at the place, as before).
     */
    static <V> @Nullable V slitFor(Staff staff, PerLevelBase l, Object level, AiBotBase bot, TargetMemory.Contact c, long tick, AiGrenadesBase.Vec3Maker<V> vectors) {
        long cell = where(c, tick);
        if (cell == Long.MIN_VALUE) return null;
        V best = null;
        double bd = Double.MAX_VALUE;
        for (Object[] o : near(staff, l, level, bot, tick)) {
            Slit s = (Slit) o[0];
            AiRooms.Plan plan = (AiRooms.Plan) o[1];
            if (plan.room(cell) == AiRooms.OUTSIDE || !s.sees(bot.body.x(), bot.body.y(), bot.body.z())) continue;
            double fx = s.fx, fy = s.y + 1.5, fz = s.fz;
            V f = vectors.make(fx, fy, fz);
            // the game's Vec3.distanceToSqr(its position): its place less the face's, squared, summed
            double ddx = bot.body.x() - fx, ddy = bot.body.y() - fy, ddz = bot.body.z() - fz;
            double d = ddx * ddx + ddy * ddy + ddz * ddz;
            if (d < bd) {
                bd = d;
                best = f;
            }
        }
        return best;
    }

    private AiBunkerBase() {
    }
}
