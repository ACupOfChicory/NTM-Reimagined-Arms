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
import acup.gunfeel.CoreServices;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.EntityView;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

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
 * it with the level, AiBunker.forget).
 *
 * <p>And the throws at them (N09b): one of a side with a grenade nearest a slit of its foe's building goes up to the
 * wall beside the slit, out of its wedge, steps before it, throws the grenade in through it and steps back beside it;
 * one throw a side at a time. What the version's soldier does (its moves, its throw, its notes) and what the version
 * still keeps of other doings (an entry, a way down a shaft, a medic's care, a crossing) it is asked through
 * {@link Throws}; the stands' counts are static, of the server's thread.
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
     * What the throws ask of the version: its soldier S (26.2: AiSoldier) and its vector V (26.2: Vec3), and the doings
     * it keeps still. Each goes to core with its own piece of the inventory, as its javadoc says.
     */
    interface Throws<B extends AiBotBase, S, V> extends Staff {
        /** 26.2: AiBots.voxels; goes with AiBots */
        VoxelRay.Source voxels(Object level);
        /** the level's entities (26.2: Worlds.entities) */
        EntityView entities(Object level);
        /** 26.2: AiGrenades.on; goes with AiGrenades */
        boolean grenadesOn();
        /** 26.2: AiEntry.going (one of an entry going on, or its thrower); goes with AiEntry */
        boolean entryGoing(B bot, Object level);
        /** 26.2: AiHatch.going (one of a way down a shaft going on); goes with AiHatch */
        boolean hatchGoing(B bot);
        /** 26.2: AiMedic.waits (it waits for a medic's care); goes with AiMedic's staff */
        boolean waits(B bot);
        /** 26.2: AiCrossing.of(bot) != null (one of a crossing going on); goes with AiCrossing */
        boolean crossing(B bot);
        /** 26.2: its brain, when an AiSoldier; null for another; goes with AiSoldier */
        @Nullable S soldier(B bot);
        /** 26.2: AiSoldier.RUN; goes with AiSoldier */
        double run();
        /** 26.2: AiSoldier.moveFiring, its why BUNKER; goes with AiSoldier */
        void moveFiring(S s, B bot, long cell, double speed, V look, long tick, String what, double near);
        /** 26.2: AiSoldier.threwInto, the filling powder or HE (the bunker's: HE); the grenade thrown; goes with AiSoldier */
        Body threwInto(S s, B bot, Object level, AiGrenadesBase.Throw<V> t, boolean powder, long tick);
        /** 26.2: AiSoldier.note; goes with AiSoldier */
        void note(S s, B bot, long tick, String what);
        /** 26.2: AiGrenades.planStick (timed there); goes with AiGrenades */
        AiGrenadesBase.@Nullable Throw<V> planStick(Object level, double x, double eye, double z, V at, java.util.function.Predicate<V> safe);
        /** the body's place as the version's vector, its own (26.2: Entity.position(), no new one); goes with the version's vectors */
        V position(Body b);
        /** the version's vectors */
        AiGrenadesBase.Vectors<V> vectors();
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
        /** cells no building is at, as read lately from one of them: when, and which */
        final List<None> none = new ArrayList<>();
        /** each soldier's slits to keep out of, and when worked out */
        final Map<Integer, Object[]> near = new HashMap<>();
        /** each side's throw under way */
        final Map<String, Op> ops = new HashMap<>();
        /** each side's next throw at the soonest */
        final Map<String, Long> next = new HashMap<>();
    }

    /** a reading that found no building, at the tick: true of all these cells */
    private record None(long tick, LongOpenHashSet cells) {
    }

    static PerLevelBase of(Object level) {
        return LEVELS.computeIfAbsent(level, k -> new PerLevelBase());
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

    /** the building the cell is in, or null; read once in AGAIN * 5 ticks for all the cells it is known of */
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
        // read lately from a cell near by in the same cave or wood: no building here either (a foe walking through it is no
        // new reading a cell)
        l.none.removeIf(n -> tick - n.tick >= AGAIN * 5);
        for (None n : l.none)
            if (n.cells.contains(cell)) {
                l.plans.put(cell, new Object[] {n.tick, null});
                return null;
            }
        AiRooms.Plan plan;
        LongOpenHashSet none = new LongOpenHashSet();
        try {
            plan = AiRooms.ofOrNone(src, cell, none);
        } catch (RuntimeException e) {
            // not reached while AiRooms.of catches its own faults (it gives null and logs them itself); kept word for
            // word as the former code had it (N09a's check against it: the one branch of its 17 never taken)
            AiRooms.fault("reading a bunker", cell, e);
            plan = null;
        }
        if (plan == null && !none.isEmpty()) l.none.add(new None(tick, none));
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


    // ------------------------------------------------------------------ the throw (N09b)

    /** before the slit near enough its cell's middle to throw, blocks */
    static final double OUT_NEAR = 0.35;
    /** the thrower has this long to get beside the slit, this long to step out and throw, ticks; tries so many throws */
    static final int GO_MAX = 600, OUT_MAX = 60, OUT_EVERY = 5, OUT_TRIES = 4;
    /** after a throw, the next one of its side this long after at the soonest, ticks */
    static final int NEXT = 200;
    /** a throw: through a wall this thick at least, at a foe lost no longer ago than this (ticks), from no further than
     *  this from the place beside the slit (blocks) */
    static final int THROW_THICK = 2, THROW_KNOWN = 200, THROW_FAR = 32;
    /** the reach an HE grenade's blast hurts in (26.2's AiEntry.HE_HURTS) */
    static final double HE_HURTS = AiGrenadesBase.SAFE;

    /** the stands (the server's thread): throws begun, grenades in through a slit, throwers that stepped out and found no throw */
    public static int begun, frags, noThrow;
    /** the stands: throws ended before a grenade: the thrower down, too long going, its way failed, the foe gone from the slit's room */
    public static final int[] lost = new int[4];
    /** the stands: the last throw's place beside the slit and where the thrower was when it ended */
    public static String lastSide = "-", lastBurst = "-";

    static final BodyControl CONTROL = CoreServices.load(BodyControl.class, BodyControl.MISSING);

    static final int GO = 0, OUT = 1, WAIT = 2, OVER = 3;

    /** a side's throw at a slit; its vectors the version's (ready's burst, at) */
    static final class Op {
        final String team;
        final Slit slit;
        final AiRooms.Plan plan;
        final AiBotBase thrower;
        final long side;
        int phase = GO, tries, fragId = -1;
        long phaseAt;
        /** the throw from before the slit, worked out at the wall beside it: out, throw, back */
        AiGrenadesBase.@Nullable Throw<?> ready;
        @Nullable Object at;

        Op(String team, Slit slit, AiRooms.Plan plan, AiBotBase thrower, long side, long tick) {
            this.team = team;
            this.slit = slit;
            this.plan = plan;
            this.thrower = thrower;
            this.side = side;
            this.phaseAt = tick;
        }
    }

    /**
     * A soldier, this tick: whether it is its side's thrower at a slit (it goes, throws, steps back; nothing else). The
     * one of its squad with a grenade nearest a slit of its foe's building begins a throw, one a side at a time.
     */
    static <B extends AiBotBase, S, V> boolean step(Throws<B, S, V> staff, BodyControl control, S s, B bot, Object level, long tick) {
        PerLevelBase l = of(level);
        String team = AiSquadsBase.teamOf(bot);
        Op op = l.ops.get(team);
        if (op != null && op.phase != OVER && !AiSquadsBase.alive(op.thrower)) {
            lost[0]++;
            lastSide = where(op);
        }
        if (op != null && op.phase != OVER && AiSquadsBase.alive(op.thrower) && !op.team.equals(AiSquadsBase.teamOf(op.thrower))) end(l, op, tick);
        if (op != null && (op.phase == OVER || !AiSquadsBase.alive(op.thrower))) {
            l.ops.remove(team);
            op = null;
        }
        if (op == null) {
            if (tick < l.next.getOrDefault(team, Long.MIN_VALUE) || (tick + bot.body.id()) % 10 != 0) return false;
            op = begin(staff, l, bot, level, team, tick);
            if (op == null) return false;
        }
        if (op.thrower != bot) return false;
        try {
            return advance(staff, control, l, op, s, bot, level, tick);
        } catch (RuntimeException e) {
            AiRooms.fault("a throw at a slit", op.slit.front, e);
            end(l, op, tick);
            return false;
        }
    }

    private static <B extends AiBotBase, S, V> @Nullable Op begin(Throws<B, S, V> staff, PerLevelBase l, B bot, Object level, String team, long tick) {
        if (!staff.grenadesOn() || bot.grenades <= 0 || AiWaterBase.swims(bot.body) || !AiSquadsBase.mayMoveNow(bot) || staff.waits(bot) || bot.confidence.fallsBack(tick)
                || staff.crossing(bot)) return null;
        List<Object[]> near = new ArrayList<>();
        // a grenade only through a bunker's slit (a wall THROW_THICK thick at least: an open window of a house is none) at
        // a foe known lately
        for (Object[] o : near(staff, l, level, bot, tick)) {
            boolean seen = o[3] == TargetMemory.State.VISIBLE || o[3] == TargetMemory.State.GLIMPSED;
            if (((Slit) o[0]).thick >= THROW_THICK && (seen || tick - (long) o[2] <= THROW_KNOWN)) near.add(o);
        }
        if (near.isEmpty()) return null;
        // the slit with a place beside it nearest it
        Slit slit = null;
        AiRooms.Plan plan = null;
        long side = Long.MIN_VALUE;
        double best = Double.MAX_VALUE;
        for (Object[] o : near) {
            Slit sl = (Slit) o[0];
            for (long c : sl.sides) {
                double d = distanceToSqr(bot.body, PosLong.blockX(c) + 0.5, PosLong.blockY(c) + 0, PosLong.blockZ(c) + 0.5);
                if (d < best) {
                    best = d;
                    slit = sl;
                    plan = (AiRooms.Plan) o[1];
                    side = c;
                }
            }
        }
        if (slit == null || plan == null || best > THROW_FAR * THROW_FAR) return null;
        // the one of its squad with a grenade nearest that place throws
        AiSquadsBase.Squad<B> sq = AiSquadsBase.squadOf(bot);
        if (sq != null)
            for (B b : sq.bots)
                if (b != bot && AiSquadsBase.alive(b) && b.grenades > 0
                        && distanceToSqr(b.body, PosLong.blockX(side) + 0.5, PosLong.blockY(side) + 0, PosLong.blockZ(side) + 0.5) < best) return null;
        begun++;
        Op op = new Op(team, slit, plan, bot, side, tick);
        l.ops.put(team, op);
        S so = staff.soldier(bot);
        if (so != null) staff.note(so, bot, tick, "to the wall beside a slit, out of its fire, to throw a grenade in");
        return op;
    }

    /** whether it is a thrower at a slit now (the stands) */
    static boolean throwing(Object level, AiBotBase bot) {
        PerLevelBase l = LEVELS.get(level);
        if (l == null) return false;
        for (Op op : l.ops.values()) if (op.thrower == bot && op.phase != OVER) return true;
        return false;
    }

    private static String where(Op op) {
        return String.format(java.util.Locale.ROOT, "side %d %d %d, the thrower at %.1f %.1f %.1f", PosLong.blockX(op.side), PosLong.blockY(op.side), PosLong.blockZ(op.side),
                op.thrower.body.x(), op.thrower.body.y(), op.thrower.body.z());
    }

    private static void end(PerLevelBase l, Op op, long tick) {
        op.phase = OVER;
        l.ops.remove(op.team);
        l.next.put(op.team, tick + NEXT);
    }

    private static void phase(Op op, int phase, long tick) {
        op.phase = phase;
        op.phaseAt = tick;
    }

    /** the middle of the cell's floor, up so far, as the version's vector (26.2's AiBunker.mid) */
    private static <V> V mid(AiGrenadesBase.Vectors<V> v, long cell, double up) {
        return v.make(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + up, PosLong.blockZ(cell) + 0.5);
    }

    @SuppressWarnings("unchecked")
    private static <B extends AiBotBase, S, V> boolean advance(Throws<B, S, V> staff, BodyControl control, PerLevelBase l, Op op, S s, B bot, Object level, long tick) {
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        Slit sl = op.slit;
        V face = vec.make(sl.fx, sl.y + 1.5, sl.fz);
        // the foe gone from the slit's room (or forgotten): no throw
        if (op.phase == GO || op.phase == OUT) {
            boolean still = false;
            // by its place: the building is read again now and then, its slits made anew
            for (Object[] o : near(staff, l, level, bot, tick)) if (((Slit) o[0]).front == sl.front) still = true;
            if (!still) {
                lost[3]++;
                end(l, op, tick);
                return false;
            }
        }
        AiMoverBase mover = bot.mover();
        switch (op.phase) {
            case GO -> {
                if (tick - op.phaseAt > GO_MAX || mover.goalIs(op.side) && mover.failed()) {
                    lost[tick - op.phaseAt > GO_MAX ? 1 : 2]++;
                    lastSide = where(op);
                    end(l, op, tick);
                    return false;
                }
                staff.moveFiring(s, bot, op.side, staff.run(), face, tick, "to the wall beside a slit, out of its fire", 0.6);
                if (!mover.goalIs(op.side) || !mover.arrived()) return true;
                // at the wall: the throw from before the slit worked out here, out of its fire; none, again a little later
                if ((tick - op.phaseAt) % OUT_EVERY != 0 || !AiGrenadesBase.mayPlan(level, tick)) return true;
                Body m = bot.body;
                VoxelRay.Source src = staff.voxels(level);
                V out = mid(vec, sl.front, 0);
                op.ready = staff.planStick(level, vec.x(out), vec.y(out) + m.eyeHeight(), vec.z(out), vec.make(sl.aim.x(), sl.aim.y(), sl.aim.z()),
                        at -> safe(staff, op, level, src, m, at));
                if (op.ready == null) {
                    if (++op.tries >= OUT_TRIES) {
                        noThrow++;
                        end(l, op, tick);
                        return false;
                    }
                    return true;
                }
                phase(op, OUT, tick);
                return true;
            }
            case OUT -> {
                if (tick - op.phaseAt > OUT_MAX || bot.gunner().reloading() || mover.goalIs(sl.front) && mover.failed()) {
                    noThrow++;
                    end(l, op, tick);
                    return false;
                }
                staff.moveFiring(s, bot, sl.front, staff.run(), face, tick, "steps out before the slit to throw a grenade in", OUT_NEAR * 0.5);
                // thrown the moment it is there (near enough the cell's middle for the throw worked out from it)
                V out = mid(vec, sl.front, 0);
                double dx = bot.body.x() - vec.x(out), dz = bot.body.z() - vec.z(out);
                if (dx * dx + dz * dz > OUT_NEAR * OUT_NEAR || op.ready == null) return true;
                AiGrenadesBase.Throw<V> ready = (AiGrenadesBase.Throw<V>) op.ready;
                // its own there now as when it was worked out: none come near the burst since (going in at the back)
                VoxelRay.Source vs = staff.voxels(level);
                if (!safe(staff, op, level, vs, bot.body, ready.burst())) {
                    noThrow++;
                    end(l, op, tick);
                    return false;
                }
                // the hand put before the slit, on its middle line (a slit is a block wide: from the hand a quarter block to
                // the right, as a grenade leaves it, the stick hits its side and bursts in it, at the wall), turned from
                // there to the burst worked out
                V b = ready.burst(), f = vec.make(sl.fx, sl.y + 1.5, sl.fz);
                double ax = sl.aim.x() - vec.x(f), az = sl.aim.z() - vec.z(f), al = Math.sqrt(ax * ax + az * az);
                ax /= al;
                az /= al;
                double along = (bot.body.x() - vec.x(out)) * ax + (bot.body.z() - vec.z(out)) * az;
                double hx = vec.x(out) + ax * along, hz = vec.z(out) + az * along;
                float yaw = (float) Math.toDegrees(Math.atan2(vec.z(b) - hz, vec.x(b) - hx)) - 90F;
                AiGrenadesBase.Throw<V> t = new AiGrenadesBase.Throw<>(yaw, ready.pitch(), b, ready.share());
                Body thrown = staff.threwInto(s, bot, level, t, false, tick);
                control.place(thrown, hx, thrown.y(), hz);
                control.oldPosAndRot(thrown);
                op.fragId = thrown.id();
                frags++;
                phase(op, WAIT, tick);
                return true;
            }
            case WAIT -> {
                Body g = staff.entities(level).byId(op.fragId);
                if (g != null && !g.removed()) op.at = staff.position(g);
                if (g == null || g.removed() || tick - op.phaseAt > AiGrenadesBase.FUSE + 10) {
                    V burst = ((AiGrenadesBase.Throw<V>) op.ready).burst();
                    V at = (V) op.at;
                    lastBurst = String.format(java.util.Locale.ROOT, "planned %.1f %.1f %.1f, last seen %s", vec.x(burst), vec.y(burst), vec.z(burst),
                            at == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", vec.x(at), vec.y(at), vec.z(at)));
                    end(l, op, tick);
                    return false;
                }
                staff.moveFiring(s, bot, op.side, staff.run(), face, tick, "back beside the slit, its grenade in", 0.6);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** its players: a buffer, grown when short (EntityView.players' -(n)) */
    private static Body[] PLAYERS = new Body[16];

    /**
     * Whether a burst here harms none of the thrower's own: in the bunker's room; the thrower back at its place beside
     * the slit, all of it behind the wall from there; any other of its side out of the reach its blast hurts in
     * (HE_HURTS) or behind blocks (and held there till the burst: holds).
     */
    static <B extends AiBotBase, S, V> boolean safe(Throws<B, S, V> staff, Op op, Object level, VoxelRay.Source src, Body thrower, V b) {
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        double bx = vec.x(b), by = vec.y(b), bz = vec.z(b);
        if (op.plan.room(PosLong.block(GameMath.floor(bx), op.slit.y, GameMath.floor(bz))) == AiRooms.OUTSIDE) return false;
        if (!shielded(src, op.side, thrower, bx, by, bz)) return false;
        double s2 = HE_HURTS * HE_HURTS;
        for (AiBotBase o : AiBotsBase.bots(level)) {
            if (o.body == thrower || !o.body.alive() || !AiTeamsBase.own(thrower, o.body)) continue;
            if (distanceToSqr(o.body, bx, by, bz) < s2 && !AiGrenadesBase.shielded(src, o.body.x(), o.body.y(), o.body.z(), o.body.bbHeight(), bx, by, bz)) return false;
        }
        EntityView view = staff.entities(level);
        int n = view.players(PLAYERS);
        if (n < 0) {
            PLAYERS = new Body[-n * 2];
            n = view.players(PLAYERS);
        }
        try {
            for (int i = 0; i < n; i++) {
                Body p = PLAYERS[i];
                if (!p.spectator() && p.alive() && AiTeamsBase.own(thrower, p) && distanceToSqr(p, bx, by, bz) < s2
                        && !AiGrenadesBase.shielded(src, p.x(), p.y(), p.z(), p.bbHeight(), bx, by, bz)) return false;
            }
        } finally {
            java.util.Arrays.fill(PLAYERS, 0, n, null);
        }
        return true;
    }

    private static boolean shielded(VoxelRay.Source src, long cell, Body m, double bx, double by, double bz) {
        return AiGrenadesBase.shielded(src, PosLong.blockX(cell) + 0.5, PosLong.blockY(cell), PosLong.blockZ(cell) + 0.5, m.height(Stance.STAND), bx, by, bz, false);
    }

    /**
     * Another of the side of a thrower at a slit whose grenade is in, not burst yet (not the thrower, nor one of an
     * entry or a way down a shaft going on): in the reach its blast hurts in, all of it behind blocks from the burst
     * where it stands, in no slit's wedge (there it steps aside: aside). It stays there till the burst, as by an
     * entry's grenade (AiEntry.holds); in the open there it runs (keeps, AiSoldier.dodge).
     */
    @SuppressWarnings("unchecked")
    static <B extends AiBotBase, S, V> boolean holds(Throws<B, S, V> staff, B bot, Object level, long gameTime) {
        PerLevelBase l = LEVELS.get(level);
        if (l == null || l.ops.isEmpty()) return false;
        Op op = l.ops.get(AiSquadsBase.teamOf(bot));
        if (op == null || op.phase != WAIT || op.thrower == bot || staff.entryGoing(bot, level) || staff.hatchGoing(bot)) return false;
        Body g = staff.entities(level).byId(op.fragId);
        if (g == null || g.removed()) return false;
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        V b = (V) AiGrenadesBase.predicted(level, g);
        if (b == null && op.ready != null) b = ((AiGrenadesBase.Throw<V>) op.ready).burst();
        if (b == null) return false;
        Body m = bot.body;
        double bx = vec.x(b), by = vec.y(b), bz = vec.z(b);
        return distanceToSqr(m, bx, by, bz) < HE_HURTS * HE_HURTS && AiGrenadesBase.shielded(staff.voxels(level), m.x(), m.y(), m.z(), m.bbHeight(), bx, by, bz)
                && !inWedge(staff, l, level, bot, gameTime);
    }

    /** whether this is its side's grenade in through a slit and it the thrower (back beside the slit) or out of its harm: it does not run */
    static <V> boolean keeps(Object level, AiBotBase bot, int grenade, V burst, VoxelRay.Source src, AiGrenadesBase.Vectors<V> vec) {
        PerLevelBase l = LEVELS.get(level);
        if (l == null) return false;
        double bx = vec.x(burst), by = vec.y(burst), bz = vec.z(burst);
        for (Op op : l.ops.values()) {
            if (op.fragId != grenade) continue;
            if (op.thrower == bot)
                return distanceToSqr(bot.body, PosLong.blockX(op.side) + 0.5, PosLong.blockY(op.side) + 0, PosLong.blockZ(op.side) + 0.5) < 0.5
                        && shielded(src, op.side, bot.body, bx, by, bz);
            return distanceToSqr(bot.body, bx, by, bz) >= HE_HURTS * HE_HURTS
                    || AiGrenadesBase.shielded(src, bot.body.x(), bot.body.y(), bot.body.z(), bot.body.bbHeight(), bx, by, bz);
        }
        return false;
    }

    private AiBunkerBase() {
    }
}
