package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiCrossingBase.Report;
import acup.gunfeel.ai.AiCrossingBase.Spot;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N15's check, to go with its cleanup: the former AiCrossing's watch (watch, beginWatch, keep, unwatch, look,
 * lookAcross, wet, toward, across, place, centre, banks, swim, line), word for word, run dry on its own copy of the
 * level's watches: in a crossing is asked of the version's staff (26.2's PerLevel.of, as before), the staff told of a
 * report goes to a journal, a dry way searched is core's answer given again (asked for the same cells), the scout's
 * move is kept (its cell and the far bank) instead of made.
 */
final class AiCrossOld {
    static final class Watch {
        final String team;
        final int id;
        final java.util.Set<Integer> foes = new java.util.HashSet<>();
        final long near, far;
        final double ux, uz;
        final List<AiBot> members = new ArrayList<>();
        final Map<AiBot, List<Long>> scouts = new HashMap<>();
        final List<Spot> spots = new ArrayList<>();
        long made;
        long last = Long.MIN_VALUE;
        @Nullable Report report;

        Watch(String team, int id, long near, long far, double ux, double uz, long tick) {
            this.team = team;
            this.id = id;
            this.near = near;
            this.far = far;
            this.ux = ux;
            this.uz = uz;
            this.made = tick;
        }
    }

    /** a dry way core searched: what it asked, what it found */
    record Found(long start, long end, int nodes, PathSearch.Result result) {
    }

    static final class PerLevel {
        final List<Watch> watches = new ArrayList<>();
        final Int2ObjectOpenHashMap<Watch> watching = new Int2ObjectOpenHashMap<>();
        final Map<String, Long> dryWay = new HashMap<>();
    }

    static PerLevel l = new PerLevel();
    static AiCrossingBase.Staff<AiBot> staff;
    static ServerLevel lv;
    static final List<String> journal = new ArrayList<>();
    static List<Found> finds = List.of();
    static int findAt;
    static @Nullable String findDiffers;
    static int watches, scouted, found;
    /** the scout's move, as the former code made it: the cell, the far bank; NONE: none */
    static long movedTo = Long.MIN_VALUE, movedFar;

    static final double NEAR = 64;
    static final int SWIMS = 3, SQUAD = 3;
    static final int LOOK = 10, LOOK_FAR = 40, OUT_OF_SIGHT = 100;
    static final int DRY_KEEP = 200, DRY_NODES = 3000;
    static final double JOIN = 32;
    static final double SLANT = 1;
    static final int BAND = 4, FAN = 30, SCOUT_BACK = 10, SCOUT_STEP = 12, SCOUT_POINTS = 2, NARROW = 8, FRESH = 1200, WATCH_MAX = 2400, KNOWN = 1200;

    private AiCrossOld() {
    }

    /** the former PathSearch.find(map, start, end, 1.5, nodes, Cost.NONE, true): core's answer, if it asked the same */
    private static PathSearch.Result find(TacticalMap map, long start, long end, int nodes) {
        String asked = "find " + BlockPos.of(start) + " to " + BlockPos.of(end) + " in " + nodes;
        if (findAt < finds.size()) {
            Found f = finds.get(findAt++);
            if (f.start() == start && f.end() == end && f.nodes() == nodes) return f.result();
            if (findDiffers == null) findDiffers = "the former code's " + (findAt - 1) + "th: " + asked + "; core's: find " + BlockPos.of(f.start()) + " to " + BlockPos.of(f.end()) + " in " + f.nodes();
        } else if (findDiffers == null) findDiffers = "the former code's " + findAt++ + "th: " + asked + "; core asked " + finds.size();
        else findAt++;
        return PathSearch.find(map, start, end, 1.5, nodes, PathSearch.Cost.NONE, true);
    }

    private static void reported(String team) {
        journal.add("reported " + team);
    }

    private static boolean inCrossing(AiBot b) {
        return staff.inCrossing(lv, b);
    }

    // ------------------------------------------------------------------ the former code, word for word

    /** at its bank without an order: no swim (dry), a scout along the bank; a watch begun if a foe is across */
    static boolean watch(AiBot bot, ServerLevel level, long tick) {
        Watch w = l.watching.get(bot.mob.getId());
        if (w == null) w = beginWatch(l, bot, level, tick);
        if (w == null) return false;
        if (w.last != tick) {
            w.last = tick;
            if (!keep(l, w, level, tick)) return false;
        }
        List<Long> points = w.scouts.get(bot);
        if (points == null || points.isEmpty()) return false;
        // shot at on its way along the bank: no more of it, it fights as it will
        if (AiWater.underFire(bot, tick)) {
            w.scouts.remove(bot);
            return false;
        }
        long to = points.get(0);
        if (bot.mover.goalIs(to) && (bot.mover.arrived() || bot.mover.failed())) {
            if (bot.mover.arrived()) look(w, TacticalMap.of(level), to, tick);
            points.remove(0);
            if (points.isEmpty()) {
                w.scouts.remove(bot);
                return false;
            }
            to = points.get(0);
        }
        movedTo = to;
        movedFar = w.far;
        return true;
    }

    private static @Nullable Watch beginWatch(PerLevel l, AiBot bot, ServerLevel level, long tick) {
        if ((tick + bot.mob.getId()) % LOOK != 0 || AiWater.swims(bot.mob)) return null;
        AiSquads.Squad sq = AiSquads.of(bot);
        if (sq == null || sq.bots.size() < SQUAD) return null;
        TacticalMap map = TacticalMap.of(level);
        Vec3 pos = bot.mob.position();
        String team = AiSquads.team(bot);
        long[] banks = null;
        TargetMemory.Contact c = bot.memory.contact(bot.memory.focusId);
        if (c != null && bot.mob.distanceToSqr(c.x, c.y, c.z) <= NEAR * NEAR) {
            Vec3 foe = place(c);
            long[] path = bot.mover.path();
            if (path.length > 0 && toward(pos, centre(path[path.length - 1]), foe)) banks = banks(map, path);
            if (banks == null && bot.mover.refused() && (bot.mover.failed() || bot.mover.noWay()) && bot.mover.goal() != Long.MIN_VALUE
                    && toward(pos, centre(bot.mover.goal()), foe)) banks = line(map, pos, foe);
            if (banks != null && !across(banks, foe)) banks = null;
        }
        if (banks == null && (tick + bot.mob.getId()) % LOOK_FAR == 0)
            for (TargetMemory.Contact o : bot.memory.contacts()) {
                if (o.state == TargetMemory.State.VISIBLE || o.state == TargetMemory.State.GLIMPSED || tick - o.lostTick < OUT_OF_SIGHT || tick - o.lostTick > KNOWN) continue;
                if (bot.mob.distanceToSqr(o.lostX, o.lostY, o.lostZ) > NEAR * NEAR || l.dryWay.containsKey(team + ":" + o.id)) continue;
                long[] b = line(map, pos, place(o));
                if (b == null) continue;
                long start = PathSearch.snap(map, pos.x, pos.y, pos.z);
                if (start != PathSearch.NONE && find(map, start, b[1], DRY_NODES).reached) {
                    l.dryWay.put(team + ":" + o.id, tick + DRY_KEEP);
                    continue;
                }
                banks = b;
                c = o;
                break;
            }
        if (banks == null || c == null) return null;
        for (Watch w : l.watches)
            if (w.team.equals(team) && w.far != 0 && centre(w.near).distanceToSqr(centre(banks[0])) < JOIN * JOIN) {
                w.foes.add(c.id);
                for (AiBot b : sq.bots) if (AiSquads.live(b) && !w.members.contains(b) && !inCrossing(b) && !l.watching.containsKey(b.mob.getId())) {
                    w.members.add(b);
                    l.watching.put(b.mob.getId(), w);
                }
                return l.watching.get(bot.mob.getId());
            }
        long near = banks[0], far = banks[1];
        double dx = BlockPos.getX(far) - BlockPos.getX(near), dz = BlockPos.getZ(far) - BlockPos.getZ(near), d = Math.hypot(dx, dz);
        if (d < 1) return null;
        Watch w = new Watch(team, bot.mob.getId(), near, far, dx / d, dz / d, tick);
        w.foes.add(c.id);
        for (AiBot b : sq.bots) {
            if (!AiSquads.live(b) || inCrossing(b) || l.watching.containsKey(b.mob.getId())) continue;
            w.members.add(b);
            l.watching.put(b.mob.getId(), w);
        }
        if (w.members.isEmpty()) return null;
        double vx = -w.uz, vz = w.ux;
        int way = 0;
        for (AiBot b : w.members) {
            if (way >= 2) break;
            if (AiSquads.base(b) || AiMarksman.is(b)) continue;
            int sign = way++ == 0 ? 1 : -1;
            List<Long> pts = new ArrayList<>();
            PathSearch.Reader r = new PathSearch.Reader(map);
            for (int k = 1; k <= SCOUT_POINTS; k++) {
                long cell = PathSearch.NONE;
                for (int back = 2; back <= 2 + SCOUT_BACK && cell == PathSearch.NONE; back++) {
                    long q = PathSearch.snap(r, BlockPos.getX(near) + 0.5 - w.ux * back + vx * sign * k * SCOUT_STEP, BlockPos.getY(near),
                            BlockPos.getZ(near) + 0.5 - w.uz * back + vz * sign * k * SCOUT_STEP);
                    if (q != PathSearch.NONE && !wet(r, q)) cell = q;
                }
                if (cell != PathSearch.NONE) pts.add(cell);
            }
            if (!pts.isEmpty()) w.scouts.put(b, pts);
        }
        look(w, map, near, tick);
        l.watches.add(w);
        watches++;
        return w;
    }

    private static boolean keep(PerLevel l, Watch w, ServerLevel level, long tick) {
        w.members.removeIf(b -> !AiSquads.live(b) || inCrossing(b));
        w.scouts.keySet().removeIf(b -> !w.members.contains(b));
        boolean known = false;
        for (AiBot b : w.members)
            for (int id : w.foes) {
                TargetMemory.Contact c = b.memory.contact(id);
                known |= c != null && (c.state == TargetMemory.State.VISIBLE || c.state == TargetMemory.State.GLIMPSED || tick - c.lostTick <= KNOWN);
            }
        if (w.members.isEmpty() || !known) {
            unwatch(l, w);
            return false;
        }
        if (tick - w.made > WATCH_MAX) w.made = tick;
        boolean news = w.report == null;
        if (news || tick - w.report.tick() >= LOOK_FAR) w.report = new Report(w.id, tick, BlockPos.getX(w.near) + 0.5, BlockPos.getZ(w.near) + 0.5,
                w.foes.stream().mapToInt(Integer::intValue).toArray(), List.copyOf(w.spots));
        if (news) reported(w.team);
        return true;
    }

    private static void unwatch(PerLevel l, Watch w) {
        l.watches.remove(w);
        for (var it = l.watching.int2ObjectEntrySet().iterator(); it.hasNext(); ) if (it.next().getValue() == w) it.remove();
    }

    private static void look(Watch w, TacticalMap map, long from, long tick) {
        scouted++;
        double vx = -w.uz, vz = w.ux;
        for (int o = -BAND; o <= BAND; o += 2) {
            long c = BlockPos.asLong((int) Math.floor(BlockPos.getX(from) + 0.5 + vx * o), BlockPos.getY(from), (int) Math.floor(BlockPos.getZ(from) + 0.5 + vz * o));
            if (lookAcross(w, map, c)) return;
        }
    }

    private static boolean lookAcross(Watch w, TacticalMap map, long from) {
        PathSearch.Reader r = new PathSearch.Reader(map);
        double width = Math.hypot(BlockPos.getX(w.far) - BlockPos.getX(w.near), BlockPos.getZ(w.far) - BlockPos.getZ(w.near));
        Vec3 a = new Vec3(BlockPos.getX(from) + 0.5 - w.ux * 3, BlockPos.getY(from), BlockPos.getZ(from) + 0.5 - w.uz * 3);
        Vec3 b = new Vec3(a.x + w.ux * (width + 10), a.y, a.z + w.uz * (width + 10));
        long[] banks = null;
        double across = Double.MAX_VALUE;
        boolean straightDry = false;
        for (int deg = -FAN; deg <= FAN; deg += FAN / 3) {
            double rad = Math.toRadians(deg), cx = w.ux * Math.cos(rad) - w.uz * Math.sin(rad), cz = w.ux * Math.sin(rad) + w.uz * Math.cos(rad);
            long[] k = line(map, a, new Vec3(a.x + cx * (width + 10), a.y, a.z + cz * (width + 10)));
            if (k == null) {
                if (deg == 0) straightDry = true;
                continue;
            }
            double d = Math.hypot(BlockPos.getX(k[1]) - BlockPos.getX(k[0]), BlockPos.getZ(k[1]) - BlockPos.getZ(k[0]));
            if (d < across) {
                across = d;
                banks = k;
            }
        }
        Spot spot = null;
        if (banks != null && across - 1 <= NARROW + SLANT)
            spot = new Spot((BlockPos.getX(banks[0]) + BlockPos.getX(banks[1])) / 2.0 + 0.5, (BlockPos.getZ(banks[0]) + BlockPos.getZ(banks[1])) / 2.0 + 0.5, CrossingKind.SWIM);
        else if (straightDry && banks != null) {
            long start = PathSearch.snap(r, a.x, a.y, a.z), end = PathSearch.snap(r, b.x, b.y, b.z);
            if (start != PathSearch.NONE && end != PathSearch.NONE) {
                PathSearch.Result p = find(map, start, end, DRY_NODES);
                long last = p.cells.length == 0 ? PathSearch.NONE : p.cells[p.cells.length - 1];
                boolean over = last != PathSearch.NONE
                        && (BlockPos.getX(last) - BlockPos.getX(w.near)) * w.ux + (BlockPos.getZ(last) - BlockPos.getZ(w.near)) * w.uz > width;
                if (p.reached && over && p.cells.length <= (width + 10) * 2) {
                    boolean wet = false;
                    for (long c : p.cells) wet |= wet(r, c);
                    spot = new Spot(BlockPos.getX(from) + 0.5 + w.ux * (width / 2 + 3), BlockPos.getZ(from) + 0.5 + w.uz * (width / 2 + 3), wet ? CrossingKind.FORD : CrossingKind.BRIDGE);
                }
            }
        }
        if (spot == null) return false;
        for (Spot o : w.spots) if (Math.hypot(o.x() - spot.x(), o.z() - spot.z()) < 4) return true;
        w.spots.add(spot);
        found++;
        w.report = null;
        return true;
    }

    private static boolean wet(PathSearch.Reader r, long cell) {
        int x = BlockPos.getX(cell), y = BlockPos.getY(cell), z = BlockPos.getZ(cell);
        return r.has(x, y, z) && (r.flags(x, y, z) & (SectionCells.SWIM | SectionCells.WATER)) != 0;
    }

    private static boolean toward(Vec3 from, Vec3 end, Vec3 foe) {
        double a = Math.hypot(from.x - foe.x, from.z - foe.z), b = Math.hypot(end.x - foe.x, end.z - foe.z);
        return b < a - 4;
    }

    private static boolean across(long[] banks, Vec3 foe) {
        return centre(banks[1]).distanceToSqr(foe) < centre(banks[0]).distanceToSqr(foe);
    }

    private static Vec3 place(TargetMemory.Contact c) {
        return c.state == TargetMemory.State.VISIBLE ? new Vec3(c.x, c.y, c.z) : new Vec3(c.lostX, c.lostY, c.lostZ);
    }

    static Vec3 centre(long cell) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + 1.1, BlockPos.getZ(cell) + 0.5);
    }

    static long @Nullable [] banks(CellSource src, long[] path) {
        PathSearch.Reader r = new PathSearch.Reader(src);
        for (int i = 1; i < path.length; i++) {
            if (!swim(r, path[i])) continue;
            int j = i;
            while (j < path.length && swim(r, path[j])) j++;
            if (j - i >= SWIMS && j < path.length) return new long[] {path[i - 1], path[j]};
            i = j;
        }
        return null;
    }

    private static boolean swim(PathSearch.Reader r, long cell) {
        int x = BlockPos.getX(cell), y = BlockPos.getY(cell), z = BlockPos.getZ(cell);
        return r.has(x, y, z) && (r.flags(x, y, z) & SectionCells.SWIM) != 0;
    }

    static long @Nullable [] line(CellSource src, Vec3 from, Vec3 to) {
        PathSearch.Reader r = new PathSearch.Reader(src);
        double dx = to.x - from.x, dz = to.z - from.z, d = Math.hypot(dx, dz);
        long last = PathSearch.NONE, start = PathSearch.NONE;
        int run = 0;
        double y = from.y;
        for (double t = 0; t <= d; t += 1) {
            long cell = PathSearch.snap(r, from.x + dx * t / d, y, from.z + dz * t / d);
            if (cell == PathSearch.NONE) {
                cell = PathSearch.snap(r, from.x + dx * t / d, y - 2, from.z + dz * t / d);
                if (cell == PathSearch.NONE) continue;
            }
            if (cell == last) continue;
            boolean sw = swim(r, cell);
            if (sw) {
                if (run == 0) start = last;
                run++;
            } else {
                if (run >= SWIMS && start != PathSearch.NONE) return new long[] {start, cell};
                run = 0;
            }
            y = BlockPos.getY(cell);
            last = cell;
        }
        return null;
    }
}
