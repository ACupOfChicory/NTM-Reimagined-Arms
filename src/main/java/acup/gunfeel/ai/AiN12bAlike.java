package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;


import acup.gunfeel.ai.AiEntryBase.Op;
import acup.gunfeel.host.Body;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N12b's check, to go with its cleanup: core's step (AiEntryBase.step, and frag in throwing) against the former code
 * run dry right after it (AiEntryStepOld) on a copy of the entry as it was before core's: what each did to the soldier
 * and the world (core's through a recording staff, the former code's journal), its answer, the entry's fields after,
 * the counts and the fates. Where core called in() (N12a's: a throw none could plan, FRAG_TRIES times) the former code
 * counts it, its fates compared up to there and the entry's phase not.
 */
final class AiN12bAlike implements AiEntryBase.FragCheck {
    static @Nullable AiN12bAlike on;

    long calls, differ, faults, frags, fragsInThrowing, ins;
    /** each call by the phase it began in */
    final long[] by = new long[7];
    String first = "";

    private final List<String> journal = new ArrayList<>();
    private @Nullable Vec3 cornerWas, sliceWas;

    final AiEntryBase.Staff<Vec3> rec = new AiEntryBase.Staff<>() {
        @Override public CellSource map(Object level) { return AiEntry.STAFF.map(level); }
        @Override public VoxelRay.Source voxels(Object level) { return AiEntry.STAFF.voxels(level); }
        @Override public acup.gunfeel.host.EntityView entities(Object level) { return AiEntry.STAFF.entities(level); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return AiEntry.STAFF.vectors(); }
        @Override public Vec3 zero() { return AiEntry.STAFF.zero(); }
        @Override public boolean hidden() { return AiEntry.STAFF.hidden(); }
        @Override public boolean slice(Op<?, Vec3> op, Object level) { return AiEntry.STAFF.slice(op, level); }
        @Override public void watchIn(Op<?, Vec3> op, long tick) { AiEntry.STAFF.watchIn(op, tick); }
        @Override public boolean fragOn() { return AiEntry.STAFF.fragOn(); }
        @Override public boolean powder() { return AiEntry.STAFF.powder(); }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3> planStick(Object level, double x, double eye, double z, Vec3 at, java.util.function.Predicate<Vec3> safe) {
            journal.add("planStick " + Double.doubleToRawLongBits(x) + " " + Double.doubleToRawLongBits(eye) + " " + Double.doubleToRawLongBits(z) + " " + at);
            return AiEntry.STAFF.planStick(level, x, eye, z, at, safe);
        }

        @Override
        public void go(AiBotBase bot, long cell, double radius, PathSearch.Cost costs) {
            journal.add("go " + cell + " " + Double.doubleToRawLongBits(radius) + " " + System.identityHashCode(costs));
            AiEntry.STAFF.go(bot, cell, radius, costs);
        }

        @Override
        public void goOut(AiBotBase bot, long front, double ox, double oz) {
            journal.add("costs NONE; goTo " + front + " " + Double.doubleToRawLongBits(0.15) + " " + Double.doubleToRawLongBits(ox) + " " + Double.doubleToRawLongBits(oz));
            AiEntry.STAFF.goOut(bot, front, ox, oz);
        }

        @Override
        public void halt(AiBotBase bot) {
            journal.add("halt");
            AiEntry.STAFF.halt(bot);
        }

        @Override
        public void open(Object level, AiBotBase bot, long cell) {
            journal.add("open " + cell);
            AiEntry.STAFF.open(level, bot, cell);
        }

        @Override
        public Body threwInto(Object s, AiBotBase bot, Object level, AiGrenadesBase.Throw<Vec3> t, boolean powder, long tick) {
            journal.add("threwInto " + t + " " + powder);
            return AiEntry.STAFF.threwInto(s, bot, level, t, powder, tick);
        }

        @Override
        public void stack(AiBotBase bot, long until) {
            journal.add("stackUntil " + until);
            AiEntry.STAFF.stack(bot, until);
        }

        @Override
        public @Nullable Vec3 corner(Op<?, Vec3> op, int i) {
            journal.add("corner " + i);
            return cornerWas = AiEntry.STAFF.corner(op, i);
        }

        @Override
        public Vec3 sliceStep(Op<?, Vec3> op, int k, AiBotBase bot, long tick) {
            journal.add("sliceStep " + k);
            return sliceWas = AiEntry.STAFF.sliceStep(op, k, bot, tick);
        }
    };

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    private void same(String what, long a, long b) {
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

    private @Nullable Op<AiBot, Vec3> copyWas;
    private int fatesWas, frags0, noThrow0, fragsFought0;
    private long fragLast0;

    /** before core's: the copy, the counts, the journal and core's answers cleared */
    private void before(Op<AiBot, Vec3> op) {
        calls++;
        by[op.phase]++;
        copyWas = copy(op);
        fatesWas = AiEntryBase.fates.size();
        frags0 = AiEntryBase.frags;
        noThrow0 = AiEntryBase.noThrow;
        fragsFought0 = AiEntryBase.fragsFought;
        fragLast0 = AiEntryBase.fragLast;
        journal.clear();
        cornerWas = sliceWas = null;
        AiEntryBase.arrivedWas = AiEntryBase.mayPlanWas = -1;
        AiEntryBase.throwWas = null;
        AiEntryBase.thrownWas = null;
    }

    private void old(Op<AiBot, Vec3> c) {
        AiEntryStepOld.frags = frags0;
        AiEntryStepOld.noThrow = noThrow0;
        AiEntryStepOld.fragsFought = fragsFought0;
        AiEntryStepOld.ins = 0;
        AiEntryStepOld.fates.clear();
        AiEntryStepOld.journal.clear();
        AiEntryStepOld.cornerWas = cornerWas;
        AiEntryStepOld.sliceWas = sliceWas;
    }

    /** the former code's, after core's (the same entry's step, or frag in throwing) */
    private void alike(String at, Op<AiBot, Vec3> op, Op<AiBot, Vec3> c, @Nullable Vec3 coreSaid, @Nullable Vec3 oldSaid) {
        if (AiEntryStepOld.ins > 0) ins++;
        same(at + "answer", oldSaid, coreSaid);
        if (!AiEntryStepOld.journal.equals(journal)) differs(at + "doings: " + journal + ", the former code " + AiEntryStepOld.journal);
        if (AiEntryStepOld.ins == 0) {
            same(at + "phase", c.phase, op.phase);
            same(at + "phaseAt", c.phaseAt, op.phaseAt);
        }
        same(at + "tries", c.tries, op.tries);
        same(at + "fragId", c.fragId, op.fragId);
        sameList(at + "members", c.members, op.members);
        sameList(at + "done", c.done, op.done);
        same(at + "frags", AiEntryStepOld.frags, AiEntryBase.frags);
        same(at + "noThrow", AiEntryStepOld.noThrow, AiEntryBase.noThrow);
        same(at + "fragsFought", AiEntryStepOld.fragsFought, AiEntryBase.fragsFought);
        if (AiEntryStepOld.ins == 0) same(at + "fragLast", fragLast0, AiEntryBase.fragLast);
        List<String> made = AiEntryBase.fates.subList(fatesWas, AiEntryBase.fates.size());
        List<String> o = AiEntryStepOld.fates;
        boolean eq = AiEntryStepOld.ins == 0 ? made.equals(o) : made.size() >= o.size() && made.subList(0, o.size()).equals(o);
        if (!eq) differs(at + "fates: " + made + ", the former code " + o);
        if (made.contains("thrown") || made.contains("thrown (a room fought in)")) frags++;
    }

    /** an entry's step: core's, then the former code's on the copy */
    @Nullable Vec3 step(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        before(op);
        Op<AiBot, Vec3> c = copyWas;
        int from = op.phase;
        Vec3 r;
        try {
            r = AiEntryBase.step(rec, op, plan, s, bot, level, tick);
        } catch (RuntimeException e) {
            faults++;
            throw e;
        }
        after(op, c);
        old(c);
        Vec3 o;
        try {
            o = AiEntryStepOld.step(c, plan, s, bot, level, tick);
        } catch (RuntimeException e) {
            differs("the former code threw " + e);
            return r;
        }
        alike("step " + from + "->" + op.phase + " at " + tick + ", ", op, c, r, o);
        return r;
    }

    @Override
    public void before(Op<?, ?> op, Object level) {
        before(cast(op));
    }

    @Override
    public void after(Op<?, ?> op, Object s, AiBotBase bot, Object level, long tick) {
        fragsInThrowing++;
        Op<AiBot, Vec3> o = cast(op), c = copyWas;
        after(o, c);
        old(c);
        try {
            AiEntryStepOld.frag(c, (AiSoldier) s, (AiBot) bot, (ServerLevel) level, tick);
        } catch (RuntimeException e) {
            differs("the former code's frag threw " + e);
            return;
        }
        alike("throwing's frag at " + tick + ", ", o, c, null, null);
    }

    @SuppressWarnings("unchecked")
    private static Op<AiBot, Vec3> cast(Op<?, ?> op) {
        return (Op<AiBot, Vec3>) op;
    }

    boolean agrees() {
        return calls > 0 && differ == 0;
    }

    /** the parts the stands go through every run: steps stacking, throwing, waiting and going in, a grenade thrown */
    boolean complete() {
        return by[AiEntryBase.STACK] > 0 && by[AiEntryBase.FRAG] > 0 && by[AiEntryBase.WAIT] > 0 && by[AiEntryBase.GO] > 0 && frags > 0;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        b.append(calls).append(" calls, ").append(differ).append(" differ, ").append(faults).append(" faults, ").append(frags).append(" thrown, ")
                .append(fragsInThrowing).append(" frags in throwing, ").append(ins).append(" in() after none thrown; by phase");
        for (int i = 0; i < 7; i++) if (by[i] > 0) b.append(' ').append(i).append(':').append(by[i]);
        if (differ > 0) b.append("; first: ").append(first);
        return b.toString();
    }
}
