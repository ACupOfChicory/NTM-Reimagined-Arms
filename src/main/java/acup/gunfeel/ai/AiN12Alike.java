package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N12a's check, to go with its cleanup: core's advance (AiEntryBase) against the former code run dry right after it
 * (AiEntryAdvanceOld) on a copy of the entry as it was before core's: the entry's own fields after, the counts, the
 * fates, why, fragLast and goLast, what each asked (the thrower, whether a throw was free, the slicing, who came
 * through) and the stand's first thrower; the stand is told of it after both. What core's thrower, slicing and
 * watchIn wrote on the entry (hurts, spared; the slicers and their arcs; who came through, the one killed in there)
 * the copy takes from core's after: they are N11's and N13's, the former code but asked for them.
 */
final class AiN12Alike {
    static @Nullable AiN12Alike on;

    long calls, differ, faults;
    /** the parts gone from, to (by phase), each call */
    final long[][] moves = new long[7][7];
    String first = "";

    private int slicesAsked, watches;
    private boolean sliceWas;

    private final AiEntryBase.Staff<Vec3> rec = new AiEntryBase.Staff<>() {
        @Override public CellSource map(Object level) { return AiEntry.STAFF.map(level); }
        @Override public VoxelRay.Source voxels(Object level) { return AiEntry.STAFF.voxels(level); }
        @Override public acup.gunfeel.host.EntityView entities(Object level) { return AiEntry.STAFF.entities(level); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return AiEntry.STAFF.vectors(); }
        @Override public Vec3 zero() { return AiEntry.STAFF.zero(); }
        @Override public boolean hidden() { return AiEntry.STAFF.hidden(); }
        @Override public boolean fragOn() { return AiEntry.STAFF.fragOn(); }
        @Override public boolean powder() { return AiEntry.STAFF.powder(); }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3> planStick(Object level, double x, double eye, double z, Vec3 at, java.util.function.Predicate<Vec3> safe) {
            return AiEntry.STAFF.planStick(level, x, eye, z, at, safe);
        }

        @Override
        public boolean slice(Op<?, Vec3> op, Object level) {
            slicesAsked++;
            int n = AiEntryBase.fates.size();
            sliceWas = AiEntry.STAFF.slice(op, level);
            AiEntryAdvanceOld.staffFates.add(new ArrayList<>(AiEntryBase.fates.subList(n, AiEntryBase.fates.size())));
            return sliceWas;
        }

        @Override
        public void watchIn(Op<?, Vec3> op, long tick) {
            watches++;
            int n = AiEntryBase.fates.size();
            AiEntry.STAFF.watchIn(op, tick);
            AiEntryAdvanceOld.staffFates.add(new ArrayList<>(AiEntryBase.fates.subList(n, AiEntryBase.fates.size())));
        }
    };

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    private static Op<AiBot, Vec3> copy(Op<AiBot, Vec3> o) {
        Op<AiBot, Vec3> c = new Op<>(Vec3.ZERO);
        c.plan = o.plan;
        c.way = o.way;
        c.room = o.room;
        c.phase = o.phase;
        c.fragId = o.fragId;
        c.tries = o.tries;
        c.team = o.team;
        c.made = o.made;
        c.phaseAt = o.phaseAt;
        c.nextPlan = o.nextPlan;
        c.lost = o.lost;
        c.front = o.front;
        c.thrower = o.thrower;
        c.tried.addAll(o.tried);
        c.handing = o.handing;
        c.why0 = o.why0;
        c.lostHow = o.lostHow;
        c.aim = o.aim;
        c.noFrag = o.noFrag;
        c.fragSeen = o.fragSeen;
        c.liveAt = o.liveAt;
        c.funnelAt = o.funnelAt;
        c.sliced = o.sliced;
        c.sliceFoe = o.sliceFoe;
        c.decided = o.decided;
        c.exposed = o.exposed;
        c.fragPlace = o.fragPlace;
        c.slots = o.slots;
        c.inner = o.inner;
        c.places.addAll(o.places);
        c.offX = o.offX;
        c.offZ = o.offZ;
        c.members.addAll(o.members);
        c.done.addAll(o.done);
        c.door = o.door;
        c.inEarly.addAll(o.inEarly);
        c.offEarly.addAll(o.offEarly);
        return c;
    }

    /** what core's thrower, slicing and watchIn wrote: the copy takes it as it is after core's */
    private static void after(Op<AiBot, Vec3> o, Op<AiBot, Vec3> c) {
        c.hurts = o.hurts;
        c.spared.addAll(o.spared);
        c.sparedAt = o.sparedAt;
        c.slicers.addAll(o.slicers);
        c.arcs.addAll(o.arcs);
        c.arcAims.addAll(o.arcAims);
        c.arcAt = o.arcAt;
        c.arcSince = o.arcSince;
        c.inAt.putAll(o.inAt);
        c.downIn = o.downIn;
        c.deadSeen = o.deadSeen;
        c.killer = o.killer;
    }

    private static boolean bits(double a, double b) {
        return Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(b);
    }

    private void same(String what, long a, long b) {
        if (a != b) differs(what + ": " + b + ", the former code " + a);
    }

    private void same(String what, boolean a, boolean b) {
        if (a != b) differs(what + ": " + b + ", the former code " + a);
    }

    private void same(String what, @Nullable Object a, @Nullable Object b) {
        if (a != b) differs(what + ": " + b + ", the former code " + a);
    }

    private void sameList(String what, List<?> a, List<?> b) {
        boolean eq = a.size() == b.size();
        for (int i = 0; eq && i < a.size(); i++) eq = a.get(i) == b.get(i);
        if (!eq) differs(what + ": " + b.size() + ", the former code " + a.size());
    }

    void advance(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        calls++;
        int from = op.phase;
        Op<AiBot, Vec3> c = copy(op);
        int[] why0 = AiEntryBase.why.clone();
        AiEntryAdvanceOld.entries = AiEntryBase.entries;
        AiEntryAdvanceOld.noFragFought = AiEntryBase.noFragFought;
        AiEntryAdvanceOld.unstacked = AiEntryBase.unstacked;
        AiEntryAdvanceOld.noPlan = AiEntryBase.noPlan;
        AiEntryAdvanceOld.throwerLost = AiEntryBase.throwerLost;
        AiEntryAdvanceOld.handedOn = AiEntryBase.handedOn;
        AiEntryAdvanceOld.inBeforeBlast = AiEntryBase.inBeforeBlast;
        AiEntryAdvanceOld.offBeforeBlast = AiEntryBase.offBeforeBlast;
        AiEntryAdvanceOld.held = AiEntryBase.held;
        AiEntryAdvanceOld.heldOut = AiEntryBase.heldOut;
        AiEntryAdvanceOld.goes = AiEntryBase.goes;
        AiEntryAdvanceOld.slices = AiEntryBase.slices;
        AiEntryAdvanceOld.sliceSeen = AiEntryBase.sliceSeen;
        AiEntryAdvanceOld.goTicks = AiEntryBase.goTicks;
        AiEntryAdvanceOld.fragLast = AiEntryBase.fragLast;
        AiEntryAdvanceOld.goLast = AiEntryBase.goLast;
        System.arraycopy(why0, 0, AiEntryAdvanceOld.why, 0, 5);
        AiEntryAdvanceOld.fates.clear();
        AiEntryAdvanceOld.fates.addAll(AiEntryBase.fates);
        // core's, what it asked kept; the stand's first thrower told after both
        java.util.function.Consumer<AiBotBase> stand = AiEntryBase.firstThrower;
        List<AiBotBase> told = new ArrayList<>(1);
        if (stand != null) AiEntryBase.firstThrower = told::add;
        slicesAsked = watches = 0;
        sliceWas = false;
        AiEntryAdvanceOld.staffFates.clear();
        AiEntryBase.throwersAsked = AiEntryBase.planFreesAsked = 0;
        AiEntryBase.throwerAsked = null;
        AiEntryBase.asking = true;
        try {
            AiEntryBase.advance(rec, op, level, tick);
        } catch (RuntimeException e) {
            faults++;
            throw e;
        } finally {
            AiEntryBase.asking = false;
            AiEntryBase.firstThrower = stand;
        }
        // the stand told of the first thrower after both: it may kill it (trench), which the former code must not see
        try {
            alike(op, c, from, why0, level, tick, told);
        } finally {
            if (stand != null) for (AiBotBase b : told) stand.accept(b);
        }
    }

    private void alike(Op<AiBot, Vec3> op, Op<AiBot, Vec3> c, int from, int[] why0, ServerLevel level, long tick, List<AiBotBase> told) {
        moves[from][op.phase]++;
        // the former code, dry, on the copy, answered as core's was
        after(op, c);
        for (int i = 0; i < 5; i++) AiEntryAdvanceOld.whyBy[i] = AiEntryBase.why[i] - why0[i];
        AiEntryAdvanceOld.throwerWas = (AiBot) AiEntryBase.throwerAsked;
        AiEntryAdvanceOld.planFreeWas = AiEntryBase.planFreeWas;
        AiEntryAdvanceOld.sliceWas = sliceWas;
        AiEntryAdvanceOld.throwersAsked = AiEntryAdvanceOld.planFreesAsked = AiEntryAdvanceOld.slicesAsked = AiEntryAdvanceOld.watches = 0;
        AiEntryAdvanceOld.staffAt = 0;
        AiEntryAdvanceOld.firsts.clear();
        try {
            AiEntryAdvanceOld.advance(c, level, tick);
        } catch (RuntimeException e) {
            differs("the former code threw " + e);
            return;
        }
        String at = "advance " + from + "->" + op.phase + " at " + tick + ", ";
        same(at + "phase", c.phase, op.phase);
        same(at + "phaseAt", c.phaseAt, op.phaseAt);
        same(at + "thrower", c.thrower, op.thrower);
        same(at + "handing", c.handing, op.handing);
        same(at + "tries", c.tries, op.tries);
        if (!Arrays.equals(c.why0, op.why0)) differs(at + "why0");
        if (!c.lostHow.equals(op.lostHow)) differs(at + "lostHow: " + op.lostHow + ", the former code " + c.lostHow);
        same(at + "decided", c.decided, op.decided);
        same(at + "sliced", c.sliced, op.sliced);
        same(at + "sliceFoe", c.sliceFoe, op.sliceFoe);
        same(at + "fragPlace", c.fragPlace, op.fragPlace);
        same(at + "funnelAt", c.funnelAt, op.funnelAt);
        same(at + "fragId", c.fragId, op.fragId);
        same(at + "noFrag", c.noFrag, op.noFrag);
        same(at + "fragSeen", c.fragSeen, op.fragSeen);
        same(at + "liveAt", c.liveAt, op.liveAt);
        if (!bits(c.hurts, op.hurts)) differs(at + "hurts");
        sameList(at + "tried", c.tried, op.tried);
        sameList(at + "members", c.members, op.members);
        sameList(at + "done", c.done, op.done);
        sameList(at + "inEarly", c.inEarly, op.inEarly);
        sameList(at + "offEarly", c.offEarly, op.offEarly);
        same(at + "entries", AiEntryAdvanceOld.entries, AiEntryBase.entries);
        same(at + "noFragFought", AiEntryAdvanceOld.noFragFought, AiEntryBase.noFragFought);
        same(at + "unstacked", AiEntryAdvanceOld.unstacked, AiEntryBase.unstacked);
        same(at + "noPlan", AiEntryAdvanceOld.noPlan, AiEntryBase.noPlan);
        same(at + "throwerLost", AiEntryAdvanceOld.throwerLost, AiEntryBase.throwerLost);
        same(at + "handedOn", AiEntryAdvanceOld.handedOn, AiEntryBase.handedOn);
        same(at + "inBeforeBlast", AiEntryAdvanceOld.inBeforeBlast, AiEntryBase.inBeforeBlast);
        same(at + "offBeforeBlast", AiEntryAdvanceOld.offBeforeBlast, AiEntryBase.offBeforeBlast);
        same(at + "held", AiEntryAdvanceOld.held, AiEntryBase.held);
        same(at + "heldOut", AiEntryAdvanceOld.heldOut, AiEntryBase.heldOut);
        same(at + "goes", AiEntryAdvanceOld.goes, AiEntryBase.goes);
        same(at + "slices", AiEntryAdvanceOld.slices, AiEntryBase.slices);
        same(at + "sliceSeen", AiEntryAdvanceOld.sliceSeen, AiEntryBase.sliceSeen);
        same(at + "goTicks", AiEntryAdvanceOld.goTicks, AiEntryBase.goTicks);
        same(at + "fragLast", AiEntryAdvanceOld.fragLast, AiEntryBase.fragLast);
        same(at + "goLast", AiEntryAdvanceOld.goLast, AiEntryBase.goLast);
        if (!Arrays.equals(AiEntryAdvanceOld.why, AiEntryBase.why)) differs(at + "why");
        if (!AiEntryAdvanceOld.fates.equals(AiEntryBase.fates)) differs(at + "fates: " + (AiEntryBase.fates.isEmpty() ? "" : AiEntryBase.fates.get(AiEntryBase.fates.size() - 1)));
        same(at + "throwers asked", AiEntryAdvanceOld.throwersAsked, AiEntryBase.throwersAsked);
        same(at + "planFree asked", AiEntryAdvanceOld.planFreesAsked, AiEntryBase.planFreesAsked);
        same(at + "slicing asked", AiEntryAdvanceOld.slicesAsked, slicesAsked);
        same(at + "watchIn", AiEntryAdvanceOld.watches, watches);
        sameList(at + "first thrower", AiEntryAdvanceOld.firsts, told);
    }

    boolean agrees() {
        return calls > 0 && differ == 0;
    }

    /** the parts the stands go through every run (the rest: core's AiEntryDrillTest) */
    boolean complete() {
        int S = AiEntryBase.STACK, F = AiEntryBase.FRAG, W = AiEntryBase.WAIT, G = AiEntryBase.GO, O = AiEntryBase.OVER;
        return moves[S][S] > 0 && moves[S][F] > 0 && moves[S][G] > 0 && moves[F][F] > 0 && moves[W][W] > 0 && moves[W][G] > 0 && moves[G][G] > 0 && moves[G][O] > 0;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        b.append(calls).append(" calls, ").append(differ).append(" differ, ").append(faults).append(" faults; parts");
        for (int i = 0; i < 7; i++)
            for (int j = 0; j < 7; j++)
                if (moves[i][j] > 0) b.append(' ').append(i).append("->").append(j).append(' ').append(moves[i][j]);
        if (differ > 0) b.append("; first: ").append(first);
        return b.toString();
    }
}
