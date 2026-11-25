package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * N12a's check, gone with its cleanup: AiEntry's former advance and what it called (decide, again, hand, in, the
 * slicing's begin and end, the wait, the hold, going in), as they were (a088747), run dry on a copy of an entry after
 * core's AiEntryBase.advance: its counts, fates and why its own (set from core's before), what core's call asked (the
 * thrower found, whether a throw was free to plan, the slicing found, who came through) answered as core was answered,
 * the stand's first thrower kept, not told (AiN12Alike).
 */
final class AiEntryAdvanceOld {
    private static final int STACK = AiEntryBase.STACK, SLICE = AiEntryBase.SLICE, FRAG = AiEntryBase.FRAG, WAIT = AiEntryBase.WAIT, HOLD = AiEntryBase.HOLD,
            GO = AiEntryBase.GO, OVER = AiEntryBase.OVER;
    static final int FRAG_AGAIN = AiEntryBase.FRAG_AGAIN;
    static final double OFF_PLACE = 2.5;
    static final int WAIT_GRACE = 20;
    static final int FRAG_MAX = 60;
    static final int WAIT_SECOND = 100, STACK_MAX = 400;
    static final int GO_MAX = 100;
    static final int SLICE_MAX = 160;
    static final int HOLD_STALE = 40, HOLD_MAX = 400;
    static final int ENTER_AIM = 20;
    static final int HOLD_AFTER = 60;
    static final int HAND_MAX = 20;

    static int entries, noFragFought, unstacked, noPlan, throwerLost, handedOn, inBeforeBlast, offBeforeBlast, held, heldOut, goes, slices, sliceSeen;
    static long goTicks;
    static long fragLast, goLast;
    static final int[] why = new int[5];
    static final List<String> fates = new ArrayList<>();

    /** what core's call was answered (AiN12Alike sets them), and what this one asked */
    static int throwersAsked, planFreesAsked, slicesAsked, watches;
    static @Nullable AiBot throwerWas;
    static int[] whyBy = new int[5];
    static boolean planFreeWas, sliceWas;
    static final List<AiBot> firsts = new ArrayList<>(1);
    /** the fates the staff's slicing and watching wrote in core's call, a list per call in order; written again here */
    static final List<List<String>> staffFates = new ArrayList<>();
    static int staffAt;

    private AiEntryAdvanceOld() {
    }

    private static @Nullable AiBot thrower() {
        throwersAsked++;
        for (int i = 0; i < 5; i++) why[i] += whyBy[i];
        return throwerWas;
    }

    private static boolean planFree() {
        planFreesAsked++;
        return planFreeWas;
    }

    private static boolean sliceAsked() {
        slicesAsked++;
        staffWrote();
        return sliceWas;
    }

    private static void staffWrote() {
        if (staffAt < staffFates.size()) for (String f : staffFates.get(staffAt++)) fate(f);
    }

    private static void watched(Op<AiBot, Vec3> op, long tick) {
        watches++;
        staffWrote();
    }

    private static long cell(double x, double y, double z) {
        return BlockPos.asLong(Mth.floor(x), Mth.floor(y + 0.2), Mth.floor(z));
    }

    static void advance(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (op.plan != null && (op.phase == GO || op.phase == OVER) && tick - op.phaseAt <= GO_MAX + ENTER_AIM + HOLD_AFTER) watched(op, tick);
        op.members.removeIf(b -> !AiSquads.live(b));
        switch (op.phase) {
            case STACK -> {
                if (op.members.isEmpty()) {
                    // none on its way yet (or all down): the wait starts with the first
                    op.phaseAt = tick;
                    return;
                }
                boolean all = true;
                for (int i = 0; i < op.members.size(); i++) {
                    AiBot b = op.members.get(i);
                    all &= b.mover.goalIs(op.places.get(i)[0]) && b.mover.arrived();
                }
                long waited = tick - op.phaseAt;
                if (!(all && (op.members.size() >= Math.min(2, op.slots.length) || waited >= WAIT_SECOND) || waited >= STACK_MAX)) return;
                // a foe gone after in there a moment ago: its grenade first, the slicing after it; else the slicing
                // first (a foe it shows: the grenade then)
                if (all && !live(op, tick) && sliceNow(op, level, tick)) return;
                decide(op, level, tick, all);
            }
            case SLICE -> {
                boolean over = tick - op.phaseAt > SLICE_MAX, going = false;
                for (int k = 0; k < op.slicers.size(); k++) {
                    AiBot b = op.slicers.get(k);
                    if (!AiSquads.live(b)) continue;
                    // a foe in its sight or a shot at it: the slicing is over, they fight as ever
                    if (b.memory.shotTick() >= op.phaseAt || seen(op, b)) {
                        over = true;
                        break;
                    }
                    if (op.arcAt[k] < op.arcs.get(k).length) going = true;
                }
                if (!over && going) return;
                for (AiBot b : op.slicers) if (AiSquads.live(b)) aimAtSeen(op, b);
                if (!op.decided) decide(op, level, tick, true);
                else if (op.sliceFoe) again(op, level, tick);
                else phase(op, GO, tick);
            }
            default -> advanceRest(op, level, tick);
        }
    }

    private static boolean live(Op<AiBot, Vec3> op, long tick) {
        return op.liveAt != Long.MIN_VALUE && op.liveAt >= op.fragSeen && tick - op.liveAt <= FRAG_AGAIN;
    }

    private static boolean sliceNow(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (op.sliced) return false;
        op.sliced = true;
        if (!sliceAsked()) return false;
        slices++;
        phase(op, SLICE, tick);
        return true;
    }

    private static void go(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (!sliceNow(op, level, tick)) phase(op, GO, tick);
    }

    private static boolean seen(Op<AiBot, Vec3> op, AiBot b) {
        for (TargetMemory.Contact c : b.memory.contacts()) if (c.state == TargetMemory.State.VISIBLE) return true;
        return false;
    }

    private static void aimAtSeen(Op<AiBot, Vec3> op, AiBot b) {
        if (op.plan == null) return;
        for (TargetMemory.Contact c : b.memory.contacts()) {
            if (c.state != TargetMemory.State.VISIBLE || op.plan.room(cell(c.x, c.y + 0.2, c.z)) != op.room) continue;
            if (!op.sliceFoe) sliceSeen++;
            op.sliceFoe = true;
        }
    }

    private static void again(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        boolean armed = false;
        for (AiBot b : op.members) armed |= b.grenades > 0;
        op.thrower = armed ? thrower() : null;
        if (op.thrower != null) {
            fate("the slicing showed a foe in there: a grenade again");
            op.tries = 0;
            op.handing = Long.MIN_VALUE;
            phase(op, FRAG, tick);
            return;
        }
        held++;
        op.funnelAt = tick;
        fate("the slicing showed a foe in there: held by the way in");
        phase(op, HOLD, tick);
    }

    private static boolean inSight(Op<AiBot, Vec3> op) {
        if (op.plan == null) return false;
        for (AiBot b : op.members)
            for (TargetMemory.Contact c : b.memory.contacts())
                if (c.state == TargetMemory.State.VISIBLE && op.plan.room(cell(c.x, c.y + 0.2, c.z)) == op.room) return true;
        return false;
    }

    private static void decide(Op<AiBot, Vec3> op, ServerLevel level, long tick, boolean all) {
        op.decided = true;
        // (in before all were beside it: late already, no slicing after)
        if (!all) op.sliced = true;
        entries++;
        int[] w0 = why.clone();
        boolean live = live(op, tick) || op.sliceFoe;
        boolean noFrag = op.noFrag && !live;
        op.fragPlace = op.fragSeen != Long.MIN_VALUE && !live;
        op.thrower = all && !noFrag ? thrower() : null;
        if (noFrag) {
            noFragFought++;
            fate("a room fought in, no grenade: too big, or one of its side or one to be spared there");
        } else if (!all) {
            unstacked++;
            fate("in before all were beside it (" + op.members.size() + " there)");
        } else if (op.thrower == null) {
            noPlan++;
            fate("no throw found: none in the room " + (why[0] - w0[0]) + ", one of it not behind the wall " + (why[1] - w0[1]) + ", another of its side " + (why[2] - w0[2])
                    + ", a player " + (why[3] - w0[3]) + ", one to be spared " + (why[4] - w0[4]) + "; with a grenade " + armed(op));
        }
        if (op.thrower != null) phase(op, FRAG, tick);
        else in(op, level, tick);
        if (op.thrower != null && AiEntryBase.firstThrower != null) firsts.add(op.thrower);
    }

    private static void advanceRest(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        switch (op.phase) {
            case FRAG -> {
                if (op.handing != Long.MIN_VALUE) {
                    hand(op, level, tick);
                    return;
                }
                AiBot t = op.thrower;
                boolean down = t == null || !AiSquads.live(t), stuck = !down && t.mover.goal() == op.front && t.mover.failed(), late = tick - op.phaseAt > FRAG_MAX;
                if (down || stuck || late) {
                    // the thrower lost before its throw (shot stepping out, no way out before the opening, out of time):
                    // another of it with a grenade throws, if one has a throw; only then in without one
                    throwerLost++;
                    if (t != null) op.tried.add(t);
                    op.tries = 0;
                    op.thrower = null;
                    op.handing = tick;
                    op.why0 = why.clone();
                    op.lostHow = down ? "down" : stuck ? "with no way out" : "out of time";
                    hand(op, level, tick);
                }
            }
            case WAIT -> {
                // (the stands: one of it in the room before its own grenade has burst)
                if (op.plan != null)
                    for (AiBot b : op.members)
                        if (!op.inEarly.contains(b) && op.plan.room(cell(b.mob.getX(), b.mob.getY(), b.mob.getZ())) == op.room) {
                            op.inEarly.add(b);
                            inBeforeBlast++;
                        }
                if (tick - op.phaseAt > WAIT_GRACE)
                    for (int i = 0; i < op.members.size() && i < op.places.size(); i++) {
                        AiBot b = op.members.get(i);
                        long c = op.places.get(i)[1];
                        double dx = b.mob.getX() - BlockPos.getX(c) - 0.5, dz = b.mob.getZ() - BlockPos.getZ(c) - 0.5;
                        if (!op.offEarly.contains(b) && dx * dx + dz * dz > OFF_PLACE * OFF_PLACE) {
                            op.offEarly.add(b);
                            offBeforeBlast++;
                        }
                    }
                Entity g = level.getEntity(op.fragId);
                if (g == null || g.isRemoved() || tick - op.phaseAt > AiGrenades.FUSE + 10) go(op, level, tick);
            }
            case HOLD -> {
                // (a foe of the room in sight of one of them: still held)
                if (inSight(op)) op.funnelAt = tick;
                boolean stale = tick - op.funnelAt > HOLD_STALE, late = tick - op.phaseAt > HOLD_MAX;
                if (late) heldOut++;
                if (stale || late) {
                    fate("held by the way in " + (tick - op.phaseAt) + " ticks, in: " + (late ? "out of time" : "the foe no more gone after"));
                    go(op, level, tick);
                }
            }
            case GO -> {
                if (op.done.containsAll(op.members) || tick - op.phaseAt > GO_MAX) {
                    // (the stands: from in to all of it there, those it went in with)
                    if (op.done.containsAll(op.members) && !op.members.isEmpty()) {
                        goTicks += tick - op.phaseAt;
                        goes++;
                    }
                    phase(op, OVER, tick);
                }
            }
            default -> {
            }
        }
    }

    private static void phase(Op<AiBot, Vec3> op, int phase, long tick) {
        op.phase = phase;
        op.phaseAt = tick;
        if (phase == FRAG) fragLast = tick;
        if (phase == GO) goLast = tick;
    }

    private static void hand(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        int armed = 0;
        for (AiBot b : op.members) if (b.grenades > 0 && !op.tried.contains(b)) armed++;
        if (armed > 0 && !planFree() && tick - op.handing < HAND_MAX) return;
        op.thrower = armed > 0 ? thrower() : null;
        // a soldier reloading or lying may be ready in a moment
        if (op.thrower == null && armed > 0 && tick - op.handing < HAND_MAX && why[0] == op.why0[0] && why[1] == op.why0[1] && why[2] == op.why0[2] && why[3] == op.why0[3] && why[4] == op.why0[4]) return;
        op.handing = Long.MIN_VALUE;
        if (op.thrower != null) {
            handedOn++;
            fate("thrower " + op.lostHow + ", handed on");
            phase(op, FRAG, tick);
            return;
        }
        fate("thrower " + op.lostHow + ", in without one: " + (armed == 0 ? "none else with a grenade" : "no throw found: none in the room " + (why[0] - op.why0[0])
                + ", one of it not behind the wall " + (why[1] - op.why0[1]) + ", another of its side " + (why[2] - op.why0[2]) + ", a player " + (why[3] - op.why0[3]) + ", one to be spared " + (why[4] - op.why0[4])));
        in(op, level, tick);
    }

    private static void in(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (op.funnelAt != Long.MIN_VALUE && tick - op.funnelAt <= HOLD_STALE) {
            held++;
            fate("held by the way in: a foe in there shot one of them down, no grenade");
            phase(op, HOLD, tick);
        } else go(op, level, tick);
    }

    private static void fate(String s) {
        if (fates.size() < 256) fates.add(s);
    }

    private static String armed(Op<AiBot, Vec3> op) {
        int n = 0;
        for (AiBot b : op.members) if (b.grenades > 0) n++;
        return n + " of " + op.members.size();
    }
}
