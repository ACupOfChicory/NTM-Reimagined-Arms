package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameMath;
import acup.gunfeel.LevelMap;
import acup.gunfeel.PosLong;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/**
 * Looking for a target lost in a building, room after room (26.2's AiClearing, stage 4.5d). The ones of a side that go
 * after it share one list of the building's rooms (AiRooms): a room is checked when every cell of it has been looked
 * at by one of them (or walked to), and no one goes back into it; the two that go after it take a room together, then
 * the next. A soldier goes for the cell of its room nearest to it that no one has seen yet, so it looks in from the
 * doorway first and steps in for the corners. Into a room none of them is in yet, through a doorway, they go as into
 * the first one (AiEntry, with aiEntry on): beside the opening on the near side, then in together, each to its own
 * side. With every room checked they search as before, outside the building. A trench is searched so as well, its
 * stretches as rooms (AiTrenches).
 */
public final class AiClearingBase {
    /** what a sweep asks of the version */
    interface Staff<B extends AiBotBase, V> {
        /** 26.2: TacticalMap.of */
        CellSource map(Object level);
        /** 26.2: AiBots.voxels */
        VoxelRay.Source voxels(Object level);
        AiGrenadesBase.Vectors<V> vectors();
        /** 26.2: AiEntry.on() */
        boolean entryOn();
        /** whether it is in SEARCH, just that (26.2: a soldier whose mode is SEARCH; not searching(), which leaves out one stuck on its way up) */
        boolean inSearch(B bot);
        /** the building (or trench) the cell is in; 26.2: AiTrenches.place */
        AiRooms.@Nullable Plan place(CellSource map, long cell);
        /** to the cell, no costs, at a run (26.2: mover.costs(NONE), goTo(cell, radius, AiSoldier.RUN)) */
        void go(B bot, long cell, double radius);
        /** its gun held up close till then (stackUntil) */
        void stack(B bot, long until);
    }

    /** the stands: sweeps begun, rooms checked, stacks gone in from */
    public static int sweeps, checks, stacks;
    /** off only for the stands' "before": no stacking up beside a doorway inside the building */
    public static boolean stack = true;

    public static final long NONE = Long.MIN_VALUE;
    /** the most that take one room (no more than AiSquads.HUNTERS go after one target, so the two go room after room together) */
    static final int PAIR = 2;
    /** the building is read again for a side and a target this often at most; a sweep is let go after this; ticks */
    static final int AGAIN = 100, SWEEP_MAX = 2400;
    /** cells of a room a soldier looks at in one thought */
    static final int RAYS = 16;
    /** a cell this near is seen whichever way the soldier looks, blocks */
    static final double NEXT = 1.5;
    /** a room's worth in blocks of way: one more room to go through, a room one of its side is in already */
    static final double HOP = 12, JOIN = 6;

    static final int STACK = 0, GO = 1, OVER = 2;

    /** the going into one room through a doorway: who goes, their places beside it out and in, what they look at */
    static final class Entry<B, V> {
        int phase = STACK;
        long phaseAt;
        long[] slots = {}, inner = {};
        final List<B> members = new ArrayList<>(2), done = new ArrayList<>(2);
        final V door;

        Entry(V door) {
            this.door = door;
        }
    }

    static final class Sweep<B, V> {
        AiRooms.@Nullable Plan plan;
        long made, nextPlan, lost;
        /** per room: its cells, those not seen yet first; how many are not; checked */
        long[][] cells = {};
        int[] left = {};
        boolean[] checked = {};
        /** per room: one of the side has been in it; the going into it (null: none yet, or not through a doorway) */
        boolean[] entered = {};
        @Nullable Entry<B, V>[] entries = newEntries(0);
        /** per room: where the next look goes on from; rooms checked so far */
        int[] at = {};
        int done;
        /** who has which room, where it goes in it, how many rooms were checked when it last had no room to take */
        final Map<B, Integer> rooms = new IdentityHashMap<>();
        final Map<B, Long> goals = new IdentityHashMap<>();
        final Map<B, Integer> told = new IdentityHashMap<>();
    }

    @SuppressWarnings("unchecked")
    static <B, V> @Nullable Entry<B, V>[] newEntries(int n) {
        return new Entry[n];
    }

    static final LevelMap<Map<Long, Sweep<?, ?>>> SWEEPS = new LevelMap<>();

    @SuppressWarnings({"unchecked", "rawtypes"})
    static <B, V> @Nullable Map<Long, Sweep<B, V>> sweepsOf(Object level) {
        return (Map) SWEEPS.get(level);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static <B, V> Map<Long, Sweep<B, V>> sweepsMade(Object level) {
        return (Map) SWEEPS.computeIfAbsent(level, l -> new HashMap<>());
    }

    /** a check of step (the stands, with its cleanup) */
    interface ClearCheck {
        <B extends AiBotBase, V> long step(Staff<B, V> staff, B bot, Object level, TargetMemory.Contact c, LongOpenHashSet cleared, long tick);
    }

    static @Nullable ClearCheck check;

    private AiClearingBase() {
    }

    public static void forget(Object level) {
        SWEEPS.remove(level);
    }

    /**
     * Whether the sweep of the building where the target was lost is over for good: no building there, or every room
     * of it checked. False also with no sweep made yet, or one made before the target was lost there (NONE from step
     * may be for a moment only: the rooms left have their two).
     */
    static boolean over(AiBotBase bot, Object level, TargetMemory.Contact c) {
        Map<Long, Sweep<AiBotBase, Object>> all = sweepsOf(level);
        Sweep<AiBotBase, Object> s = all == null ? null : all.get(key(bot, c.id));
        if (s == null || c.lostTick > s.made) return false;
        if (s.plan == null) return true;
        for (boolean checked : s.checked) if (!checked) return false;
        return true;
    }

    static long key(AiBotBase bot, int target) {
        return (long) AiSquadsBase.teamOf(bot).hashCode() << 32 | target & 0xFFFFFFFFL;
    }

    static long cell(double x, double y, double z) {
        return PosLong.block(GameMath.floor(x), GameMath.floor(y + 0.2), GameMath.floor(z));
    }

    /**
     * A soldier that goes after a lost target (AiSoldier.search), this tick: the cell it goes to and looks at, or
     * NONE: it searches as before (no building there, every room checked, the rooms left have their two). The cells
     * of the rooms checked go to its own cleared set, so the search as before does not walk them again.
     */
    static <B extends AiBotBase, V> long step(Staff<B, V> staff, B bot, Object level, TargetMemory.Contact c, LongOpenHashSet cleared, long tick) {
        ClearCheck k = check;
        if (k != null) return k.step(staff, bot, level, c, cleared, tick);
        return stepOf(staff, bot, level, c, cleared, tick);
    }

    static <B extends AiBotBase, V> long stepOf(Staff<B, V> staff, B bot, Object level, TargetMemory.Contact c, LongOpenHashSet cleared, long tick) {
        try {
            return sweep(staff, bot, level, c, cleared, tick);
        } catch (RuntimeException e) {
            // a fault in a sweep does not stop the server: the sweep is put aside (one with no building, none made
            // again for a while), the soldier searches as before; a line in the debug log
            long lost = cell(c.lostX, c.lostY, c.lostZ);
            AiRooms.fault("searching a building", lost, e);
            Sweep<B, V> none = new Sweep<>();
            none.made = tick;
            none.nextPlan = tick + AGAIN;
            none.lost = lost;
            AiClearingBase.<B, V>sweepsMade(level).put(key(bot, c.id), none);
            return NONE;
        }
    }

    private static final double[] EYE = new double[3], VIEW = new double[3];

    private static <B extends AiBotBase, V> long sweep(Staff<B, V> staff, B bot, Object level, TargetMemory.Contact c, LongOpenHashSet cleared, long tick) {
        Map<Long, Sweep<B, V>> all = sweepsMade(level);
        long key = key(bot, c.id), lost = cell(c.lostX, c.lostY, c.lostZ);
        Sweep<B, V> s = all.get(key);
        // seen again since the sweep began: where it has been looked for tells nothing now. No building where the one
        // that began it lost the target: there may be one where this one did
        boolean stale = s != null && (c.lostTick > s.made || s.plan == null && lost != s.lost && tick >= s.nextPlan);
        if (s == null || stale || tick - s.made > SWEEP_MAX) {
            if (all.size() > 64) all.values().removeIf(o -> tick - o.made > SWEEP_MAX);
            s = make(staff, level, c, lost, tick);
            all.put(key, s);
        }
        AiRooms.Plan plan = s.plan;
        if (plan == null) return NONE;
        Map<B, Integer> has = s.rooms;
        has.keySet().removeIf(b -> b != bot && !sweeps(staff, b, c.id));
        s.goals.keySet().removeIf(b -> !has.containsKey(b));
        s.told.keySet().removeIf(b -> b != bot && !AiSquadsBase.alive(b));

        long here = cell(bot.body.x(), bot.body.y(), bot.body.z());
        int in = plan.room(here);
        Integer mine = s.rooms.get(bot);
        // what it sees of the room it is in and of its own
        bot.body.eye(EYE);
        double ex = EYE[0], ey = EYE[1], ez = EYE[2];
        VoxelRay.Source voxels = staff.voxels(level);
        bot.body.view(1F, VIEW);
        double vx = VIEW[0], vy = VIEW[1], vz = VIEW[2];
        double cone = Math.cos(Math.toRadians(bot.profile.fov() / 2));
        if (in >= 0) {
            s.entered[in] = true;
            look(s, in, ex, ey, ez, vx, vy, vz, cone, voxels);
        }
        if (mine != null && mine != in) look(s, mine, ex, ey, ez, vx, vy, vz, cone, voxels);
        // the cell it went to, reached (or not to be reached): looked at
        Long goal = s.goals.get(bot);
        if (goal != null && mine != null && bot.mover().goalIs(goal) && (bot.mover().arrived() || bot.mover().failed())) seen(s, mine, goal);

        if (mine == null || s.checked[mine]) {
            s.rooms.remove(bot);
            s.goals.remove(bot);
            mine = pick(staff, s, plan, bot, in, c.id);
            if (mine == null) {
                // the rooms checked are not walked again by the search as before
                if (s.told.getOrDefault(bot, -1) != s.done) {
                    s.told.put(bot, s.done);
                    for (int r = 0; r < s.cells.length; r++) if (s.checked[r]) for (long cell : s.cells[r]) cleared.add(cell);
                }
                return NONE;
            }
            s.rooms.put(bot, mine);
            goal = null;
        }
        long place = enter(staff, s, plan, bot, mine, in, tick);
        if (place != NONE) {
            s.goals.remove(bot);
            return place;
        }
        // the nearest cell of its room no one has seen; the one it goes to already, while no one has
        long[] cells = s.cells[mine];
        boolean keep = false;
        if (goal != null) for (int i = 0; i < s.left[mine] && !keep; i++) keep = cells[i] == goal;
        if (!keep) {
            double best = Double.MAX_VALUE;
            for (int i = 0; i < s.left[mine]; i++) {
                double dx = PosLong.blockX(cells[i]) + 0.5 - bot.body.x(), dy = PosLong.blockY(cells[i]) - bot.body.y(), dz = PosLong.blockZ(cells[i]) + 0.5 - bot.body.z();
                double d = dx * dx + dy * dy * 4 + dz * dz;
                if (d < best) {
                    best = d;
                    goal = cells[i];
                }
            }
            s.goals.put(bot, goal);
        }
        return goal;
    }

    /**
     * Into a room none of its side has been in, from the room next to it through a doorway: its place beside the
     * opening while they gather, its place inside as they go in; NONE: it goes on as it would (no such way, no place
     * left beside it, they are in).
     */
    static <B extends AiBotBase, V> long enter(Staff<B, V> staff, Sweep<B, V> s, AiRooms.Plan plan, B bot, int room, int in, long tick) {
        Entry<B, V> e = s.entries[room];
        if (e == null) {
            if (!stack || !staff.entryOn() || s.entered[room] || in == room) return NONE;
            AiRooms.Way way = null;
            for (AiRooms.Way w : plan.waysOf(room))
                if (w.other(room) == in && w.width <= AiEntryBase.WIDE && w.cells.length > 0 && w.beside(in).length > 0) {
                    way = w;
                    break;
                }
            if (way == null) return NONE;
            long far = room == way.b ? way.cells[0] : way.cells[way.cells.length - 1];
            e = s.entries[room] = new Entry<>(staff.vectors().make(PosLong.blockX(far) + 0.5, PosLong.blockY(far) + 1.1, PosLong.blockZ(far) + 0.5));
            e.phaseAt = tick;
            e.slots = way.beside(in);
            e.inner = way.beside(room);
        }
        if (e.phase == OVER) return NONE;
        final Entry<B, V> entry = e;
        e.members.removeIf(b -> b != bot && (!AiSquadsBase.alive(b) || !Integer.valueOf(room).equals(s.rooms.get(b))));
        if (e.phase == STACK) {
            // one of them in the room some other way: no more waiting at this one
            if (s.entered[room]) {
                e.phase = OVER;
                return NONE;
            }
            boolean all = !e.members.isEmpty();
            for (int i = 0; i < e.members.size(); i++) {
                B b = e.members.get(i);
                all &= b.mover().goalIs(e.slots[i]) && b.mover().arrived();
            }
            if (e.members.isEmpty()) e.phaseAt = tick;
            long waited = tick - e.phaseAt;
            if (all && (e.members.size() >= Math.min(PAIR, e.slots.length) || waited >= AiEntryBase.WAIT_SECOND) || waited >= AiEntryBase.STACK_MAX) {
                stacks++;
                e.phase = GO;
                e.phaseAt = tick;
            }
        } else if (entry.done.containsAll(e.members) || tick - e.phaseAt > AiEntryBase.GO_MAX) {
            e.phase = OVER;
            return NONE;
        }
        if (e.done.contains(bot)) return NONE;
        int i = e.members.indexOf(bot);
        if (i < 0) {
            if (e.phase != STACK || e.members.size() >= e.slots.length) return NONE;
            i = e.members.size();
            e.members.add(bot);
        }
        long to = e.phase == STACK ? e.slots[i] : e.inner.length > 0 ? e.inner[i % e.inner.length] : plan.mid[room];
        if (!bot.mover().goalIs(to)) staff.go(bot, to, e.phase == STACK ? 0.35 : 0.5);
        else if (e.phase == GO && (bot.mover().arrived() || bot.mover().failed())) {
            e.done.add(bot);
            return NONE;
        } else if (e.phase == STACK && bot.mover().arrived()) staff.stack(bot, tick + 5); // at its place: the gun held up close (AiPose.STACK)
        return to;
    }

    /** what a soldier going into a room so (step gave it its place) looks at: the doorway; null: where it goes */
    static <B extends AiBotBase, V> @Nullable V door(B bot, Object level, TargetMemory.Contact c) {
        Map<Long, Sweep<B, V>> all = sweepsOf(level);
        Sweep<B, V> s = all == null ? null : all.get(key(bot, c.id));
        Integer mine = s == null ? null : s.rooms.get(bot);
        Entry<B, V> e = mine == null ? null : s.entries[mine];
        return e != null && e.phase == STACK && e.members.contains(bot) ? e.door : null;
    }

    static <B extends AiBotBase> boolean sweeps(Staff<B, ?> staff, B b, int target) {
        return AiSquadsBase.alive(b) && (b.memory.focusId == target || b.fightsFallen(target)) && staff.inSearch(b);
    }

    static <B extends AiBotBase> int taken(Staff<B, ?> staff, Sweep<B, ?> s, int room, int target) {
        int n = 0;
        for (var e : s.rooms.entrySet()) if (e.getValue() == room && sweeps(staff, e.getKey(), target)) n++;
        return n;
    }

    /** the building where the target was lost: there, or a step or two on the way it was going (lost in the doorway, or just before it) */
    static <B extends AiBotBase, V> Sweep<B, V> make(Staff<B, V> staff, Object level, TargetMemory.Contact c, long lost, long tick) {
        Sweep<B, V> s = new Sweep<>();
        s.made = tick;
        s.nextPlan = tick + AGAIN;
        s.lost = lost;
        CellSource map = staff.map(level);
        AiRooms.Plan plan = staff.place(map, lost);
        double speed = Math.sqrt(c.vx * c.vx + c.vz * c.vz);
        for (int k = 1; k <= 3 && (plan == null || plan.rooms() == 0) && speed >= ExitSpots.MOVING; k++)
            plan = staff.place(map, cell(c.lostX + c.vx / speed * k, c.lostY, c.lostZ + c.vz / speed * k));
        if (plan == null || plan.rooms() == 0) return s;
        s.plan = plan;
        s.cells = plan.cells();
        s.left = new int[s.cells.length];
        s.at = new int[s.cells.length];
        s.checked = new boolean[s.cells.length];
        s.entered = new boolean[s.cells.length];
        s.entries = newEntries(s.cells.length);
        for (int r = 0; r < s.cells.length; r++) s.left[r] = s.cells[r].length;
        sweeps++;
        return s;
    }

    /**
     * RAYS of the room's cells not seen yet, in turn: one before the soldier's eyes (within its field of view, or
     * right next to it) and in plain sight (a target standing in it: its chest) is seen.
     */
    static void look(Sweep<?, ?> s, int room, double ex, double ey, double ez, double vx, double vy, double vz, double cone, VoxelRay.Source voxels) {
        long[] cells = s.cells[room];
        for (int n = Math.min(RAYS, s.left[room]); n > 0 && s.left[room] > 0; n--) {
            int i = (s.at[room]++ & Integer.MAX_VALUE) % s.left[room];
            long c = cells[i];
            double x = PosLong.blockX(c) + 0.5, y = PosLong.blockY(c) + 1.0, z = PosLong.blockZ(c) + 0.5;
            double dx = x - ex, dy = y - ey, dz = z - ez, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > NEXT && (dx * vx + dy * vy + dz * vz) / d < cone) continue;
            if (!VoxelRay.clear(voxels, ex, ey, ez, x, y, z, Voxel.SIGHT)) continue;
            drop(s, room, i);
        }
    }

    static void seen(Sweep<?, ?> s, int room, long cell) {
        long[] cells = s.cells[room];
        for (int i = 0; i < s.left[room]; i++)
            if (cells[i] == cell) {
                drop(s, room, i);
                return;
            }
    }

    /** cell i of the room is seen: behind those that are not; the last one makes the room checked */
    static void drop(Sweep<?, ?> s, int room, int i) {
        long[] cells = s.cells[room];
        int last = --s.left[room];
        long c = cells[i];
        cells[i] = cells[last];
        cells[last] = c;
        if (last == 0 && !s.checked[room]) {
            s.checked[room] = true;
            s.done++;
            checks++;
        }
    }

    /**
     * The room it takes next: not checked, with fewer than two in it; the nearest by the rooms to go through from
     * where it is and the way to its middle, one of its side there already before an empty one (two to a room).
     */
    static <B extends AiBotBase> @Nullable Integer pick(Staff<B, ?> staff, Sweep<B, ?> s, AiRooms.Plan plan, B bot, int in, int target) {
        int rooms = plan.rooms();
        // rooms to go through, from the room it is in, or from outside
        int[] hops = new int[rooms];
        java.util.Arrays.fill(hops, Integer.MAX_VALUE);
        int[] queue = new int[rooms];
        int head = 0, tail = 0;
        if (in >= 0) {
            hops[in] = 0;
            queue[tail++] = in;
        } else for (AiRooms.Way w : plan.ways)
            if (w.b == AiRooms.OUTSIDE && hops[w.a] != 0) {
                hops[w.a] = 0;
                queue[tail++] = w.a;
            }
        while (head < tail) {
            int r = queue[head++];
            for (AiRooms.Way w : plan.ways) {
                if (w.a != r && w.b != r) continue;
                int o = w.other(r);
                if (o < 0 || hops[o] != Integer.MAX_VALUE) continue;
                hops[o] = hops[r] + 1;
                queue[tail++] = o;
            }
        }
        Integer best = null;
        double least = Double.MAX_VALUE;
        for (int r = 0; r < rooms; r++) {
            if (s.checked[r] || hops[r] == Integer.MAX_VALUE) continue;
            int taken = taken(staff, s, r, target);
            if (taken >= PAIR) continue;
            long mid = plan.mid[r];
            double dx = PosLong.blockX(mid) + 0.5 - bot.body.x(), dz = PosLong.blockZ(mid) + 0.5 - bot.body.z();
            double d = Math.sqrt(dx * dx + dz * dz) + hops[r] * HOP - (taken > 0 ? JOIN : 0);
            if (d < least) {
                least = d;
                best = r;
            }
        }
        return best;
    }
}
