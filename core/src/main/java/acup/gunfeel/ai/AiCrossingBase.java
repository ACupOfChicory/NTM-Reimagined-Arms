package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.LevelMap;
import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

/**
 * A squad at its bank of a river with a foe across it and no order to cross (the watch; AiCrossing, stage 6, T7):
 * none of it begins a swim, two of its riflemen go along the bank a way each side looking for a place to cross, and
 * it reports the foe across and the places found to its staff. The banks of a swim on a path or a straight line. The
 * ordered crossing itself (the drill) and a soldier's step at a river: AiCrossingDrillBase. Server thread.
 */
public final class AiCrossingBase {
    /** a foe this near, blocks; this many cells to swim on the way to it, at least; a squad this big, at least */
    static final double NEAR = 64;
    static final int SWIMS = 3, SQUAD = 3;
    /** a soldier looks for a river between it and a foe on its way every this many ticks, out of its sight every LOOK_FAR; a foe out of its sight this long, ticks */
    static final int LOOK = 10, LOOK_FAR = 40, OUT_OF_SIGHT = 100;
    /** a dry way found over to a foe (a bridge, a ford) is not looked for again this long, ticks; the search's cells at most */
    static final int DRY_KEEP = 200, DRY_NODES = 3000;
    /** a crossing or a watch none of whose soldiers came by this long, ticks, is let go */
    static final int STALE = 200;
    /** one joins its side's watch only this near its near bank, blocks */
    static final double JOIN = 32;
    /** the watch at a bank: the scouts' points this far apart along it, so many each way; water this narrow at most is a place to swim; a report is fresh this long, ticks; a watch is let go after */
    static final double SLANT = 1;
    static final int BAND = 4, FAN = 30, SCOUT_BACK = 10, SCOUT_STEP = 12, SCOUT_POINTS = 2, NARROW = 8, FRESH = 1200, WATCH_MAX = 2400, KNOWN = 1200;

    static final long NONE = PathSearch.NONE;

    /** a place to cross a squad found: where (on the river), how */
    public record Spot(double x, double z, CrossingKind kind) {
    }

    /** a squad's report to its staff: a foe across a river, where it is on its bank, the places to cross it found */
    public record Report(int squadId, long tick, double bankX, double bankZ, int[] foeIds, List<Spot> spots) {
    }

    /** an order to cross: at the place (on the near bank), how, and the far bank's rally point */
    public record Task(double crossX, double crossZ, CrossingKind kind, double farX, double farZ) {
    }

    /** what the watch and the drill ask of their version (26.2: AiCrossing.STAFF) */
    public interface Staff<B extends AiBotBase> {
        /** the server setting (AiCrossing.on()) */
        boolean on();

        /** the level's tactical map */
        CellSource map(Object level);

        /** its side's staff told of a report (AiCommander.reported) */
        void reported(Object level, String team);

        /** PathSearch.find(map, start, end, 1.5, nodes, Cost.NONE, true): a dry way */
        PathSearch.Result find(CellSource map, long start, long end, int nodes);

        /** its staff's order to cross (AiCommander.crossing: not a plain read, it lets an order go once past it), or the stands' for its side, or null */
        @Nullable Task task(B b, long tick);

        /** as a scout, along the bank to a cell, looking at the far bank's (moveFiring, WALK, RECON) */
        void scout(B b, long to, long far, long tick);

        /** AiSoldier.crossing: to a cell, at a run or a walk, looking at a place or none */
        void crossing(B b, long cell, boolean run, boolean look, double lookX, double lookY, double lookZ, long tick, String what);

        /** AiSoldier.coverFire: at a place, the fire lifted or not */
        void coverFire(B b, double x, double y, double z, long tick, boolean lifted);

        /** AiSoldier.smokeOver: a smoke grenade thrown at a place now; whether it threw */
        boolean smokeOver(B b, Object level, double x, double y, double z, long tick);

        /** a live foe of its by this id in the level (AiTeams.enemy) */
        boolean liveFoe(Object level, B b, int id);

        /** the tick it last shot (its gunner's), or Long.MIN_VALUE */
        long shotTick(B b);
    }

    /** a squad at its bank with a foe across and no order: who, the foes, the banks, the scouts and their points, what it found */
    static final class Watch<B extends AiBotBase> {
        final String team;
        final int id;
        final Set<Integer> foes = new HashSet<>();
        final long near, far;
        final double ux, uz;
        final List<B> members = new ArrayList<>();
        final Map<B, List<Long>> scouts = new HashMap<>();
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

    static final class PerLevel {
        final List<Watch<?>> watches = new ArrayList<>();
        final Int2ObjectOpenHashMap<Watch<?>> watching = new Int2ObjectOpenHashMap<>();
        /** side:foe with a dry way over found, till when */
        final Map<String, Long> dryWay = new HashMap<>();
        /** the ordered crossings by side and place; who is in which (AiCrossingDrillBase) */
        final Map<String, AiCrossingDrillBase.Op<?>> ops = new HashMap<>();
        final Int2ObjectOpenHashMap<AiCrossingDrillBase.Op<?>> of = new Int2ObjectOpenHashMap<>();
        /** each soldier's last tick under fire */
        final Int2LongOpenHashMap fired = new Int2LongOpenHashMap();
        long swept;
    }

    static final LevelMap<PerLevel> LEVELS = new LevelMap<>();

    /** the stands: watches begun, scouts' points looked from, places found */
    public static int watches, scouted, found;

    private AiCrossingBase() {
    }

    /** the watches let go (the stands) */
    public static void forget(Object level) {
        LEVELS.remove(level);
    }

    static PerLevel per(Object level) {
        return LEVELS.computeIfAbsent(level, k -> new PerLevel());
    }

    /** its watch, or null */
    @SuppressWarnings("unchecked")
    static <B extends AiBotBase> @Nullable Watch<B> watching(Object level, B bot) {
        PerLevel l = LEVELS.get(level);
        return l == null ? null : (Watch<B>) l.watching.get(bot.body.id());
    }

    /** let go of its watch (the setting off) */
    static void unwatchOf(Object level, AiBotBase bot) {
        PerLevel l = per(level);
        Watch<?> w = l.watching.get(bot.body.id());
        if (w != null) unwatch(l, w);
    }

    /** out of its watch: it joins a crossing */
    static void leave(Object level, AiBotBase bot) {
        PerLevel l = per(level);
        Watch<?> w = l.watching.remove(bot.body.id());
        if (w != null) w.members.remove(bot);
    }

    /**
     * Once in STALE ticks a level: the crossings, then the watches none of whose soldiers came by a while (one put in
     * by a report alone: its report no longer fresh), the dry ways out of date, then the fire a while ago.
     * One gate for all of it: a second call in the same tick does nothing.
     */
    static <B extends AiBotBase> void sweep(Staff<B> staff, Object level, long tick) {
        PerLevel l = per(level);
        if (tick - l.swept < STALE) return;
        l.swept = tick;
        AiCrossingDrillBase.sweepOps(l, tick);
        for (Watch<?> w : new ArrayList<>(l.watches))
            if (w.far == 0 ? w.report == null || tick - w.report.tick() > FRESH : w.last != Long.MIN_VALUE && tick - w.last > STALE) unwatch(l, w);
        l.dryWay.values().removeIf(until -> until < tick);
        AiCrossingDrillBase.sweepFired(l, tick);
    }

    /** the side's fresh reports, one a squad at a bank (its staff reads them) */
    public static List<Report> reports(Object level, String team, long now) {
        PerLevel l = LEVELS.get(level);
        List<Report> out = new ArrayList<>();
        if (l == null) return out;
        for (Watch<?> w : l.watches) if (w.team.equals(team) && w.report != null && now - w.report.tick() <= FRESH) out.add(w.report);
        return out;
    }

    /** a report put in (a squad's own; the stands may put one as well) */
    public static <B extends AiBotBase> void report(Staff<B> staff, Object level, String team, Report r) {
        PerLevel l = per(level);
        for (Watch<?> w : l.watches)
            if (w.team.equals(team) && w.id == r.squadId()) {
                w.report = r;
                staff.reported(level, team);
                return;
            }
        Watch<B> w = new Watch<>(team, r.squadId(), PosLong.block((int) Math.floor(r.bankX()), 0, (int) Math.floor(r.bankZ())), 0, 0, 0, r.tick());
        w.report = r;
        l.watches.add(w);
        staff.reported(level, team);
    }

    /**
     * At its bank without an order: a watch begun if a foe is across, kept, and as a scout its next point along the
     * bank. The cell it goes to as a scout (its watch's far bank looked at), or NONE: it fights as it will.
     */
    static <B extends AiBotBase> long watch(Staff<B> staff, B bot, Object level, long tick) {
        PerLevel l = per(level);
        Watch<B> w = watching(level, bot);
        if (w == null) w = beginWatch(staff, l, bot, level, tick);
        if (w == null) return NONE;
        if (w.last != tick) {
            w.last = tick;
            if (!keep(staff, l, w, level, tick)) return NONE;
        }
        List<Long> points = w.scouts.get(bot);
        if (points == null || points.isEmpty()) return NONE;
        // shot at on its way along the bank: no more of it, it fights as it will
        if (AiWaterBase.underFire(bot, tick)) {
            w.scouts.remove(bot);
            return NONE;
        }
        AiMoverBase m = bot.mover();
        long to = points.get(0);
        if (m.goalIs(to) && (m.arrived() || m.failed())) {
            if (m.arrived()) look(w, staff, staff.map(level), to, tick);
            points.remove(0);
            if (points.isEmpty()) {
                w.scouts.remove(bot);
                return NONE;
            }
            to = points.get(0);
        }
        return to;
    }

    /** a watch for its squad, if a foe is across water from it and no dry way over; null if not */
    @SuppressWarnings("unchecked")
    private static <B extends AiBotBase> @Nullable Watch<B> beginWatch(Staff<B> staff, PerLevel l, B bot, Object level, long tick) {
        int id = bot.body.id();
        if ((tick + id) % LOOK != 0 || AiWaterBase.swims(bot.body)) return null;
        AiSquadsBase.Squad<B> sq = AiSquadsBase.squadOf(bot);
        if (sq == null || sq.bots.size() < SQUAD) return null;
        CellSource map = staff.map(level);
        double px = bot.body.x(), py = bot.body.y(), pz = bot.body.z();
        String team = AiSquadsBase.teamOf(bot);
        long[] banks = null;
        AiMoverBase mover = bot.mover();
        TargetMemory.Contact c = bot.memory.contact(bot.memory.focusId);
        // its way to the foe (not to cover or a medic this side) swims; or, kept out of the water, it has no way to it
        if (c != null && distSqr(px, py, pz, c.x, c.y, c.z) <= NEAR * NEAR) {
            boolean seen = c.state == TargetMemory.State.VISIBLE;
            double fx = seen ? c.x : c.lostX, fy = seen ? c.y : c.lostY, fz = seen ? c.z : c.lostZ;
            long[] path = mover.path();
            if (path.length > 0 && toward(px, pz, path[path.length - 1], fx, fz)) banks = banks(map, path);
            if (banks == null && mover.refused() && (mover.failed() || mover.noWay()) && mover.goal() != Long.MIN_VALUE
                    && toward(px, pz, mover.goal(), fx, fz)) banks = line(map, px, py, pz, fx, fy, fz);
            if (banks != null && !across(banks, fx, fy, fz)) banks = null;
        }
        // or a foe out of its sight a while across water, and no dry way over (a bridge, a ford: walked as any way)
        if (banks == null && (tick + id) % LOOK_FAR == 0)
            for (TargetMemory.Contact o : bot.memory.contacts()) {
                if (o.state == TargetMemory.State.VISIBLE || o.state == TargetMemory.State.GLIMPSED || tick - o.lostTick < OUT_OF_SIGHT || tick - o.lostTick > KNOWN) continue;
                if (distSqr(px, py, pz, o.lostX, o.lostY, o.lostZ) > NEAR * NEAR || l.dryWay.containsKey(team + ":" + o.id)) continue;
                // (a VISIBLE contact is passed over above: where it was is where it was lost)
                long[] b = line(map, px, py, pz, o.lostX, o.lostY, o.lostZ);
                if (b == null) continue;
                long start = PathSearch.snap(map, px, py, pz);
                if (start != PathSearch.NONE && staff.find(map, start, b[1], DRY_NODES).reached) {
                    l.dryWay.put(team + ":" + o.id, tick + DRY_KEEP);
                    continue;
                }
                banks = b;
                c = o;
                break;
            }
        if (banks == null || c == null) return null;
        // its side's watch at this bank already: it joins
        for (Watch<?> w : l.watches)
            if (w.team.equals(team) && w.far != 0 && centreDistSqr(w.near, banks[0]) < JOIN * JOIN) {
                w.foes.add(c.id);
                Watch<B> wb = (Watch<B>) w;
                for (B b : sq.bots)
                    if (AiSquadsBase.alive(b) && !wb.members.contains(b) && !l.of.containsKey(b.body.id()) && !l.watching.containsKey(b.body.id())) {
                        wb.members.add(b);
                        l.watching.put(b.body.id(), wb);
                    }
                return (Watch<B>) l.watching.get(id);
            }
        long near = banks[0], far = banks[1];
        double dx = PosLong.blockX(far) - PosLong.blockX(near), dz = PosLong.blockZ(far) - PosLong.blockZ(near), d = Math.hypot(dx, dz);
        if (d < 1) return null;
        Watch<B> w = new Watch<>(team, id, near, far, dx / d, dz / d, tick);
        w.foes.add(c.id);
        for (B b : sq.bots) {
            if (!AiSquadsBase.alive(b) || l.of.containsKey(b.body.id()) || l.watching.containsKey(b.body.id())) continue;
            w.members.add(b);
            l.watching.put(b.body.id(), w);
        }
        if (w.members.isEmpty()) return null;
        // the scouts: two riflemen, one each way along the bank, a point every SCOUT_STEP blocks
        double vx = -w.uz, vz = w.ux;
        int way = 0;
        for (B b : w.members) {
            if (way >= 2) break;
            if (AiSquadsBase.baseOfFire(b) || b.marksman()) continue;
            int sign = way++ == 0 ? 1 : -1;
            List<Long> pts = new ArrayList<>();
            PathSearch.Reader r = new PathSearch.Reader(map);
            for (int k = 1; k <= SCOUT_POINTS; k++) {
                // along the bank, kept out of the water: back from it, away from the far bank, till dry (the way over
                // may be slant to the river, and a point straight along would be in it)
                long cell = PathSearch.NONE;
                for (int back = 2; back <= 2 + SCOUT_BACK && cell == PathSearch.NONE; back++) {
                    long q = PathSearch.snap(r, PosLong.blockX(near) + 0.5 - w.ux * back + vx * sign * k * SCOUT_STEP, PosLong.blockY(near),
                            PosLong.blockZ(near) + 0.5 - w.uz * back + vz * sign * k * SCOUT_STEP);
                    if (q != PathSearch.NONE && !wet(r, q)) cell = q;
                }
                if (cell != PathSearch.NONE) pts.add(cell);
            }
            if (!pts.isEmpty()) w.scouts.put(b, pts);
        }
        // what it sees from where it is: the water straight across
        look(w, staff, map, near, tick);
        l.watches.add(w);
        watches++;
        return w;
    }

    /** the watch goes on: its members alive, a foe still known across; false: let go */
    private static <B extends AiBotBase> boolean keep(Staff<B> staff, PerLevel l, Watch<B> w, Object level, long tick) {
        w.members.removeIf(b -> !AiSquadsBase.alive(b) || l.of.containsKey(b.body.id()));
        w.scouts.keySet().removeIf(b -> !w.members.contains(b));
        boolean known = false;
        for (B b : w.members)
            for (int id : w.foes) {
                TargetMemory.Contact c = b.memory.contact(id);
                known |= c != null && (c.state == TargetMemory.State.VISIBLE || c.state == TargetMemory.State.GLIMPSED || tick - c.lostTick <= KNOWN);
            }
        if (w.members.isEmpty() || !known) {
            unwatch(l, w);
            return false;
        }
        // a long watch, the foe still known: it goes on (no tick between in which one may swim), its look along the bank again
        if (tick - w.made > WATCH_MAX) w.made = tick;
        // the report, fresh: the foe across, where it is, what it found; its staff told at once of a new one (a first, a place found)
        boolean news = w.report == null;
        if (news || tick - w.report.tick() >= LOOK_FAR) w.report = new Report(w.id, tick, PosLong.blockX(w.near) + 0.5, PosLong.blockZ(w.near) + 0.5,
                w.foes.stream().mapToInt(Integer::intValue).toArray(), List.copyOf(w.spots));
        if (news) staff.reported(level, w.team);
        return true;
    }

    static void unwatch(PerLevel l, Watch<?> w) {
        l.watches.remove(w);
        for (var it = l.watching.int2ObjectEntrySet().iterator(); it.hasNext(); ) if (it.next().getValue() == w) it.remove();
    }

    /**
     * From a cell on the bank, a look straight across: no water to swim on the line, and a dry way there over: a
     * bridge or a ford (wet on the way); water NARROW cells or less: a place to swim. Put in its spots, once a place.
     */
    static void look(Watch<?> w, Staff<?> staff, CellSource map, long from, long tick) {
        scouted++;
        // a band along the bank, not one line: the way over it was found along may be slant to the river
        double vx = -w.uz, vz = w.ux;
        for (int o = -BAND; o <= BAND; o += 2) {
            long c = PosLong.block((int) Math.floor(PosLong.blockX(from) + 0.5 + vx * o), PosLong.blockY(from), (int) Math.floor(PosLong.blockZ(from) + 0.5 + vz * o));
            if (lookAcross(w, staff, map, c)) return;
        }
    }

    /** one look straight across from the cell; whether a place was found there */
    private static boolean lookAcross(Watch<?> w, Staff<?> staff, CellSource map, long from) {
        PathSearch.Reader r = new PathSearch.Reader(map);
        double width = Math.hypot(PosLong.blockX(w.far) - PosLong.blockX(w.near), PosLong.blockZ(w.far) - PosLong.blockZ(w.near));
        // a fan of looks across, the way over and up to FAN degrees either side (the way over may be slant): the narrowest water
        double ax = PosLong.blockX(from) + 0.5 - w.ux * 3, ay = PosLong.blockY(from), az = PosLong.blockZ(from) + 0.5 - w.uz * 3;
        double bx = ax + w.ux * (width + 10), by = ay, bz = az + w.uz * (width + 10);
        long[] banks = null;
        double across = Double.MAX_VALUE;
        boolean straightDry = false;
        for (int deg = -FAN; deg <= FAN; deg += FAN / 3) {
            double rad = Math.toRadians(deg), cx = w.ux * Math.cos(rad) - w.uz * Math.sin(rad), cz = w.ux * Math.sin(rad) + w.uz * Math.cos(rad);
            long[] k = line(map, ax, ay, az, ax + cx * (width + 10), ay, az + cz * (width + 10));
            if (k == null) {
                if (deg == 0) straightDry = true;
                continue;
            }
            double d = Math.hypot(PosLong.blockX(k[1]) - PosLong.blockX(k[0]), PosLong.blockZ(k[1]) - PosLong.blockZ(k[0]));
            if (d < across) {
                across = d;
                banks = k;
            }
        }
        Spot spot = null;
        // (a look a little slant measures the water a little wider: SLANT more)
        if (banks != null && across - 1 <= NARROW + SLANT)
            spot = new Spot((PosLong.blockX(banks[0]) + PosLong.blockX(banks[1])) / 2.0 + 0.5, (PosLong.blockZ(banks[0]) + PosLong.blockZ(banks[1])) / 2.0 + 0.5, CrossingKind.SWIM);
        // straight across no water to swim, the river beside it (the lines to the side swim): a bridge or a ford there,
        // if a dry way goes over to the far side of the river
        else if (straightDry && banks != null) {
            long start = PathSearch.snap(r, ax, ay, az), end = PathSearch.snap(r, bx, by, bz);
            if (start != PathSearch.NONE && end != PathSearch.NONE) {
                PathSearch.Result p = staff.find(map, start, end, DRY_NODES);
                long last = p.cells.length == 0 ? PathSearch.NONE : p.cells[p.cells.length - 1];
                boolean over = last != PathSearch.NONE
                        && (PosLong.blockX(last) - PosLong.blockX(w.near)) * w.ux + (PosLong.blockZ(last) - PosLong.blockZ(w.near)) * w.uz > width;
                if (p.reached && over && p.cells.length <= (width + 10) * 2) {
                    boolean wet = false;
                    for (long c : p.cells) wet |= wet(r, c);
                    spot = new Spot(PosLong.blockX(from) + 0.5 + w.ux * (width / 2 + 3), PosLong.blockZ(from) + 0.5 + w.uz * (width / 2 + 3), wet ? CrossingKind.FORD : CrossingKind.BRIDGE);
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

    static boolean wet(PathSearch.Reader r, long cell) {
        int x = PosLong.blockX(cell), y = PosLong.blockY(cell), z = PosLong.blockZ(cell);
        return r.has(x, y, z) && (r.flags(x, y, z) & (SectionCells.SWIM | SectionCells.WATER)) != 0;
    }

    /** a way's end (a cell) nearer the foe than the place it begins, by a few blocks */
    private static boolean toward(double fromX, double fromZ, long end, double foeX, double foeZ) {
        double a = Math.hypot(fromX - foeX, fromZ - foeZ), b = Math.hypot(PosLong.blockX(end) + 0.5 - foeX, PosLong.blockZ(end) + 0.5 - foeZ);
        return b < a - 4;
    }

    /** banks the foe is past: the far one nearer it than the near one */
    private static boolean across(long[] banks, double foeX, double foeY, double foeZ) {
        return centreDistSqr(banks[1], foeX, foeY, foeZ) < centreDistSqr(banks[0], foeX, foeY, foeZ);
    }

    /** Entity.distanceToSqr(x, y, z) of a body at (ax, ay, az): this minus that, squared */
    private static double distSqr(double ax, double ay, double az, double x, double y, double z) {
        double dx = ax - x, dy = ay - y, dz = az - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** a cell's centre (x + 0.5, y + 1.1, z + 0.5) to a place, as Vec3.distanceToSqr: that minus this, squared */
    private static double centreDistSqr(long cell, double x, double y, double z) {
        double dx = x - (PosLong.blockX(cell) + 0.5), dy = y - (PosLong.blockY(cell) + 1.1), dz = z - (PosLong.blockZ(cell) + 0.5);
        return dx * dx + dy * dy + dz * dz;
    }

    /** one cell's centre to another's, as Vec3.distanceToSqr */
    private static double centreDistSqr(long a, long b) {
        return centreDistSqr(a, PosLong.blockX(b) + 0.5, PosLong.blockY(b) + 1.1, PosLong.blockZ(b) + 0.5);
    }

    /** the banks of the first stretch of SWIMS cells or more to swim on a path: {near, far}, or null */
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

    static boolean swim(PathSearch.Reader r, long cell) {
        int x = PosLong.blockX(cell), y = PosLong.blockY(cell), z = PosLong.blockZ(cell);
        return r.has(x, y, z) && (r.flags(x, y, z) & SectionCells.SWIM) != 0;
    }

    /** the banks of the first stretch of SWIMS cells or more to swim on the straight line from one place to another: {near, far}, or null */
    static long @Nullable [] line(CellSource src, Vec3d from, Vec3d to) {
        return line(src, from.x(), from.y(), from.z(), to.x(), to.y(), to.z());
    }

    static long @Nullable [] line(CellSource src, double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
        PathSearch.Reader r = new PathSearch.Reader(src);
        double dx = toX - fromX, dz = toZ - fromZ, d = Math.hypot(dx, dz);
        long last = PathSearch.NONE, start = PathSearch.NONE;
        int run = 0;
        double y = fromY;
        for (double t = 0; t <= d; t += 1) {
            long cell = PathSearch.snap(r, fromX + dx * t / d, y, fromZ + dz * t / d);
            if (cell == PathSearch.NONE) {
                cell = PathSearch.snap(r, fromX + dx * t / d, y - 2, fromZ + dz * t / d);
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
            y = PosLong.blockY(cell);
            last = cell;
        }
        return null;
    }

    /** the last dry cell before the first water on the straight line from one place to another, or NONE */
    static long edge(CellSource src, double fromX, double fromY, double fromZ, double toX, double toZ) {
        PathSearch.Reader r = new PathSearch.Reader(src);
        double dx = toX - fromX, dz = toZ - fromZ, d = Math.hypot(dx, dz), y = fromY;
        long last = PathSearch.NONE;
        for (double t = 0; t <= d; t += 1) {
            long cell = PathSearch.snap(r, fromX + dx * t / d, y, fromZ + dz * t / d);
            if (cell == PathSearch.NONE) cell = PathSearch.snap(r, fromX + dx * t / d, y - 2, fromZ + dz * t / d);
            if (cell == PathSearch.NONE) continue;
            if (wet(r, cell)) return last;
            last = cell;
            y = PosLong.blockY(cell);
        }
        return PathSearch.NONE;
    }
}
