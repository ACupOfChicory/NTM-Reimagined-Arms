package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.PosLong;
import acup.gunfeel.ai.AiCrossingBase.PerLevel;
import acup.gunfeel.ai.AiCrossingBase.Staff;
import acup.gunfeel.ai.AiCrossingBase.Task;
import acup.gunfeel.host.Body;

/**
 * An ordered crossing of a river by the drill (AiCrossing, stage 6, T7; FM 3-21.8 3-123..3-131, 3-168..3-171; BU 018,
 * 212): all to the near bank at the place; the near side's security (its base of fire, its marksman, a rifleman) stays
 * and covers; the far side's security, a pair, crosses first and holds the far bank, one of it a few blocks further on
 * to watch; then the rest, by pairs; the near side's security last, at the same place; all over, it holds the far bank
 * till it is let go. Smoke onto the far bank when the crossing is watched (under fire, its own fire heard, a foe known
 * at the far bank). Shot at swimming: to the nearer rally point in the line of the fire (the near bank if the fire is
 * from across the river and it is not half over yet, else on). Kept by side and target, as the squads are made again
 * every second. The step of a soldier at a river: its crossing, else its watch (AiCrossingBase). Server thread.
 */
public final class AiCrossingDrillBase {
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
    /** a foe its own know of this near the far bank, blocks: the crossing's watched */
    static final double WATCHED = 64;

    public enum Phase {
        GATHER, SMOKE, SECURITY, MAIN, LAST
    }

    /** a role in the drill (the stands) */
    public enum Role {
        NEAR, FAR, MAIN
    }

    public static final class Op<B extends AiBotBase> {
        final String team;
        final Task task;
        /** the near bank's cell, the far bank's (the rally point); the way across, a unit vector */
        final long near, far;
        final double ux, uz;
        final List<B> members = new ArrayList<>(), cover = new ArrayList<>(), security = new ArrayList<>(), main = new ArrayList<>();
        /** sent over now, and where each goes; over and at its place; let be */
        final Map<B, Long> going = new HashMap<>();
        final Set<B> over = new HashSet<>(), stuck = new HashSet<>(), onward = new HashSet<>();
        final Map<B, Integer> fails = new HashMap<>();
        /** each one's place at the far bank, once given; when one that swam back may go again */
        final Map<B, Long> holdOf = new HashMap<>(), backUntil = new HashMap<>();
        /** each one's place at the near bank */
        final Map<B, Long> bank = new HashMap<>();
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

        /** its phase (the stands) */
        public Phase phase() {
            return phase;
        }
    }

    /** the stands: crossings ended not over: all of it down, too long, the order taken back, none of it came by */
    public static final int[] whyNot = new int[4];
    /** the stands: why a crossing went under smoke: under fire, its own fire heard, a foe known at the far bank */
    public static final int[] smokeWhy = new int[3];
    /**
     * the stands: crossings begun, with smoke, security pairs sent, pairs sent, the last sent, back to the near bank
     * shot at, on to the far shot at, over / not
     */
    public static int begun, smoked, securitySent, pairsSent, lastSent, back, onward, over, notOver;
    /** ones come into a crossing under way (a squad made since): at the near bank, or over already */
    public static int joined;

    /** the check against the former code (the stands, with its cleanup), or null */
    static @Nullable StepCheck check;

    /** the check's hook: step compared with the former code's */
    interface StepCheck {
        <B extends AiBotBase> boolean step(Staff<B> staff, B bot, Object level, long tick);
    }

    private AiCrossingDrillBase() {
    }

    /** its crossing, or null */
    @SuppressWarnings("unchecked")
    public static <B extends AiBotBase> @Nullable Op<B> of(Object level, B bot) {
        PerLevel l = AiCrossingBase.LEVELS.get(level);
        return l == null ? null : (Op<B>) l.of.get(bot.body.id());
    }

    /** its part in the drill (the stands), or null */
    public static @Nullable Role role(Object level, AiBotBase bot) {
        Op<AiBotBase> op = of(level, bot);
        if (op == null) return null;
        return op.cover.contains(bot) ? Role.NEAR : op.security.contains(bot) ? Role.FAR : Role.MAIN;
    }

    /**
     * Whether its paths begin no swim now: in a crossing, unless it is sent over swimming (or swims back); at a bank
     * with no order, never; else under fire (AiWater.underFire, given).
     */
    public static <B extends AiBotBase> boolean dry(Staff<B> staff, Object level, B bot, boolean underFire) {
        Op<B> op = of(level, bot);
        if (op != null) return !(op.swims() && op.going.containsKey(bot));
        if (staff.on() && AiCrossingBase.watching(level, bot) != null) return true;
        return underFire;
    }

    /**
     * Its part in a crossing or a watch this tick (AiSoldier.decide, before its fight): an ordered crossing begun for its
     * squad; a watch begun if a foe is across water and no order is; on the way to its place at the bank, over, or along
     * it as a scout, it does nothing else. Whether it did that (else it fights as it will).
     */
    public static <B extends AiBotBase> boolean step(Staff<B> staff, B bot, Object level, long tick) {
        StepCheck k = check;
        if (k != null) return k.step(staff, bot, level, tick);
        return stepOf(staff, bot, level, tick);
    }

    @SuppressWarnings("unchecked")
    static <B extends AiBotBase> boolean stepOf(Staff<B> staff, B bot, Object level, long tick) {
        PerLevel l = AiCrossingBase.per(level);
        AiCrossingBase.sweep(staff, level, tick);
        if (AiWaterBase.underFire(bot, tick)) l.fired.put(bot.body.id(), tick);
        Op<B> op = (Op<B>) l.of.get(bot.body.id());
        if (!staff.on()) {
            if (op != null) end(l, op, false);
            AiCrossingBase.unwatchOf(level, bot);
            return false;
        }
        if (op == null) op = ordered(staff, l, bot, level, tick);
        if (op == null) {
            // at its bank without an order: no swim (dry), a scout along the bank
            long to = AiCrossingBase.watch(staff, bot, level, tick);
            if (to == AiCrossingBase.NONE) return false;
            staff.scout(bot, to, AiCrossingBase.watching(level, bot).far, tick);
            return true;
        }
        if (op.last != tick) {
            op.last = tick;
            if (!advance(staff, l, op, level, tick)) return false;
        }
        return drill(staff, l, op, bot, level, tick);
    }

    // ------------------------------------------------------------------ the drill: an order

    /** an ordered crossing for its squad (its staff's task), or the one its side has here; null if none */
    @SuppressWarnings("unchecked")
    private static <B extends AiBotBase> @Nullable Op<B> ordered(Staff<B> staff, PerLevel l, B bot, Object level, long tick) {
        Task t = staff.task(bot, tick);
        if (t == null || AiWaterBase.swims(bot.body)) return null;
        String team = AiSquadsBase.teamOf(bot);
        String key = team + ":" + Math.round(t.crossX()) + ":" + Math.round(t.crossZ());
        Op<B> op = (Op<B>) l.ops.get(key);
        CellSource map = staff.map(level);
        if (op != null) {
            if (op.members.contains(bot)) return op;
            // its side's crossing here under way: one of a squad made since joins it. At the near bank it waits its
            // turn, with the main body (with the last, the near side's security, once that is going); over already,
            // it goes to a place at the far bank and holds it with its own
            // (the near side: short of the river's middle, the strip between the staff's place and the water too)
            if (side(op, bot.body.x(), bot.body.z()) <= 0) {
                if (distSqrCentre(bot.body, op.near) > JOIN * JOIN) return null;
                op.members.add(bot);
                (op.phase == Phase.LAST ? op.cover : op.main).add(bot);
                bankPlace(op, map, bot, op.members.size());
            } else {
                // not before its far side's security goes (the gathering at the near bank does not wait for it)
                if (op.phase.ordinal() < Phase.SECURITY.ordinal() || distSqrCentre(bot.body, op.far) > JOIN * JOIN) return null;
                op.members.add(bot);
                send(op, map, bot, tick);
            }
            joined++;
            l.of.put(bot.body.id(), op);
            AiCrossingBase.leave(level, bot);
            return op;
        }
        if (past(t, bot.body.x(), bot.body.z())) return null;
        if ((tick + bot.body.id()) % LOOK != 0) return null;
        AiSquadsBase.Squad<B> sq = AiSquadsBase.squadOf(bot);
        if (sq == null || sq.bots.size() < AiCrossingBase.SQUAD) return null;
        double dx = t.farX() - t.crossX(), dz = t.farZ() - t.crossZ(), d = Math.hypot(dx, dz);
        if (d < 1) return null;
        double ux = dx / d, uz = dz / d;
        double ax = t.crossX(), ay = bot.body.y(), az = t.crossZ();
        long near = PathSearch.NONE;
        // the near bank's cell at the place: the water's edge on the line over, swimming; the place itself, else
        if (t.kind() == CrossingKind.SWIM) {
            long[] b = AiCrossingBase.line(map, ax + -ux * 8, ay + 0, az + -uz * 8, t.farX(), ay, t.farZ());
            if (b != null) near = b[0];
        }
        // a ford (or a swim the line missed): the last dry cell before the water on the way over (the staff's place is a
        // cell of its map, up to 8 blocks short of the edge)
        if (near == PathSearch.NONE) near = AiCrossingBase.edge(map, ax, ay, az, t.farX(), t.farZ());
        if (near == PathSearch.NONE) near = PathSearch.snap(map, ax, ay, az);
        long far = PathSearch.snap(map, t.farX(), ay, t.farZ());
        if (near == PathSearch.NONE || far == PathSearch.NONE) return null;
        op = new Op<>(team, t, near, far, ux, uz, tick);
        for (B b : sq.bots)
            if (AiSquadsBase.alive(b) && !l.of.containsKey(b.body.id()) && !past(t, b.body.x(), b.body.z()) && !AiWaterBase.swims(b.body)) op.members.add(b);
        if (!op.members.contains(bot)) return null;
        for (B b : op.members) {
            l.of.put(b.body.id(), op);
            AiCrossingBase.leave(level, b);
        }
        parts(op, map);
        l.ops.put(key, op);
        begun++;
        return op;
    }

    /** over already: past the place to cross, along the way over (the order done for it) */
    static boolean past(Task t, double px, double pz) {
        double dx = t.farX() - t.crossX(), dz = t.farZ() - t.crossZ(), d = Math.hypot(dx, dz);
        return d >= 1 && ((px - t.crossX()) * dx + (pz - t.crossZ()) * dz) / d > 2;
    }

    /**
     * Who does what: the near side's security (the base of fire, the marksman, RIFLES riflemen), the far side's (a pair
     * of riflemen, nearest the place), the main body (the rest, by pairs); each with its place at the near bank.
     */
    private static <B extends AiBotBase> void parts(Op<B> op, CellSource map) {
        List<B> rest = new ArrayList<>(op.members);
        double bx = PosLong.blockX(op.near) + 0.5, by = PosLong.blockY(op.near) + 1.1, bz = PosLong.blockZ(op.near) + 0.5;
        // position().distanceToSqr(bank): the place less the bank, squared
        rest.sort(java.util.Comparator.comparingDouble(b -> sqr(b.body.x() - bx, b.body.y() - by, b.body.z() - bz)));
        for (B b : rest) if (AiSquadsBase.baseOfFire(b) || b.marksman()) op.cover.add(b);
        rest.removeAll(op.cover);
        for (int i = 0; i < RIFLES && rest.size() > SECURITY + 1; i++) op.cover.add(rest.remove(rest.size() - 1));
        for (int i = 0; i < SECURITY && !rest.isEmpty(); i++) op.security.add(rest.remove(0));
        op.main.addAll(rest);
        // the base of fire last of the near side's security
        op.cover.sort(java.util.Comparator.comparingInt(b -> AiSquadsBase.baseOfFire(b) ? 1 : 0));
        int i = 0;
        for (B b : op.members) bankPlace(op, map, b, i++);
    }

    /** its place at the near bank: the security and the main body at the edge side by side; the near side's security a few blocks back */
    private static <B extends AiBotBase> void bankPlace(Op<B> op, CellSource map, B b, int i) {
        boolean back = op.cover.contains(b);
        double lat = ((i % 6) - 2.5) * ACROSS, from = back ? 5 : 1.5;
        long cell = PathSearch.snap(map, PosLong.blockX(op.near) + 0.5 - op.ux * from - op.uz * lat, PosLong.blockY(op.near), PosLong.blockZ(op.near) + 0.5 - op.uz * from + op.ux * lat);
        op.bank.put(b, cell != PathSearch.NONE ? cell : op.near);
    }

    /** the place one sent over holds: about the rally point, side by side; the first of the far side's security further on, to watch */
    private static long hold(Op<?> op, CellSource map, int k, boolean watcher) {
        double past = watcher ? WATCH_PAST : (k / 4) * ACROSS, lat = watcher ? 0 : ((k % 4) - 1.5) * ACROSS * 2;
        double x = PosLong.blockX(op.far) + 0.5 + op.ux * past - op.uz * lat, z = PosLong.blockZ(op.far) + 0.5 + op.uz * past + op.ux * lat;
        PathSearch.Reader r = new PathSearch.Reader(map);
        long cell = PathSearch.snap(r, x, PosLong.blockY(op.far), z);
        return cell != PathSearch.NONE && !AiCrossingBase.swim(r, cell) ? cell : op.far;
    }

    /** sent over to its place (one place each, kept); whether it went (not one back from the water a moment ago) */
    private static <B extends AiBotBase> boolean send(Op<B> op, CellSource map, B b, long tick) {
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
    private static <B extends AiBotBase> boolean busy(Op<B> op, B b, long tick) {
        return op.going.containsKey(b) || tick < op.backUntil.getOrDefault(b, Long.MIN_VALUE);
    }

    /** one soldier's part this tick; whether it did that */
    private static <B extends AiBotBase> boolean drill(Staff<B> staff, PerLevel l, Op<B> op, B bot, Object level, long tick) {
        Long to = op.going.get(bot);
        String what = op.cover.contains(bot) ? "over the river last, the near side's security" : op.security.contains(bot) ? "over the river first, the far side's security"
                : "over the river with its pair";
        AiMoverBase mover = bot.mover();
        double px = bot.body.x(), pz = bot.body.z();
        if (to != null) {
            // shot at swimming: to the nearer rally point in the line of the fire (from across and not half over: back)
            if (AiWaterBase.swims(bot.body) && AiWaterBase.underFire(bot, tick) && op.phase != Phase.LAST && side(op, px, pz) < 0 && fromAcross(op, bot)) {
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
                staff.crossing(bot, op.bank.getOrDefault(bot, op.near), true, false, 0, 0, 0, tick, "shot at swimming over, from across and not half over: back to the near bank");
                return true;
            }
            if (AiWaterBase.swims(bot.body) && AiWaterBase.underFire(bot, tick) && side(op, px, pz) >= 0 && op.onward.add(bot)) onward++;
            if (mover.goalIs(to) && (mover.arrived() || mover.failed()) && !AiWaterBase.swims(bot.body) && side(op, px, pz) > 0) {
                op.going.remove(bot);
                op.over.add(bot);
                return true;
            }
            if (mover.goalIs(to) && mover.failed() && op.fails.merge(bot, 1, Integer::sum) >= FAILS) {
                op.going.remove(bot);
                op.stuck.add(bot);
                return false;
            }
            staff.crossing(bot, to, true, false, 0, 0, 0, tick, what);
            return true;
        }
        // over: it holds its place at the far bank, watching on, till all are over
        if (op.over.contains(bot)) {
            TargetMemory.Contact c = bot.memory.focus(px, pz);
            if (c != null && c.state == TargetMemory.State.VISIBLE) return false;
            double ox = PosLong.blockX(op.far) + 0.5 + op.ux * 16, oy = PosLong.blockY(op.far) + 1.1 + 0, oz = PosLong.blockZ(op.far) + 0.5 + op.uz * 16;
            staff.crossing(bot, mover.goal() != Long.MIN_VALUE ? mover.goal() : op.far, false, true, ox, oy, oz, tick, "over, holds the far bank till all are over");
            return true;
        }
        // the near side's security, till it goes last: covers from where it is, at the foe in sight, else where it was last
        if (op.cover.contains(bot) && op.phase != Phase.LAST && !AiWaterBase.swims(bot.body) && side(op, px, pz) < 0) {
            TargetMemory.Contact c = bot.memory.focus(px, pz);
            Long at = op.bank.get(bot);
            if (op.phase == Phase.GATHER && at != null && !(mover.goalIs(at) && mover.arrived())) {
                staff.crossing(bot, at, true, true, PosLong.blockX(op.far) + 0.5, PosLong.blockY(op.far) + 1.1, PosLong.blockZ(op.far) + 0.5, tick,
                        "to the near bank, the near side's security");
                return true;
            }
            if (c != null) {
                boolean seen = c.state == TargetMemory.State.VISIBLE;
                double ax = seen ? c.x : c.lostX, ay = seen ? c.y + 1.1 : c.lostY + 1.1, az = seen ? c.z : c.lostZ;
                staff.coverFire(bot, ax, ay, az, tick, lifted(op, ax, az));
                return true;
            }
            return false;
        }
        // the rest wait at their places at the near bank, watching across
        Long at = op.bank.get(bot);
        if (at != null && !AiWaterBase.swims(bot.body) && side(op, px, pz) < 0) {
            staff.crossing(bot, at, true, true, PosLong.blockX(op.far) + 0.5, PosLong.blockY(op.far) + 1.1, PosLong.blockZ(op.far) + 0.5, tick, "at the near bank, waits its turn to cross");
            return true;
        }
        return false;
    }

    /** the fire it is under is from across the river (or from none known: from across) */
    private static boolean fromAcross(Op<?> op, AiBotBase bot) {
        Body by = bot.body.lastHurtBy();
        return by == null || side(op, by.x(), by.z()) > 0;
    }

    /** the crossing's next part when its time has come; false when it is over (let go) */
    private static <B extends AiBotBase> boolean advance(Staff<B> staff, PerLevel l, Op<B> op, Object level, long tick) {
        for (var it = op.members.iterator(); it.hasNext(); ) {
            B b = it.next();
            if (AiSquadsBase.alive(b)) continue;
            it.remove();
            if (l.of.get(b.body.id()) == op) l.of.remove(b.body.id());
        }
        op.cover.removeIf(b -> !AiSquadsBase.alive(b));
        op.security.removeIf(b -> !AiSquadsBase.alive(b));
        op.main.removeIf(b -> !AiSquadsBase.alive(b));
        op.going.keySet().removeIf(b -> !AiSquadsBase.alive(b));
        boolean all = !op.members.isEmpty();
        for (B b : op.members) all &= op.over.contains(b) || op.stuck.contains(b);
        // the order taken back from all of it not over yet (the staff's is let go for each once it is over), none on its way
        boolean ordered = false;
        for (B b : op.members) ordered |= !op.over.contains(b) && staff.task(b, tick) != null;
        if (op.members.isEmpty() || all || tick - op.made > MAX || !ordered && op.going.isEmpty()) {
            if (!all) whyNot[op.members.isEmpty() ? 0 : tick - op.made > MAX ? 1 : 2]++;
            end(l, op, all);
            return false;
        }
        CellSource map = staff.map(level);
        switch (op.phase) {
            case GATHER -> {
                boolean there = true;
                for (B b : op.members) {
                    Long at = op.bank.get(b);
                    AiMoverBase m = b.mover();
                    there &= at != null && m.goalIs(at) && (m.arrived() || m.failed());
                }
                if (there || tick - op.phaseAt >= GATHER_MAX) {
                    int why = watched(staff, l, op, level, tick);
                    if (why >= 0) smokeWhy[why]++;
                    phase(op, why >= 0 ? Phase.SMOKE : Phase.SECURITY, tick);
                }
                if (op.phase == Phase.SECURITY) sendSecurity(op, map, tick);
            }
            case SMOKE -> {
                if (!op.smoked) {
                    double sx = PosLong.blockX(op.far) + 0.5 - op.ux * (HOLD_DEEP - SMOKE_PAST), sy = PosLong.blockY(op.far),
                            sz = PosLong.blockZ(op.far) + 0.5 - op.uz * (HOLD_DEEP - SMOKE_PAST);
                    List<B> by = new ArrayList<>(op.security);
                    by.addAll(op.main);
                    by.addAll(op.cover);
                    for (B b : by)
                        if (AiSquadsBase.alive(b) && staff.smokeOver(b, level, sx, sy, sz, tick)) {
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
                for (B b : op.security) {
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
                for (B b : op.main) {
                    done &= !busy(op, b, tick);
                    mainOver &= op.over.contains(b) || op.stuck.contains(b);
                }
                if (done && op.sentMain >= op.main.size() && !mainOver) {
                    // one swum back since, left out of the pairs sent: with the next
                    for (int k = 0; k < op.main.size(); k++)
                        if (!op.over.contains(op.main.get(k)) && !op.stuck.contains(op.main.get(k))) {
                            B b = op.main.remove(k);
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
                        for (B b : op.cover) send(op, map, b, tick);
                        lastSent++;
                    }
                }
            }
            case LAST -> {
                for (B b : op.members) if (!op.over.contains(b) && !op.going.containsKey(b) && !op.stuck.contains(b) && !AiWaterBase.swims(b.body)) send(op, map, b, tick);
            }
        }
        return true;
    }

    private static <B extends AiBotBase> void sendSecurity(Op<B> op, CellSource map, long tick) {
        boolean any = false;
        for (B b : op.security) any |= send(op, map, b, tick);
        if (any) securitySent++;
    }

    private static <B extends AiBotBase> void sendPair(Op<B> op, CellSource map, long tick) {
        int n = 0;
        while (op.sentMain < op.main.size() && n < PAIR) {
            if (send(op, map, op.main.get(op.sentMain), tick)) n++;
            op.sentMain++;
        }
        if (n > 0) pairsSent++;
    }

    private static void phase(Op<?> op, Phase p, long tick) {
        op.phase = p;
        op.phaseAt = tick;
    }

    private static void end(PerLevel l, Op<?> op, boolean all) {
        if (all) over++;
        else notOver++;
        l.ops.values().remove(op);
        for (var it = l.of.int2ObjectEntrySet().iterator(); it.hasNext(); ) if (it.next().getValue() == op) it.remove();
    }

    /** crossings none of whose soldiers came by a while: let go (AiCrossingBase.sweep's first part, before the watches) */
    static void sweepOps(PerLevel l, long tick) {
        for (Op<?> op : new ArrayList<>(l.ops.values()))
            if (op.last != Long.MIN_VALUE && tick - op.last > STALE) {
                whyNot[3]++;
                end(l, op, false);
            }
    }

    /** the fire a while ago let go (AiCrossingBase.sweep's last part, after the watches) */
    static void sweepFired(PerLevel l, long tick) {
        l.fired.values().removeIf(t -> tick - t > FIRED);
    }

    /**
     * Whether the crossing is watched, so it goes under smoke (the manuals: a crossing in the foe's sight is smoked):
     * 0 under fire; 1 its own fire went (its base of fire or any of it shot within FIRED: the foe heard it); 2 one of
     * it knows of a live foe at the far bank, seen or lost within FIRED this near it; -1 none. What the foe saw or
     * heard is not asked: only what its own side knows.
     */
    private static <B extends AiBotBase> int watched(Staff<B> staff, PerLevel l, Op<B> op, Object level, long tick) {
        if (fired(l, op.members, tick)) return 0;
        for (B b : op.members) {
            long t = staff.shotTick(b);
            if (t != Long.MIN_VALUE && tick - t <= FIRED) return 1;
        }
        double fx = PosLong.blockX(op.far) + 0.5, fz = PosLong.blockZ(op.far) + 0.5;
        for (B b : op.members)
            for (TargetMemory.Contact c : b.memory.contacts()) {
                if (!c.known() || Math.max(c.seenTick, c.lostTick) < tick - FIRED) continue;
                double dx = c.x - fx, dz = c.z - fz;
                if (dx * dx + dz * dz > WATCHED * WATCHED) continue;
                if (staff.liveFoe(level, b, c.id)) return 2;
            }
        return -1;
    }

    /** any of them under fire within FIRED ticks */
    private static boolean fired(PerLevel l, List<? extends AiBotBase> bots, long tick) {
        for (AiBotBase b : bots) {
            long t = l.fired.getOrDefault(b.body.id(), Long.MIN_VALUE);
            if (t != Long.MIN_VALUE && tick - t <= FIRED) return true;
        }
        return false;
    }

    /** how far past the river's middle a place is, along the way across (less than nothing: on the near side) */
    public static double side(Op<?> op, double px, double pz) {
        double mx = (PosLong.blockX(op.near) + PosLong.blockX(op.far)) / 2.0 + 0.5, mz = (PosLong.blockZ(op.near) + PosLong.blockZ(op.far)) / 2.0 + 0.5;
        // the river's middle: halfway between the near bank and the rally point, less the rally point's way past the bank
        mx -= op.ux * HOLD_DEEP / 2;
        mz -= op.uz * HOLD_DEEP / 2;
        return (px - mx) * op.ux + (pz - mz) * op.uz;
    }

    /** fire lifted off a place: one of its own over the river, out of the water, within LIFT of it */
    private static boolean lifted(Op<?> op, double ax, double az) {
        for (AiBotBase b : op.members)
            if (b.body.alive() && !AiWaterBase.swims(b.body) && side(op, b.body.x(), b.body.z()) > 0 && Math.hypot(b.body.x() - ax, b.body.z() - az) < LIFT) return true;
        return false;
    }

    /** Entity.distanceToSqr(centre(cell)): the body less the cell's centre (y + 1.1), squared */
    private static double distSqrCentre(Body body, long cell) {
        return sqr(body.x() - (PosLong.blockX(cell) + 0.5), body.y() - (PosLong.blockY(cell) + 1.1), body.z() - (PosLong.blockZ(cell) + 0.5));
    }

    private static double sqr(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz;
    }
}
