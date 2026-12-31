package acup.ntmarms.ai;

import static acup.ntmarms.ai.AiHatchBase.*;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import acup.ntmarms.PosLong;

/** The shaft operation's phases, in their server-thread order from 26.2. */
public final class AiHatchPhasesBase {
    private AiHatchPhasesBase() {}

    interface Phases<B extends AiBotBase, S, V, H> extends AiHatchBase.Ops {
        /** 26.2: AiSoldier.moveFiring, with why HATCH. */
        void moveFiring(S s, B bot, long cell, double speed, V look, long tick, String what, double near);
        /** 26.2: AiSoldier.threwInto, with filling HE. */
        Object threwInto(S s, B bot, Object level, float yaw, float pitch, V burst, double share, long tick);
        /** 26.2: AiSoldier.note. */
        void note(S s, B bot, long tick, String what);
        /** 26.2: bot.brain instanceof AiSoldier, else null. */
        @Nullable S soldier(B bot);
        /** 26.2: AiSoldier.RUN. */
        double run();
        /** 26.2: AiSoldier.WALK. */
        double walk();
        /** 26.2: AiDoors.open(level, bot.mob, hatch). */
        void open(Object level, B bot, H hatch);
        /** 26.2: level.getBlockState(hatch).getValue(TrapDoorBlock.OPEN). */
        boolean open(Object level, H hatch);
        /** 26.2: BlockPos.of(cell). */
        H hatch(long cell);
        /** 26.2: AiEntry.wayIn. */
        boolean wayIn(B bot, Object level, TargetMemory.Contact c, long tick);
        /** 26.2: AiCrossing.of(bot) == null. */
        boolean noCrossing(B bot);
        /** 26.2: AiRoles.of(bot) == AiRole.BASE. */
        boolean base(B bot);
        /** 26.2: AiBots.bots(level). */
        java.util.Collection<B> bots(Object level);
        /** 26.2: level.getEntity(id), null when absent. */
        @Nullable Object entity(Object level, int id);
        /** 26.2: Entity.isRemoved(). */
        boolean removed(Object entity);
        /** 26.2: Entity.getId(). */
        int id(Object entity);
        /** 26.2: AiGrenades.launch with AiSmoke.item(yaw), DROP_FORCE. */
        Object smoke(Object level, B bot, float yaw, float pitch, V burst, double share, double force);
        /** 26.2: thrown.setPos(hatch.x, Math.max(hatch.y, thrown.getY()), hatch.z), then setOldPosAndRot. */
        void place(Object thrown, V hatch);
        /** 26.2: AiSmokeBase.thrown++. */
        void smokeThrown();
        /** 26.2: AiAdapter.keepSmokes(bot). */
        void keepSmokes(B bot);
        /** 26.2: AiMover.wantMissing(map, result). */
        void wantMissing(TacticalMapBase map, PathSearch.Result result);
        /** 26.2: new Vec3(x, y, z). */
        V vector(double x, double y, double z);
        /** 26.2: bot.mob.distanceToSqr(vector). */
        double distance(B bot, V vector);
        /** 26.2: bot.mob.distanceToSqr(other.mob). */
        double distance(B bot, B other);
        /** 26.2: AiHatch.trace. */
        boolean trace();
        /** 26.2: AiHatch.noWay.add(text), only when trace. */
        void noWay(String text);
    }

    /** a side looks for a way down this often at most, ticks; again after one is given up this long after */
    static final int BEGIN_EVERY = 40, AGAIN = 400;
    /** its squad this near it goes with it, blocks; at the hatch: this near the rim; gathered this long at most, ticks */
    static final double NEAR = 40, RIM = 2.5, GATHERED = RIM;
    static final int GATHER_MAX = 400, FRAG_MAX = 200, OP_MAX = 9000;
    /** round by another way this near where the foe was lost, a room it is in with a way in is gone into by AiEntry, blocks */
    static final double BYPASS_ENTRY = 14;
    /** the map about a way round not built yet: looked for again every BYPASS_AGAIN ticks, at most BYPASS_WAIT from the first look */
    static final int BYPASS_AGAIN = 20, BYPASS_WAIT = 400;
    /** one of it this near where the foe was lost, the way round is over: it searches from there, blocks */
    static final double BYPASS_NEAR = 6;
    /** a shaft that cost one of a squad going down: none down it again for this long, ticks (five minutes) */
    static final int COSTLY_MEMORY = 6000;
    /**
     * Held at its foot (a foe there fires up the shaft at one on the ladder): none more sent; smoke down it first if one
     * of it has any (the cloud at the foot blinds them, then down one after another close, FAST_SPACING), else, or held
     * again under the smoke, none goes down (CONTAIN): two watch the hatch from beside it, the others off it, CONTAIN_MAX
     * with nothing more from the foot and they try again. Known only by its own senses. Ticks; blocks
     */
    static final int SMOKE_MAX = 200, SMOKE_SETTLE = 30, CONTAIN_MAX = 1200, HELD_MEMORY = 1200, FAST_SPACING = 2;

    /** the stands: ways down begun, grenades down, soldiers down */
    public static int begun, frags, down;
    /** the stands: shafts found held at their foot (by why: one of it hurt or down on the ladder from under, a foe seen
     * or heard at the foot, the first down put down there), smoke dropped down, ways down held off (none goes down) */
    public static final int[] heldWhy = new int[3];
    public static int held, smokedDown, contained, smokeFirst;
    /** the stands: the smoker's ticks on its way to drop it, at the rim, at it with one of its own over the hatch, the hatch shut */
    public static final int[] smokerTicks = new int[4];
    /** the stands: looks for a way down that found none: the foe not under it, no cell, no way there, no shaft on it */
    public static final int[] none = new int[4];
    /** the stands: ticks the thrower waited at the rim for its own side out of the grenade's reach, ticks it was not at the rim */
    public static int unsafe, notAtRim;
    /** the stands: ways round found (the shaft too deep, held), none (no way, too long), given up (shot at on it), begins put off by one */
    public static int bypassDeep, bypassHeld, bypassKept, bypassEntry;

    /** the shaft's middle over its top, where one looks down it */
    static <B extends AiBotBase, S, V, H> V mid(Phases<B, S, V, H> staff, Shaft sh) {
        return staff.vector(PosLong.blockX(sh.top) + 0.5, PosLong.blockY(sh.top) + 1.5, PosLong.blockZ(sh.top) + 0.5);
    }

    /** where the one holding its way out looks: on along that way */
    static <B extends AiBotBase, S, V, H> V onward(Phases<B, S, V, H> staff, Shaft sh) {
        int dx = PosLong.blockX(sh.out) - PosLong.blockX(sh.foot), dz = PosLong.blockZ(sh.out) - PosLong.blockZ(sh.foot);
        return staff.vector(PosLong.blockX(sh.out) + 0.5 + dx * 4, PosLong.blockY(sh.out) + 1.5, PosLong.blockZ(sh.out) + 0.5 + dz * 4);
    }

    private static <B extends AiBotBase, S, V, H> V mid(Phases<B, S, V, H> staff, long cell, double up) {
        return staff.vector(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + up, PosLong.blockZ(cell) + 0.5);
    }

    static <B extends AiBotBase, S, V, H> boolean onLadder(Phases<B, S, V, H> staff, S s, B bot, Object level, long tick) {
        PerLevel<B, H> l = AiHatchBase.get(level);
        Op<B, H> op = l == null ? null : l.ops.get(AiSquadsBase.teamOf(bot));
        if (op != null && op.backing.contains(bot) && bot.body.climbing() && AiSquadsBase.alive(bot)) {
            // called back up: up it whatever it sees, as down (on a ladder there is no cover)
            staff.moveFiring(s, bot, op.shaft.back, staff.run(), mid(staff, op.shaft), tick, "back up the ladder: the shaft's foot is held", RIM);
            return true;
        }
        // (held at the foot, one under the shaft's middle goes on down: back up is the longer way)
        if (op == null || op.phase != DOWN && op.phase != HELD && op.phase != CONTAIN && op.phase != BYPASS || !AiHatchBase.climbing(op, bot, tick)) return false;
        // (the foot held looked for here too: on the ladder they are in no search, and those up by the hatch may be
        // fighting down the shaft, so none of it may call step a while)
        if (op.phase == DOWN && op.signTick != tick) {
            op.signTick = tick;
            int why = AiHatchBase.sign(op, tick);
            if (why >= 0) {
                hold(staff, op, why, level, tick);
                if (!AiHatchBase.climbing(op, bot, tick)) return false;
            }
        }
        Shaft sh = op.shaft;
        if (AiHatchBase.at(bot, sh.out, 1.0) || bot.body.onGround() && bot.body.y() < PosLong.blockY(sh.foot) + 0.5) {
            down++;
            op.downs.add(bot);
            op.holder = bot;
            return false;
        }
        if (op.hatch != null) staff.open(level, bot, op.hatch);
        staff.moveFiring(s, bot, sh.out, staff.run(), onward(staff, sh), tick, "down the ladder of a shaft, one after another", 0.6);
        return true;
    }

    static <B extends AiBotBase, S, V, H> @Nullable V step(Phases<B, S, V, H> staff, S s, B bot, Object level, TargetMemory.Contact c, long tick) {
        PerLevel<B, H> l = AiHatchBase.<B, H>of(level);
        String team = AiSquadsBase.teamOf(bot);
        Op<B, H> op = l.ops.get(team);
        if (op != null) {
            // over once none of it alive still looks for its foe (seen again: they fight; told it is down: forgotten),
            // or none of it thought of it a while (all of it in a fight)
            boolean live = false;
            // (one of it on the ladder now keeps it: on the way down it may see the foe and fight from there)
            for (B b : op.members) if (AiSquadsBase.alive(b) && (AiHatchBase.looksDown(b, op.shaft) || AiHatchBase.climbing(op, b, tick))) live = true;
            if (op.phase == OVER || !live || tick - op.made > OP_MAX || tick - op.lastStep > STALE && !AiHatchBase.anyClimbing(op, tick)) {
                l.ops.remove(team);
                l.next.put(team, tick + (op.phase == OVER ? BEGIN_EVERY : AGAIN));
                op = null;
            }
        }
        if (op == null) {
            if (tick < l.next.getOrDefault(team, Long.MIN_VALUE) || (tick + bot.body.id()) % BEGIN_EVERY != 0) return null;
            l.next.put(team, tick + BEGIN_EVERY);
            op = begin(staff, l, bot, level, team, c, tick);
            if (op == null) return null;
        }
        // another foe than one down its side's shaft: it searches as before
        if (!AiHatchBase.down(op.shaft, c)) return null;
        // one of its side come up while its side goes down: it goes with them
        if (!op.members.contains(bot) && op.phase != OVER && AiSquadsBase.alive(bot) && staff.distance(bot, mid(staff, op.shaft.rim, 0)) <= NEAR * NEAR && staff.noCrossing(bot)
                && bot.body.y() > PosLong.blockY(op.shaft.foot) + 1) op.members.add(bot);
        if (!op.members.contains(bot) || op.downs.contains(bot) && op.holder != bot) return null;
        // round by another way near a room the foe is in with a way in: the entry's drill from here (beside the way in,
        // a grenade in, in together), not on to where it was lost, one after another through the way in
        if (op.phase == BYPASS && !AiHatchBase.climbing(op, bot, tick) && staff.distance(bot, mid(staff, op.goal, 0)) <= BYPASS_ENTRY * BYPASS_ENTRY && staff.wayIn(bot, level, c, tick)) {
            l.bypass.remove(team);
            AiHatchBase.phase(op, OVER, tick);
            bypassEntry++;
            return null;
        }
        op.lastStep = tick;
        bot.memory.keep(c, tick);
        try {
            return advance(staff, op, s, bot, level, tick);
        } catch (RuntimeException e) {
            AiRooms.fault("going down a shaft", op.shaft.top, e);
            op.phase = OVER;
            return null;
        }
    }

    static <B extends AiBotBase, S, V, H> @Nullable Op<B, H> begin(Phases<B, S, V, H> staff, PerLevel<B, H> l, B bot, Object level, String team, TargetMemory.Contact c, long tick) {
        Bypass by = l.bypass.get(team);
        if (by != null && tick >= by.until()) l.bypass.remove(team);
        else if (by != null) {
            // going round a shaft: none down it (nor another: the foe is reached round)
            bypassKept++;
            return null;
        }
        if (c.lostY > bot.body.y() - DEEP || AiWaterBase.swims(bot.body)) {
            none[0]++;
            return null;
        }
        TacticalMapBase map = staff.map(level);
        long start = PathSearch.snap(map, bot.body.x(), bot.body.y(), bot.body.z()), goal = PathSearch.snap(map, c.lostX, c.lostY, c.lostZ);
        if (start == Long.MIN_VALUE || goal == Long.MIN_VALUE) {
            none[1]++;
            return null;
        }
        PathSearch.Result r = PathSearch.find(map, start, goal, 1.5, AiMoverBase.MAX_NODES, PathSearch.Cost.NONE, true);
        if (!r.reached) {
            none[2]++;
            if (staff.trace()) {
                long end = r.cells.length == 0 ? start : r.cells[r.cells.length - 1];
                StringBuilder col = new StringBuilder();
                int gx = PosLong.blockX(goal), gz = PosLong.blockZ(goal);
                staff.noWay(String.format(java.util.Locale.ROOT, "from %s to %s: got to %s (%d cells, %d expanded, exhausted %s, missing %d, nodes out %s)",
                        PosLong.shortString(start), PosLong.shortString(goal), PosLong.shortString(end), r.cells.length, r.expanded, r.exhausted, r.missing.length,
                        r.expanded >= AiMoverBase.MAX_NODES));
            }
            // the map not built yet on the way (a long shaft section after section): soon again; else not for a while
            if (r.missing.length > 0) staff.wantMissing(map, r);
            else l.next.put(team, tick + AGAIN);
            return null;
        }
        Shaft sh = AiHatchBase.shaft(staff, level, r.cells, goal);
        if (sh == null) {
            none[3]++;
            l.next.put(team, tick + AGAIN);
            return null;
        }
        // its side's near it (its squad and any other of its side here: one alone down the ladder would go down alone)
        List<B> members = new ArrayList<>();
        // (those of them looking for the same foe: one fighting another is no part of it)
        for (B b : staff.bots(level))
            if (AiSquadsBase.alive(b) && AiSquadsBase.teamOf(b).equals(team) && staff.distance(b, bot) <= NEAR * NEAR && staff.noCrossing(b)
                    && AiHatchBase.looksDown(b, sh)) members.add(b);
        if (!members.contains(bot)) members.add(bot);
        // the security at the hatch: its base of fire, else the last of it; none for one alone
        B guard = null;
        if (members.size() > 1) {
            for (B b : members) if (staff.base(b)) guard = b;
            if (guard == null) guard = members.get(members.size() - 1);
        }
        Op<B, H> op = new Op<>(team, sh, sh.hatch == AiHatchBase.NONE ? null : staff.hatch(sh.hatch), members, guard, tick);
        op.goal = goal;
        op.through = r.cells.length;
        // (a way round given up on this shaft once: none looked for again)
        op.bypassTried = Long.valueOf(sh.top).equals(l.switched.get(team));
        l.ops.put(team, op);
        begun++;
        // found held a while ago: none goes down, they hold its hatch (and try again in a while)
        Long was = l.held.get(sh.top);
        Long cost = l.costly.get(sh.top);
        boolean smoke = false;
        for (B b : members) if (AiSquadsBase.alive(b) && b.smokes > 0) smoke = true;
        if (!smoke && (was != null && tick - was < HELD_MEMORY || cost != null && tick - cost < COSTLY_MEMORY)) {
            op.lastSign = was;
            AiHatchBase.phase(op, CONTAIN, tick);
            contained++;
        }
        S so = staff.soldier(bot);
        if (so != null) staff.note(so, bot, tick, "a foe under the ground down a shaft: the squad to its hatch");
        return op;
    }

    static <B extends AiBotBase, S, V, H> @Nullable V advance(Phases<B, S, V, H> staff, Op<B, H> op, S s, B bot, Object level, long tick) {
        Shaft sh = op.shaft;
        V hatch = mid(staff, sh);
        switch (op.phase) {
            case GATHER -> {
                boolean all = true;
                for (B b : op.members) if (AiSquadsBase.alive(b) && !AiHatchBase.at(b, sh.back, GATHERED)) all = false;
                if (all || tick - op.phaseAt > GATHER_MAX) {
                    // too deep for a frag (smoke first, else one at a time): a way round first, if there is one (the
                    // map about it not built yet: gathered a while longer, BYPASS_WAIT at most)
                    if (AiHatchBase.deep(sh) && !op.bypassTried) {
                        // (one look every BYPASS_AGAIN ticks for the op, not each of it each tick: a big search)
                        if (tick < op.bypassNext) {
                            staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, "to the hatch of a shaft down to the foe", RIM);
                            return hatch;
                        }
                        op.bypassNext = tick + BYPASS_AGAIN;
                        if (op.bypassFirst == Long.MIN_VALUE) op.bypassFirst = tick;
                        long start = PathSearch.snap(staff.map(level), bot.body.x(), bot.body.y(), bot.body.z());
                        int found = start == Long.MIN_VALUE || op.goal == Long.MIN_VALUE ? 0 : AiHatchBase.bypassFind(staff, AiHatchBase.<B, H>of(level), level, op.team, sh, start, op.goal, op.through, tick);
                        if (found > 0) {
                            op.bypassTried = true;
                            bypassDeep++;
                            AiHatchBase.phase(op, BYPASS, tick);
                            S so = staff.soldier(bot);
                            if (so != null) staff.note(so, bot, tick, "a foe under the ground down a deep shaft: the squad round by another way");
                            return hatch;
                        }
                        if (found < 0 && tick - op.bypassFirst < BYPASS_WAIT) {
                            staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, "to the hatch of a shaft down to the foe", RIM);
                            return hatch;
                        }
                        op.bypassTried = true;
                    }
                    AiHatchBase.phase(op, FRAG, tick);
                    op.thrower = AiHatchBase.thrower(staff, op);
                    // too deep for a frag, the foe gone down this very shaft: smoke down first if one has any (it
                    // bursts where it lands, at the foot however deep), then down close under it
                    if (op.thrower == null && AiHatchBase.deep(sh) && AiHatchBase.smokeFirst(staff, op)) {
                        op.first = true;
                        smokeFirst++;
                        AiHatchBase.phase(op, HELD, tick);
                    }
                }
                // gathered off the shaft, none over the hatch (lifted, it is a hole)
                staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, "to the hatch of a shaft down to the foe", RIM);
                return hatch;
            }
            case FRAG -> {
                B t = op.thrower;
                Object g = op.fragId < 0 ? null : staff.entity(level, op.fragId);
                if (t == null || !AiSquadsBase.alive(t) || op.fragId >= 0 && (g == null || staff.removed(g)) || tick - op.phaseAt > FRAG_MAX + AiGrenadesBase.FUSE) {
                    if (op.fragId >= 0) op.blastAt = tick;
                    toDown(staff, op, level, tick);
                    return hatch;
                }
                if (bot == t && op.fragId < 0) {
                    staff.moveFiring(s, bot, sh.rim, staff.run(), hatch, tick, "at the hatch, a grenade down the shaft", 0.6);
                    boolean rimmed = AiHatchBase.at(bot, sh.rim, 0.8), safe = rimmed && AiHatchBase.safe(staff, op, level, bot);
                    // the hatch lifted from its rim, none of its side on it
                    if (safe && op.hatch != null && !AiHatchBase.over(op)) staff.open(level, bot, op.hatch);
                    if (!rimmed) notAtRim++;
                    else if (!safe) unsafe++;
                    if (safe && (op.hatch == null || staff.open(level, op.hatch))) {
                        // dropped down the middle of the shaft from over it, sticking where it lands, bursting there
                        V burst = mid(staff, sh.foot, 0.2);
                        Object thrown = staff.threwInto(s, bot, level, bot.body.yRot(), 90F, burst, DROP_FORCE, tick);
                        staff.place(thrown, hatch);
                        op.fragId = staff.id(thrown);
                        frags++;
                    }
                    return hatch;
                }
                if (op.fragId < 0 && tick - op.phaseAt > FRAG_MAX) {
                    toDown(staff, op, level, tick);
                }
                staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, "off the hatch, its grenade going down", RIM);
                return hatch;
            }
            case BYPASS -> {
                // the way round taken: those called back up the ladder (onLadder); the others on round it to where the
                // foe was lost (their paths kept off the shaft: avoid), the search from there once one of it is near
                V at = mid(staff, op.goal, 1.1);
                for (B b : op.members)
                    if (AiSquadsBase.alive(b) && staff.distance(b, at) <= BYPASS_NEAR * BYPASS_NEAR) {
                        // there: the search from here, its ways free again, and a way down another shaft may begin
                        AiHatchBase.<B, H>of(level).bypass.remove(op.team);
                        AiHatchBase.phase(op, OVER, tick);
                        return null;
                    }
                Bypass by = AiHatchBase.<B, H>of(level).bypass.get(op.team);
                if (by == null || tick - op.phaseAt > BYPASS_MEMORY) {
                    AiHatchBase.phase(op, OVER, tick);
                    return null;
                }
                if (op.downs.contains(bot) || AiHatchBase.climbing(op, bot, tick)) return null;
                staff.moveFiring(s, bot, op.goal, staff.walk(), at, tick, "round by another way to the foe under the ground", BYPASS_NEAR / 2);
                return at;
            }
            case HELD -> {
                return held(staff, op, s, bot, level, tick);
            }
            case CONTAIN -> {
                return contain(staff, op, s, bot, level, tick);
            }
            case DOWN -> {
                if (op.signTick != tick) {
                    op.signTick = tick;
                    int why = AiHatchBase.sign(op, tick);
                    if (why >= 0) {
                        hold(staff, op, why, level, tick);
                        return hatch;
                    }
                }
                List<B> order = op.order();
                if (op.guard != null) order.add(op.guard);
                B last = null;
                long lastAt = Long.MIN_VALUE;
                boolean all = true;
                for (B b : order) {
                    Long sent = op.sent.get(b);
                    if (sent == null) {
                        if (AiSquadsBase.alive(b)) all = false;
                        continue;
                    }
                    if (sent > lastAt) {
                        lastAt = sent;
                        last = b;
                    }
                    if (op.downs.contains(b)) continue;
                    if (!AiSquadsBase.alive(b) || tick - sent > CLIMB_BASE + CLIMB_RUNG * sh.rungs) {
                        // fallen, or stuck on the way down: it goes on as it may
                        op.downs.add(b);
                        continue;
                    }
                    all = false;
                    if (AiHatchBase.at(b, sh.out, 1.0) || b.body.onGround() && b.body.y() < PosLong.blockY(sh.foot) + 0.5) {
                        // at the foot: it holds the shaft's way out till the next is down, the one before goes on
                        down++;
                        op.downs.add(b);
                        op.holder = b;
                    }
                }
                // the next one down once the one before is SPACING rungs under the top (or down, or fallen)
                boolean single = op.smokeAt == Long.MIN_VALUE && AiHatchBase.deep(sh) && (op.holder == null || !op.holder.body.alive());
                if (last == null || op.downs.contains(last) || !single && last.body.y() <= PosLong.blockY(sh.top) + 1 - op.spacing)
                    for (B b : order)
                        if (!op.sent.containsKey(b) && AiSquadsBase.alive(b)) {
                            op.sent.put(b, tick);
                            break;
                        }
                if (all) {
                    AiHatchBase.phase(op, OVER, tick);
                    return null;
                }
                if (op.sent.containsKey(bot) && !op.downs.contains(bot)) {
                    if (op.hatch != null) staff.open(level, bot, op.hatch);
                    staff.moveFiring(s, bot, sh.out, staff.run(), onward(staff, sh), tick, "down the ladder of a shaft, one after another", 0.6);
                    return onward(staff, sh);
                }
                if (bot == op.holder) {
                    if (op.downs.contains(bot) && !AiSquadsBase.alive(bot)) return null;
                    staff.moveFiring(s, bot, sh.out, staff.walk(), onward(staff, sh), tick, "at the foot of the shaft holding its way out till the next is down", 0.6);
                    return onward(staff, sh);
                }
                if (op.downs.contains(bot)) return null;
                // the others and the security up by the hatch, watching it
                staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, bot == op.guard ? "by the hatch, its security while the others go down" : "by the hatch, waiting to go down",
                        RIM);
                return hatch;
            }
            default -> {
                return null;
            }
        }
    }

    /** on from the grenade (or none) to going down: held already at the foot (seen, heard), they hold instead */
    static <B extends AiBotBase, S, V, H> void toDown(Phases<B, S, V, H> staff, Op<B, H> op, Object level, long tick) {
        int why = AiHatchBase.sign(op, tick);
        if (why >= 0) hold(staff, op, why, level, tick);
        else if (barred(op, level, tick)) smokeOrHold(op, tick);
        else AiHatchBase.phase(op, DOWN, tick);
    }

    /** the shaft cost one going down it not long ago, on this way down or one before it: none goes down it but under smoke */
    private static <B extends AiBotBase, H> boolean barred(Op<B, H> op, Object level, long tick) {
        Long cost = AiHatchBase.<B, H>of(level).costly.get(op.shaft.top);
        return cost != null && tick - cost < COSTLY_MEMORY;
    }

    /** a shaft barred, nothing heard from its foot: smoke down it first, with none left they hold its hatch */
    private static <B extends AiBotBase, H> void smokeOrHold(Op<B, H> op, long tick) {
        op.smoker = op.smoked ? null : smoker(op);
        op.lastSign = tick;
        AiHatchBase.phase(op, op.smoker == null ? CONTAIN : HELD, tick);
        if (op.smoker != null) return;
        op.smoked = true;
        contained++;
    }

    /** the one to drop smoke down the shaft: alive, with some, not sent down it, not over it; null: none */
    private static <B extends AiBotBase, H> @Nullable B smoker(Op<B, H> op) {
        for (B b : op.members)
            if (AiSquadsBase.alive(b) && b.smokes > 0 && !op.sent.containsKey(b) && !AiHatchBase.overColumn(op.shaft, b)) return b;
        return null;
    }

    /** the foot found held: none more sent, those on the upper half of the ladder back up it; smoke down, else they hold */
    static <B extends AiBotBase, S, V, H> void hold(Phases<B, S, V, H> staff, Op<B, H> op, int why, Object level, long tick) {
        held++;
        heldWhy[why]++;
        op.lastSign = tick;
        // (the fallen on the ladder and a fallen holder told once: else the same sign came every tick, for good)
        for (B b : op.members) if (op.sent.containsKey(b) && !op.downs.contains(b) && !b.body.alive()) op.downs.add(b);
        if (op.holder != null && !op.holder.body.alive()) op.holder = null;
        AiHatchBase.<B, H>of(level).held.put(op.shaft.top, tick);
        if (AiHatchBase.lost(op)) AiHatchBase.<B, H>of(level).costly.put(op.shaft.top, tick);
        double mid = (PosLong.blockY(op.shaft.top) + PosLong.blockY(op.shaft.foot)) / 2.0;
        for (B b : op.members)
            if (op.sent.containsKey(b) && !op.downs.contains(b) && AiSquadsBase.alive(b) && b.body.y() > mid) op.backing.add(b);
        // a way round it first (once): none more down it
        if (!op.bypassTried) {
            op.bypassTried = true;
            B from = null;
            for (B b : op.members) if (AiSquadsBase.alive(b) && !op.sent.containsKey(b)) from = from == null ? b : from;
            if (from == null) for (B b : op.backing) if (AiSquadsBase.alive(b)) from = b;
            TacticalMapBase map = staff.map(level);
            long start = from == null ? Long.MIN_VALUE : PathSearch.snap(map, from.body.x(), from.body.y(), from.body.z());
            if (start != Long.MIN_VALUE && op.goal != Long.MIN_VALUE && AiHatchBase.bypass(staff, AiHatchBase.<B, H>of(level), level, op.team, op.shaft, start, op.goal, op.through, tick)) {
                bypassHeld++;
                AiHatchBase.phase(op, BYPASS, tick);
                return;
            }
        }
        if (op.smoked) {
            AiHatchBase.phase(op, CONTAIN, tick);
            contained++;
            return;
        }
        op.smoker = smoker(op);
        if (op.smoker == null) {
            op.smoked = true;
            AiHatchBase.phase(op, CONTAIN, tick);
            contained++;
        } else AiHatchBase.phase(op, HELD, tick);
    }

    /** held, smoke going down: the one with it to the rim and drops it down the middle; the others off the hatch */
    static <B extends AiBotBase, S, V, H> @Nullable V held(Phases<B, S, V, H> staff, Op<B, H> op, S s, B bot, Object level, long tick) {
        Shaft sh = op.shaft;
        V hatch = mid(staff, sh);
        if (op.smokeAt != Long.MIN_VALUE ? tick - op.smokeAt >= SMOKE_SETTLE : tick - op.phaseAt > SMOKE_MAX || op.smoker == null || !AiSquadsBase.alive(op.smoker)) {
            if (op.smokeAt == Long.MIN_VALUE && op.first) {
                // no smoke got down: down without it, one at a time (a shaft that cost one lately: none)
                op.first = false;
                if (barred(op, level, tick)) {
                    op.smoked = true;
                    smokeOrHold(op, tick);
                } else AiHatchBase.phase(op, DOWN, tick);
                return hatch;
            }
            op.smoked = true;
            if (op.smokeAt == Long.MIN_VALUE) {
                AiHatchBase.phase(op, CONTAIN, tick);
                contained++;
                return hatch;
            }
            // down under the cloud, close one after another; those called back go again
            for (B b : op.backing) op.sent.remove(b);
            op.backing.clear();
            op.spacing = FAST_SPACING;
            AiHatchBase.phase(op, DOWN, tick);
            return hatch;
        }
        if (op.backing.contains(bot)) {
            staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, "back up the ladder: the shaft's foot is held", RIM);
            return hatch;
        }
        if (bot == op.smoker && op.smokeAt == Long.MIN_VALUE) {
            smokerTicks[0]++;
            staff.moveFiring(s, bot, sh.rim, staff.run(), hatch, tick, op.first ? "at the hatch, smoke down the shaft: too deep for a grenade" : "at the hatch, smoke down the shaft: its foot is held",
                    AiHatchBase.overColumn(sh, bot) ? 0.2 : 0.6);
            // (at the rim's edge by the hatch it is over the hatch itself: the others are what keeps it from the drop,
            // and it steps back to the rim's middle first)
            boolean self = AiHatchBase.overColumn(sh, bot), rimmed = AiHatchBase.at(bot, sh.rim, self ? 0.3 : 0.8) && !self, overIt = rimmed && AiHatchBase.overOthers(op, bot);
            if (rimmed) smokerTicks[1]++;
            if (overIt) smokerTicks[2]++;
            if (rimmed && !overIt && bot.smokes > 0) {
                if (op.hatch != null) staff.open(level, bot, op.hatch);
                if (op.hatch != null && !staff.open(level, op.hatch)) smokerTicks[3]++;
                if (op.hatch == null || staff.open(level, op.hatch)) {
                    V burst = mid(staff, sh.foot, 0.2);
                    float yaw = bot.body.yRot();
                    Object thrown = staff.smoke(level, bot, yaw, 90F, burst, DROP_FORCE, DROP_FORCE);
                    staff.place(thrown, hatch);
                    staff.smokeThrown();
                    bot.smokes--;
                    staff.keepSmokes(bot);
                    op.smokeAt = tick;
                    smokedDown++;
                }
            }
            return hatch;
        }
        if (op.downs.contains(bot) || op.sent.containsKey(bot)) return null;
        staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, "off the hatch, smoke going down the shaft", RIM);
        return hatch;
    }

    /**
     * None goes down: two of it watch the hatch from beside it (not over it, in the fire up the shaft), the others off
     * it; CONTAIN_MAX with nothing more from the foot, and they try again (one after another, as at first)
     */
    static <B extends AiBotBase, S, V, H> @Nullable V contain(Phases<B, S, V, H> staff, Op<B, H> op, S s, B bot, Object level, long tick) {
        Shaft sh = op.shaft;
        V hatch = mid(staff, sh);
        if (op.signTick != tick) {
            op.signTick = tick;
            if (AiHatchBase.sign(op, tick) >= 0) {
                op.lastSign = tick;
                AiHatchBase.<B, H>of(level).held.put(sh.top, tick);
                for (B b : op.members) if (op.sent.containsKey(b) && !op.downs.contains(b) && !b.body.alive()) op.downs.add(b);
                if (op.holder != null && !op.holder.body.alive()) op.holder = null;
            }
        }
        // (the shaft cost one of it already: none more goes down it, they hold the hatch till the op is over; cost one of
        // a way down before this: till that is long enough ago)
        if (!AiHatchBase.lost(op) && !barred(op, level, tick) && tick - op.lastSign >= CONTAIN_MAX) {
            for (B b : op.backing) op.sent.remove(b);
            op.backing.clear();
            op.spacing = SPACING;
            AiHatchBase.phase(op, DOWN, tick);
            return hatch;
        }
        if (op.downs.contains(bot) || op.sent.containsKey(bot) && !op.backing.contains(bot)) return null;
        B second = null;
        for (B b : op.members)
            if (b != op.guard && AiSquadsBase.alive(b) && !op.downs.contains(b) && !op.sent.containsKey(b)) {
                second = b;
                break;
            }
        boolean watch = bot == op.guard || bot == second || op.guard == null && bot == op.members.get(0);
        if (watch && !op.backing.contains(bot)) {
            staff.moveFiring(s, bot, sh.rim, staff.walk(), hatch, tick, "beside the hatch, watching the shaft: its foot is held", 0.8);
            return hatch;
        }
        staff.moveFiring(s, bot, sh.back, staff.run(), hatch, tick, op.backing.contains(bot) ? "back up the ladder: the shaft's foot is held" : "off the hatch, its foot held: none goes down",
                RIM);
        return hatch;
    }
}
