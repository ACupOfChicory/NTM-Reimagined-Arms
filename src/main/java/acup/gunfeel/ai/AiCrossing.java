package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.ai.AiCrossingBase.Report;
import acup.gunfeel.ai.AiCrossingBase.Task;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * A river between a squad and its foe, by the field manuals (stage 6, T7 made over; FM 3-21.8 3-123..3-131, 3-168..3-171;
 * BU 018, 212). A squad does not cross a water obstacle of its own will. With a foe across one ({@link #SWIMS} cells or
 * more to swim on its way there, or the foe out of its sight across it) and no order to cross, it keeps to its bank:
 * none of it begins a swim; two of its riflemen go along the bank a way each side looking for a place to cross (a
 * bridge, a ford, water narrow enough to swim), and it reports the foe across the river and the places found to its
 * staff ({@link #reports}: AiCommander reads them). The staff orders the crossing and its place ({@link #task}); a
 * dry way over (a bridge, a ford) is walked as any way. An ordered crossing goes by the drill: all to the near bank at
 * the place; the near side's security (its base of fire, its marksman, a rifleman) stays and covers; the far side's
 * security, a pair, crosses first and holds the far bank, one of it a few blocks further on to watch; then the rest,
 * by pairs; the near side's security last, at the same place; all over, it holds the far bank till it is let go. Smoke
 * onto the far bank when the crossing is watched ({@link #watched}: under fire, its own fire heard, a foe known at the
 * far bank). Shot at swimming: to the nearer rally point in the line of the fire (the near bank
 * if the fire is from across the river and it is not half over yet, else on). Kept by side and target, as the squads are
 * made again every second. Server thread.
 */
public final class AiCrossing {
    /** the server setting: squads keep to their bank of a river without an order, report it, and cross by the drill when ordered */
    public static final String KEY = "aiCrossing";
    /** off only for the stands' "before" */
    static boolean on = true;
    /** a foe this near, blocks; this many cells to swim on the way to it, at least; a squad this big, at least */
    static final int SQUAD = AiCrossingBase.SQUAD;
    /** the near side's security: the base of fire, the marksman and this many riflemen at most; the far side's: this many */
    static final int RIFLES = 1, SECURITY = 2, PAIR = 2;
    /** the places held at the far bank's rally point, blocks across, and how far past it the one who watches goes */
    static final double ACROSS = 1.5, WATCH_PAST = 6, HOLD_DEEP = 3;
    /** ticks: the wait at the near bank; the security's crossing; a pair's; the last's; the crossing as a whole */
    static final int GATHER_MAX = 300, SMOKE_TRY = 80, SMOKE_SETTLE = 30, SECURITY_MAX = 400, PAIR_MAX = 200, LAST_MAX = 400, MAX = 3600;
    /** a soldier looks for its staff's order to cross every this many ticks (AiCrossingBase.LOOK) */
    static final int LOOK = AiCrossingBase.LOOK;
    /** one sent over that cannot get to its place this many times is let be; a crossing none of whose soldiers came by this long, ticks, is let go */
    static final int FAILS = 3, STALE = AiCrossingBase.STALE;
    /** one that swam back goes again this long after at the soonest, ticks */
    static final int BACK_WAIT = 60;
    /** one joins its side's crossing only this near its near bank, blocks */
    static final double JOIN = 32;
    /** the cover lifts its fire off a place one of its own over the river is this near, blocks */
    static final double LIFT = 8;
    /** under fire this long ago at most, ticks: smoke before the crossing */
    static final int FIRED = 600;
    /** the smoke's burst this far past the far bank, blocks */
    static final double SMOKE_PAST = 2;
    /** the stands' orders, by side (till the staff's AiCommander.crossing is in) */
    static final Map<String, Task> STAND_ORDERS = new HashMap<>();

    // how a crossing goes over: CrossingKind (core)

    enum Phase {
        GATHER, SMOKE, SECURITY, MAIN, LAST
    }

    /** a role in the drill (the stands) */
    enum Role {
        NEAR, FAR, MAIN
    }

    static final class Op {
        final String team;
        final Task task;
        /** the near bank's cell, the far bank's (the rally point); the way across, a unit vector */
        final long near, far;
        final double ux, uz;
        final List<AiBot> members = new ArrayList<>(), cover = new ArrayList<>(), security = new ArrayList<>(), main = new ArrayList<>();
        /** sent over now, and where each goes; over and at its place; let be */
        final Map<AiBot, Long> going = new HashMap<>();
        final java.util.Set<AiBot> over = new java.util.HashSet<>(), stuck = new java.util.HashSet<>(), onward = new java.util.HashSet<>();
        final Map<AiBot, Integer> fails = new HashMap<>();
        /** each one's place at the far bank, once given; when one that swam back may go again */
        final Map<AiBot, Long> holdOf = new HashMap<>(), backUntil = new HashMap<>();
        /** each one's place at the near bank */
        final Map<AiBot, Long> bank = new HashMap<>();
        Phase phase = Phase.GATHER;
        long made, phaseAt, last = Long.MIN_VALUE;
        boolean smoked;
        int holds, sentMain, securityTries;

        Op(String team, Task task, long near, long far, double ux, double uz, long tick) {
            this.team = team;
            this.task = task;
            this.near = near;
            this.far = far;
            this.ux = ux;
            this.uz = uz;
            this.made = phaseAt = tick;
        }

        boolean swims() {
            return task.kind() == CrossingKind.SWIM;
        }
    }

    private static final class PerLevel {
        final Map<String, Op> ops = new HashMap<>();
        final Int2ObjectOpenHashMap<Op> of = new Int2ObjectOpenHashMap<>();
        /** each soldier's last tick under fire */
        final it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap fired = new it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap();
    }

    private static final Map<ServerLevel, PerLevel> LEVELS = new WeakHashMap<>();

    /**
     * the stands: crossings begun, with smoke, security pairs sent, pairs sent, the last sent, back to the near bank
     * shot at, on to the far shot at, over / not; watches begun, scouts' points looked from, places found
     */
    /** the stands: crossings ended not over: all of it down, too long, the order taken back, none of it came by */
    public static final int[] whyNot = new int[4];
    /** the stands: why a crossing went under smoke: under fire, its own fire heard, a foe known at the far bank */
    public static final int[] smokeWhy = new int[3];
    public static int begun, smoked, securitySent, pairsSent, lastSent, back, onward, over, notOver;
    /** ones come into a crossing under way (a squad made since): at the near bank, or over already */
    public static int joined;

    private AiCrossing() {
    }

    static boolean on() {
        return on && ReaimTimes.flag(KEY, true);
    }

    /** the watch at a bank (AiCrossingBase) on this version's map, soldiers and staff */
    static final AiCrossingBase.Staff<AiBot> STAFF = new AiCrossingBase.Staff<>() {
        @Override public CellSource map(Object level) { return TacticalMap.of((ServerLevel) level); }

        @Override
        public boolean inCrossing(Object level, AiBot b) {
            PerLevel l = LEVELS.get((ServerLevel) level);
            return l != null && l.of.containsKey(b.mob.getId());
        }

        @Override public void reported(Object level, String team) { AiCommander.reported((ServerLevel) level, team); }

        @Override
        public PathSearch.Result find(CellSource map, long start, long end, int nodes) {
            return PathSearch.find(map, start, end, 1.5, nodes, PathSearch.Cost.NONE, true);
        }

        @Override public void sweepOps(Object level, long tick) { AiCrossing.sweepOps(LEVELS.get((ServerLevel) level), tick); }
        @Override public void sweepFired(Object level, long tick) { AiCrossing.sweepFired(LEVELS.get((ServerLevel) level), tick); }
    };

    /** crossings and watches let go (the stands) */
    public static void forget(ServerLevel level) {
        LEVELS.remove(level);
        AiCrossingBase.forget(level);
    }

    static @Nullable Op of(AiBot bot) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return null;
        PerLevel l = LEVELS.get(level);
        return l == null ? null : l.of.get(bot.mob.getId());
    }

    static AiCrossingBase.@Nullable Watch<AiBot> watchOf(AiBot bot) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return null;
        return AiCrossingBase.watching(level, bot);
    }

    /** its part in the drill (the stands), or null */
    static @Nullable Role role(AiBot bot) {
        Op op = of(bot);
        if (op == null) return null;
        return op.cover.contains(bot) ? Role.NEAR : op.security.contains(bot) ? Role.FAR : Role.MAIN;
    }

    /**
     * Whether its paths begin no swim now: in a crossing, unless it is sent over swimming (or swims back); at a bank
     * with no order, never; else under fire (AiWater.underFire, given).
     */
    static boolean dry(AiBot bot, boolean underFire) {
        Op op = of(bot);
        if (op != null) return !(op.swims() && op.going.containsKey(bot));
        if (on() && watchOf(bot) != null) return true;
        return underFire;
    }

    /** its staff's order to cross (AiCommander.crossing), or the stands' for its side, or null */
    static @Nullable Task task(AiBot bot, long tick) {
        AiCommander.Order o = AiCommander.crossing(bot, tick);
        if (o != null && o.crossKind != null) return new Task(o.crossX, o.crossZ, o.crossKind, o.farX, o.farZ);
        return STAND_ORDERS.get(AiSquads.team(bot));
    }

    /** the side's fresh reports, one a squad at a bank (its staff reads them) */
    public static List<Report> reports(ServerLevel level, String team) {
        return AiCrossingBase.reports(level, team, level.getGameTime());
    }

    /** a report put in (a squad's own; the stands may put one as well) */
    public static void report(ServerLevel level, String team, Report r) {
        AiCrossingBase.report(STAFF, level, team, r);
    }

    /**
     * Its part in a crossing or a watch this tick (AiSoldier.decide, before its fight): an ordered crossing begun for its
     * squad; a watch begun if a foe is across water and no order is; on the way to its place at the bank, over, or along
     * it as a scout, it does nothing else. Whether it did that (else it fights as it will).
     */
    static boolean step(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        PerLevel l = LEVELS.computeIfAbsent(level, k -> new PerLevel());
        AiCrossingBase.sweep(STAFF, level, tick);
        if (AiWater.underFire(bot, tick)) l.fired.put(bot.mob.getId(), tick);
        Op op = l.of.get(bot.mob.getId());
        if (!on()) {
            if (op != null) end(l, op, false);
            AiCrossingBase.unwatchOf(level, bot);
            return false;
        }
        if (op == null) op = ordered(l, bot, level, tick);
        if (op == null) {
            // at its bank without an order: no swim (dry), a scout along the bank
            long to = AiCrossingBase.watch(STAFF, bot, level, tick);
            if (to == AiCrossingBase.NONE) return false;
            s.moveFiring(bot, to, AiSoldier.WALK, centre(AiCrossingBase.watching(level, bot).far), tick, "along the bank, looking for a place to cross", AiThoughts.Why.RECON);
            return true;
        }
        if (op.last != tick) {
            op.last = tick;
            if (!advance(l, op, level, tick)) return false;
        }
        return drill(l, op, s, bot, level, tick);
    }

    // ------------------------------------------------------------------ the drill: an order

    /** an ordered crossing for its squad (its staff's task), or the one its side has here; null if none */
    private static @Nullable Op ordered(PerLevel l, AiBot bot, ServerLevel level, long tick) {
        Task t = task(bot, tick);
        if (t == null || AiWater.swims(bot.mob)) return null;
        String team = AiSquads.team(bot);
        String key = team + ":" + Math.round(t.crossX()) + ":" + Math.round(t.crossZ());
        Op op = l.ops.get(key);
        TacticalMap map = TacticalMap.of(level);
        if (op != null) {
            if (op.members.contains(bot)) return op;
            // its side's crossing here under way: one of a squad made since joins it. At the near bank it waits its
            // turn, with the main body (with the last, the near side's security, once that is going); over already,
            // it goes to a place at the far bank and holds it with its own
            // (the near side: short of the river's middle, the strip between the staff's place and the water too)
            if (side(op, bot.mob.position()) <= 0) {
                if (bot.mob.distanceToSqr(centre(op.near)) > JOIN * JOIN) return null;
                op.members.add(bot);
                (op.phase == Phase.LAST ? op.cover : op.main).add(bot);
                bankPlace(op, map, bot, op.members.size());
            } else {
                // not before its far side's security goes (the gathering at the near bank does not wait for it)
                if (op.phase.ordinal() < Phase.SECURITY.ordinal() || bot.mob.distanceToSqr(centre(op.far)) > JOIN * JOIN) return null;
                op.members.add(bot);
                send(op, map, bot, tick);
            }
            joined++;
            l.of.put(bot.mob.getId(), op);
            AiCrossingBase.leave(level, bot);
            return op;
        }
        if (past(t, bot.mob.position())) return null;
        if ((tick + bot.mob.getId()) % LOOK != 0) return null;
        AiSquads.Squad sq = AiSquads.of(bot);
        if (sq == null || sq.bots.size() < SQUAD) return null;
        double dx = t.farX() - t.crossX(), dz = t.farZ() - t.crossZ(), d = Math.hypot(dx, dz);
        if (d < 1) return null;
        double ux = dx / d, uz = dz / d;
        Vec3 at = new Vec3(t.crossX(), bot.mob.getY(), t.crossZ());
        long near = PathSearch.NONE;
        // the near bank's cell at the place: the water's edge on the line over, swimming; the place itself, else
        if (t.kind() == CrossingKind.SWIM) {
            long[] b = line(map, at.add(-ux * 8, 0, -uz * 8), new Vec3(t.farX(), at.y, t.farZ()));
            if (b != null) near = b[0];
        }
        // a ford (or a swim the line missed): the last dry cell before the water on the way over (the staff's place is a
        // cell of its map, up to 8 blocks short of the edge)
        if (near == PathSearch.NONE) near = edge(map, at, new Vec3(t.farX(), at.y, t.farZ()));
        if (near == PathSearch.NONE) near = PathSearch.snap(map, at.x, at.y, at.z);
        long far = PathSearch.snap(map, t.farX(), at.y, t.farZ());
        if (near == PathSearch.NONE || far == PathSearch.NONE) return null;
        op = new Op(team, t, near, far, ux, uz, tick);
        for (AiBot b : sq.bots) if (AiSquads.live(b) && !l.of.containsKey(b.mob.getId()) && !past(t, b.mob.position()) && !AiWater.swims(b.mob)) op.members.add(b);
        if (!op.members.contains(bot)) return null;
        for (AiBot b : op.members) {
            l.of.put(b.mob.getId(), op);
            AiCrossingBase.leave(level, b);
        }
        parts(op, map);
        l.ops.put(key, op);
        begun++;
        return op;
    }

    /** the last dry cell before the first water on the straight line from one place to another, or NONE (AiCrossingBase.edge) */
    private static long edge(CellSource src, Vec3 from, Vec3 to) {
        return AiCrossingBase.edge(src, from.x, from.y, from.z, to.x, to.z);
    }

    /** over already: past the place to cross, along the way over (the order done for it) */
    private static boolean past(Task t, Vec3 p) {
        double dx = t.farX() - t.crossX(), dz = t.farZ() - t.crossZ(), d = Math.hypot(dx, dz);
        return d >= 1 && ((p.x - t.crossX()) * dx + (p.z - t.crossZ()) * dz) / d > 2;
    }

    /**
     * Who does what: the near side's security (the base of fire, the marksman, RIFLES riflemen), the far side's (a pair
     * of riflemen, nearest the place), the main body (the rest, by pairs); each with its place at the near bank.
     */
    private static void parts(Op op, TacticalMap map) {
        List<AiBot> rest = new ArrayList<>(op.members);
        Vec3 bank = centre(op.near);
        rest.sort(java.util.Comparator.comparingDouble(b -> b.mob.position().distanceToSqr(bank)));
        for (AiBot b : rest) if (AiSquads.base(b) || AiMarksman.is(b)) op.cover.add(b);
        rest.removeAll(op.cover);
        for (int i = 0; i < RIFLES && rest.size() > SECURITY + 1; i++) op.cover.add(rest.remove(rest.size() - 1));
        for (int i = 0; i < SECURITY && !rest.isEmpty(); i++) op.security.add(rest.remove(0));
        op.main.addAll(rest);
        // the base of fire last of the near side's security
        op.cover.sort(java.util.Comparator.comparingInt(b -> AiSquads.base(b) ? 1 : 0));
        int i = 0;
        for (AiBot b : op.members) bankPlace(op, map, b, i++);
    }

    /** its place at the near bank: the security and the main body at the edge side by side; the near side's security a few blocks back */
    private static void bankPlace(Op op, TacticalMap map, AiBot b, int i) {
        boolean back = op.cover.contains(b);
        double lat = ((i % 6) - 2.5) * ACROSS, from = back ? 5 : 1.5;
        long cell = PathSearch.snap(map, BlockPos.getX(op.near) + 0.5 - op.ux * from - op.uz * lat, BlockPos.getY(op.near), BlockPos.getZ(op.near) + 0.5 - op.uz * from + op.ux * lat);
        op.bank.put(b, cell != PathSearch.NONE ? cell : op.near);
    }

    /** the place one sent over holds: about the rally point, side by side; the first of the far side's security further on, to watch */
    private static long hold(Op op, TacticalMap map, int k, boolean watcher) {
        double past = watcher ? WATCH_PAST : (k / 4) * ACROSS, lat = watcher ? 0 : ((k % 4) - 1.5) * ACROSS * 2;
        double x = BlockPos.getX(op.far) + 0.5 + op.ux * past - op.uz * lat, z = BlockPos.getZ(op.far) + 0.5 + op.uz * past + op.ux * lat;
        PathSearch.Reader r = new PathSearch.Reader(map);
        long cell = PathSearch.snap(r, x, BlockPos.getY(op.far), z);
        return cell != PathSearch.NONE && !AiCrossingBase.swim(r, cell) ? cell : op.far;
    }

    /** sent over to its place (one place each, kept); whether it went (not one back from the water a moment ago) */
    private static boolean send(Op op, TacticalMap map, AiBot b, long tick) {
        if (op.going.containsKey(b) || op.over.contains(b) || op.stuck.contains(b) || tick < op.backUntil.getOrDefault(b, Long.MIN_VALUE)) return false;
        Long at = op.holdOf.get(b);
        if (at == null) {
            boolean watcher = op.security.indexOf(b) == 0;
            at = hold(op, map, watcher ? 0 : op.holds++, watcher);
            op.holdOf.put(b, at);
        }
        op.going.put(b, at);
        return true;
    }

    /** on its way over, or back from the water a moment ago and soon to go again */
    private static boolean busy(Op op, AiBot b, long tick) {
        return op.going.containsKey(b) || tick < op.backUntil.getOrDefault(b, Long.MIN_VALUE);
    }

    /** one soldier's part this tick; whether it did that */
    private static boolean drill(PerLevel l, Op op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        Long to = op.going.get(bot);
        String what = op.cover.contains(bot) ? "over the river last, the near side's security" : op.security.contains(bot) ? "over the river first, the far side's security"
                : "over the river with its pair";
        if (to != null) {
            // shot at swimming: to the nearer rally point in the line of the fire (from across and not half over: back)
            if (AiWater.swims(bot.mob) && AiWater.underFire(bot, tick) && op.phase != Phase.LAST && side(op, bot.mob.position()) < 0 && fromAcross(op, bot)) {
                op.going.remove(bot);
                op.backUntil.put(bot, tick + BACK_WAIT);
                int was = op.main.indexOf(bot);
                if (was >= 0) {
                    op.main.remove(was);
                    if (was < op.sentMain) op.sentMain--;
                }
                // over with the next pair (the security: with its own, again)
                if (!op.security.contains(bot) && !op.cover.contains(bot)) op.main.add(Math.min(op.sentMain, op.main.size()), bot);
                back++;
                s.crossing(bot, op.bank.getOrDefault(bot, op.near), AiSoldier.RUN, null, tick, "shot at swimming over, from across and not half over: back to the near bank");
                return true;
            }
            if (AiWater.swims(bot.mob) && AiWater.underFire(bot, tick) && side(op, bot.mob.position()) >= 0 && op.onward.add(bot)) onward++;
            if (bot.mover.goalIs(to) && (bot.mover.arrived() || bot.mover.failed()) && !AiWater.swims(bot.mob) && side(op, bot.mob.position()) > 0) {
                op.going.remove(bot);
                op.over.add(bot);
                return true;
            }
            if (bot.mover.goalIs(to) && bot.mover.failed() && op.fails.merge(bot, 1, Integer::sum) >= FAILS) {
                op.going.remove(bot);
                op.stuck.add(bot);
                return false;
            }
            s.crossing(bot, to, AiSoldier.RUN, null, tick, what);
            return true;
        }
        // over: it holds its place at the far bank, watching on, till all are over
        if (op.over.contains(bot)) {
            TargetMemory.Contact c = bot.memory.focus(bot.mob.getX(), bot.mob.getZ());
            if (c != null && c.state == TargetMemory.State.VISIBLE) return false;
            Vec3 on = centre(op.far).add(op.ux * 16, 0, op.uz * 16);
            s.crossing(bot, bot.mover.goal() != Long.MIN_VALUE ? bot.mover.goal() : op.far, AiSoldier.WALK, on, tick, "over, holds the far bank till all are over");
            return true;
        }
        // the near side's security, till it goes last: covers from where it is, at the foe in sight, else where it was last
        if (op.cover.contains(bot) && op.phase != Phase.LAST && !AiWater.swims(bot.mob) && side(op, bot.mob.position()) < 0) {
            TargetMemory.Contact c = bot.memory.focus(bot.mob.getX(), bot.mob.getZ());
            Long at = op.bank.get(bot);
            if (op.phase == Phase.GATHER && at != null && !(bot.mover.goalIs(at) && bot.mover.arrived())) {
                s.crossing(bot, at, AiSoldier.RUN, centre(op.far), tick, "to the near bank, the near side's security");
                return true;
            }
            if (c != null) {
                boolean seen = c.state == TargetMemory.State.VISIBLE;
                Vec3 aim = seen ? new Vec3(c.x, c.y + 1.1, c.z) : new Vec3(c.lostX, c.lostY + 1.1, c.lostZ);
                s.coverFire(bot, aim, tick, lifted(op, aim));
                return true;
            }
            return false;
        }
        // the rest wait at their places at the near bank, watching across
        Long at = op.bank.get(bot);
        if (at != null && !AiWater.swims(bot.mob) && side(op, bot.mob.position()) < 0) {
            s.crossing(bot, at, AiSoldier.RUN, centre(op.far), tick, "at the near bank, waits its turn to cross");
            return true;
        }
        return false;
    }

    /** the fire it is under is from across the river (or from none known: from across) */
    private static boolean fromAcross(Op op, AiBot bot) {
        LivingEntity by = bot.mob.getLastHurtByMob();
        return by == null || side(op, by.position()) > 0;
    }

    /** the crossing's next part when its time has come; false when it is over (let go) */
    private static boolean advance(PerLevel l, Op op, ServerLevel level, long tick) {
        for (var it = op.members.iterator(); it.hasNext(); ) {
            AiBot b = it.next();
            if (AiSquads.live(b)) continue;
            it.remove();
            if (l.of.get(b.mob.getId()) == op) l.of.remove(b.mob.getId());
        }
        op.cover.removeIf(b -> !AiSquads.live(b));
        op.security.removeIf(b -> !AiSquads.live(b));
        op.main.removeIf(b -> !AiSquads.live(b));
        op.going.keySet().removeIf(b -> !AiSquads.live(b));
        boolean all = !op.members.isEmpty();
        for (AiBot b : op.members) all &= op.over.contains(b) || op.stuck.contains(b);
        // the order taken back from all of it not over yet (the staff's is let go for each once it is over), none on its way
        boolean ordered = false;
        for (AiBot b : op.members) ordered |= !op.over.contains(b) && task(b, tick) != null;
        if (op.members.isEmpty() || all || tick - op.made > MAX || !ordered && op.going.isEmpty()) {
            if (!all) whyNot[op.members.isEmpty() ? 0 : tick - op.made > MAX ? 1 : 2]++;
            end(l, op, all);
            return false;
        }
        TacticalMap map = TacticalMap.of(level);
        switch (op.phase) {
            case GATHER -> {
                boolean there = true;
                for (AiBot b : op.members) {
                    Long at = op.bank.get(b);
                    there &= at != null && b.mover.goalIs(at) && (b.mover.arrived() || b.mover.failed());
                }
                if (there || tick - op.phaseAt >= GATHER_MAX) {
                    int why = watched(l, op, level, tick);
                    if (why >= 0) smokeWhy[why]++;
                    phase(op, why >= 0 ? Phase.SMOKE : Phase.SECURITY, tick);
                }
                if (op.phase == Phase.SECURITY) sendSecurity(op, map, tick);
            }
            case SMOKE -> {
                if (!op.smoked) {
                    Vec3 at = new Vec3(BlockPos.getX(op.far) + 0.5 - op.ux * (HOLD_DEEP - SMOKE_PAST), BlockPos.getY(op.far), BlockPos.getZ(op.far) + 0.5 - op.uz * (HOLD_DEEP - SMOKE_PAST));
                    List<AiBot> by = new ArrayList<>(op.security);
                    by.addAll(op.main);
                    by.addAll(op.cover);
                    for (AiBot b : by)
                        if (AiSquads.live(b) && b.brain instanceof AiSoldier o && o.smokeOver(b, level, at, tick)) {
                            op.smoked = true;
                            op.phaseAt = tick;
                            smoked++;
                            break;
                        }
                }
                if (op.smoked ? tick - op.phaseAt >= SMOKE_SETTLE : tick - op.phaseAt >= SMOKE_TRY) {
                    phase(op, Phase.SECURITY, tick);
                    sendSecurity(op, map, tick);
                }
            }
            case SECURITY -> {
                // the far bank held and watched: "clear", the main body goes. None of the security over (down, swum
                // back): it goes again, made up from the main body, twice at most; the main body does not follow blind
                boolean done = true, any = false;
                for (AiBot b : op.security) {
                    done &= !busy(op, b, tick);
                    any |= op.over.contains(b);
                }
                if (done || tick - op.phaseAt >= SECURITY_MAX) {
                    if (!any && op.securityTries < 2 && op.security.size() + op.main.size() > 0) {
                        op.securityTries++;
                        while (op.security.size() < SECURITY && !op.main.isEmpty()) op.security.add(op.main.remove(0));
                        op.phaseAt = tick;
                        sendSecurity(op, map, tick);
                    } else {
                        phase(op, Phase.MAIN, tick);
                        sendPair(op, map, tick);
                    }
                }
            }
            case MAIN -> {
                // the pair sent is over (or let be); all of the main body over: the near side's security may go
                boolean done = true, mainOver = true;
                for (AiBot b : op.main) {
                    done &= !busy(op, b, tick);
                    mainOver &= op.over.contains(b) || op.stuck.contains(b);
                }
                if (done && op.sentMain >= op.main.size() && !mainOver) {
                    // one swum back since, left out of the pairs sent: with the next
                    for (int k = 0; k < op.main.size(); k++)
                        if (!op.over.contains(op.main.get(k)) && !op.stuck.contains(op.main.get(k))) {
                            AiBot b = op.main.remove(k);
                            op.main.add(b);
                            op.sentMain = op.main.size() - 1;
                            break;
                        }
                }
                if (done || tick - op.phaseAt >= PAIR_MAX) {
                    if (op.sentMain < op.main.size()) {
                        op.phaseAt = tick;
                        sendPair(op, map, tick);
                    } else if (done && mainOver) {
                        // all of the main body over: the near side's security last, at the same place
                        phase(op, Phase.LAST, tick);
                        for (AiBot b : op.cover) send(op, map, b, tick);
                        lastSent++;
                    }
                }
            }
            case LAST -> {
                for (AiBot b : op.members) if (!op.over.contains(b) && !op.going.containsKey(b) && !op.stuck.contains(b) && !AiWater.swims(b.mob)) send(op, map, b, tick);
            }
        }
        return true;
    }

    private static void sendSecurity(Op op, TacticalMap map, long tick) {
        boolean any = false;
        for (AiBot b : op.security) any |= send(op, map, b, tick);
        if (any) securitySent++;
    }

    private static void sendPair(Op op, TacticalMap map, long tick) {
        int n = 0;
        while (op.sentMain < op.main.size() && n < PAIR) {
            if (send(op, map, op.main.get(op.sentMain), tick)) n++;
            op.sentMain++;
        }
        if (n > 0) pairsSent++;
    }

    private static void phase(Op op, Phase p, long tick) {
        op.phase = p;
        op.phaseAt = tick;
    }

    private static void end(PerLevel l, Op op, boolean all) {
        if (all) over++;
        else notOver++;
        l.ops.values().remove(op);
        for (var it = l.of.int2ObjectEntrySet().iterator(); it.hasNext(); ) if (it.next().getValue() == op) it.remove();
    }

    /** crossings none of whose soldiers came by a while: let go (AiCrossingBase.sweep's first part, before the watches) */
    private static void sweepOps(PerLevel l, long tick) {
        for (Op op : new ArrayList<>(l.ops.values()))
            if (op.last != Long.MIN_VALUE && tick - op.last > STALE) {
                whyNot[3]++;
                end(l, op, false);
            }
    }

    /** the fire a while ago let go (AiCrossingBase.sweep's last part, after the watches) */
    private static void sweepFired(PerLevel l, long tick) {
        l.fired.values().removeIf(t -> tick - t > FIRED);
    }

    /** a foe its own know of this near the far bank, blocks: the crossing's watched */
    static final double WATCHED = 64;

    /**
     * Whether the crossing is watched, so it goes under smoke (the manuals: a crossing in the foe's sight is smoked):
     * 0 under fire; 1 its own fire went (its base of fire or any of it shot within FIRED: the foe heard it); 2 one of
     * it knows of a live foe at the far bank, seen or lost within FIRED this near it; -1 none. What the foe saw or
     * heard is not asked: only what its own side knows.
     */
    private static int watched(PerLevel l, Op op, ServerLevel level, long tick) {
        if (fired(l, op.members, tick)) return 0;
        for (AiBot b : op.members) {
            long t = b.gunner.shotTick();
            if (t != Long.MIN_VALUE && tick - t <= FIRED) return 1;
        }
        Vec3 far = centre(op.far);
        for (AiBot b : op.members)
            for (TargetMemory.Contact c : b.memory.contacts()) {
                if (!c.known() || Math.max(c.seenTick, c.lostTick) < tick - FIRED) continue;
                double dx = c.x - far.x, dz = c.z - far.z;
                if (dx * dx + dz * dz > WATCHED * WATCHED) continue;
                if (level.getEntity(c.id) instanceof LivingEntity e && e.isAlive() && AiTeams.enemy(b.mob, e)) return 2;
            }
        return -1;
    }

    /** any of them under fire within FIRED ticks */
    private static boolean fired(PerLevel l, List<AiBot> bots, long tick) {
        for (AiBot b : bots) {
            long t = l.fired.getOrDefault(b.mob.getId(), Long.MIN_VALUE);
            if (t != Long.MIN_VALUE && tick - t <= FIRED) return true;
        }
        return false;
    }

    /** how far past the river's middle a place is, along the way across (less than nothing: on the near side) */
    static double side(Op op, Vec3 p) {
        double mx = (BlockPos.getX(op.near) + BlockPos.getX(op.far)) / 2.0 + 0.5, mz = (BlockPos.getZ(op.near) + BlockPos.getZ(op.far)) / 2.0 + 0.5;
        // the river's middle: halfway between the near bank and the rally point, less the rally point's way past the bank
        mx -= op.ux * HOLD_DEEP / 2;
        mz -= op.uz * HOLD_DEEP / 2;
        return (p.x - mx) * op.ux + (p.z - mz) * op.uz;
    }

    /** fire lifted off a place: one of its own over the river, out of the water, within LIFT of it */
    private static boolean lifted(Op op, Vec3 at) {
        for (AiBot b : op.members)
            if (b.mob.isAlive() && !AiWater.swims(b.mob) && side(op, b.mob.position()) > 0 && Math.hypot(b.mob.getX() - at.x, b.mob.getZ() - at.z) < LIFT) return true;
        return false;
    }

    static Vec3 centre(long cell) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + 1.1, BlockPos.getZ(cell) + 0.5);
    }

    /** the banks of the first stretch of SWIMS cells or more to swim on the straight line from one place to another: {near, far}, or null (AiCrossingBase.line) */
    static long @Nullable [] line(CellSource src, Vec3 from, Vec3 to) {
        return AiCrossingBase.line(src, from.x, from.y, from.z, to.x, to.y, to.z);
    }
}
