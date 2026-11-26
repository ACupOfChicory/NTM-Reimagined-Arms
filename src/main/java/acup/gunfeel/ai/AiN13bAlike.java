package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiEntryBase.Op;
import acup.gunfeel.host.Body;
import net.minecraft.world.phys.Vec3;

/**
 * N13b's check, to go with its cleanup: core's going in (AiEntryBase.entering of one entry, and watchIn from advance)
 * against the former code run dry right after it (AiEnterOld) on a copy of the entry as it was before core's. entering:
 * its answer by raw bits and its why (lookWhy as the former Look's), what it did (core's through a recording staff, the
 * former code's journal), a throw alike, and the entry's inAt, deadSeen, downIn and killer, cornerAims and heldAfter.
 * watchIn: those fields and heldAfter.
 */
final class AiN13bAlike implements AiEntryBase.EnterCheck {
    static @Nullable AiN13bAlike on;

    long enters, watches, differ;
    /** entering's answers: none, at its corner, held by the way in, in at a killer; its throws; watchIn's falls (killer found) */
    long none, corner, held, killer, threw, fell;
    String first = "";

    private final List<String> journal = new ArrayList<>();

    /** the staff it was given, its doings journaled */
    private final class Rec implements AiEntryBase.Staff<Vec3> {
        final AiEntryBase.Staff<Vec3> s;

        Rec(AiEntryBase.Staff<Vec3> s) {
            this.s = s;
        }

        @Override public CellSource map(Object level) { return s.map(level); }
        @Override public VoxelRay.Source voxels(Object level) { return s.voxels(level); }
        @Override public acup.gunfeel.host.EntityView entities(Object level) { return s.entities(level); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return s.vectors(); }
        @Override public Vec3 zero() { return s.zero(); }
        @Override public boolean hidden() { return s.hidden(); }
        @Override public boolean sliceOn() { return s.sliceOn(); }
        @Override public boolean fragOn() { return s.fragOn(); }
        @Override public boolean powder() { return s.powder(); }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3> planStick(Object level, double x, double eye, double z, Vec3 at, java.util.function.Predicate<Vec3> safe) {
            journal.add("planStick");
            return s.planStick(level, x, eye, z, at, safe);
        }

        @Override
        public void go(AiBotBase bot, long cell, double radius, PathSearch.Cost costs) {
            journal.add("go " + cell + " " + radius + " " + costs);
            s.go(bot, cell, radius, costs);
        }

        @Override
        public void goOut(AiBotBase bot, long front, double ox, double oz) {
            journal.add("goOut " + front);
            s.goOut(bot, front, ox, oz);
        }

        @Override
        public void halt(AiBotBase bot) {
            journal.add("halt");
            s.halt(bot);
        }

        @Override
        public void open(Object level, AiBotBase bot, long cell) {
            journal.add("open " + cell);
            s.open(level, bot, cell);
        }

        @Override
        public Body threwInto(Object so, AiBotBase bot, Object level, AiGrenadesBase.Throw<Vec3> t, boolean powder, long tick) {
            journal.add("threwInto");
            return s.threwInto(so, bot, level, t, powder, tick);
        }

        @Override
        public void stack(AiBotBase bot, long until) {
            journal.add("stackUntil " + until);
            s.stack(bot, until);
        }

        @Override
        public void creep(AiBotBase bot, long cell) {
            journal.add("creep " + cell);
            s.creep(bot, cell);
        }
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    private static boolean sameBits(@Nullable Vec3 a, @Nullable Vec3 b) {
        if (a == null || b == null) return a == b;
        return Double.doubleToRawLongBits(a.x) == Double.doubleToRawLongBits(b.x) && Double.doubleToRawLongBits(a.y) == Double.doubleToRawLongBits(b.y)
                && Double.doubleToRawLongBits(a.z) == Double.doubleToRawLongBits(b.z);
    }

    /** the entry as the former code reads it: what entering and watchIn read; inAt, deadSeen, downIn and killer its own */
    private static Op<AiBot, Vec3> copy(Op<AiBot, Vec3> o) {
        Op<AiBot, Vec3> c = new Op<>(Vec3.ZERO);
        c.plan = o.plan;
        c.way = o.way;
        c.room = o.room;
        c.phase = o.phase;
        c.phaseAt = o.phaseAt;
        c.exposed = o.exposed;
        c.inner = o.inner;
        c.places.addAll(o.places);
        c.members.addAll(o.members);
        c.done.addAll(o.done);
        c.inAt.putAll(o.inAt);
        c.deadSeen = o.deadSeen;
        c.downIn = o.downIn;
        c.killer = o.killer;
        return c;
    }

    private void sameFields(String at, Op<AiBot, Vec3> op, Op<AiBot, Vec3> c) {
        if (!c.inAt.equals(op.inAt)) differs(at + "inAt: " + op.inAt + ", the former code " + c.inAt);
        if (c.deadSeen != op.deadSeen) differs(at + "deadSeen: " + op.deadSeen + ", the former code " + c.deadSeen);
        if (c.downIn != op.downIn) differs(at + "downIn: " + op.downIn + ", the former code " + c.downIn);
        if (!sameBits(c.killer, op.killer)) differs(at + "killer: " + op.killer + ", the former code " + c.killer);
        if (c.phase != op.phase) differs(at + "phase: " + op.phase + ", the former code " + c.phase);
    }

    @SuppressWarnings("unchecked")
    private static Op<AiBot, Vec3> cast(Op<?, ?> op) {
        return (Op<AiBot, Vec3>) op;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends AiBotBase, V> @Nullable V entering(AiEntryBase.Staff<V> staff, Op<B, V> o, AiRooms.Plan plan, B bot, int i, long tick) {
        enters++;
        Op<AiBot, Vec3> op = cast(o), c = copy(op);
        int corners0 = AiEntryBase.cornerAims, held0 = AiEntryBase.heldAfter;
        long fell0 = op.downIn;
        journal.clear();
        AiEntryBase.lookWhy = 0;
        Vec3 r;
        RuntimeException thrown = null;
        try {
            r = AiEntryBase.entering((AiEntryBase.Staff<Vec3>) new Rec((AiEntryBase.Staff<Vec3>) staff), op, plan, (AiBot) bot, i, tick);
        } catch (RuntimeException e) {
            thrown = e;
            r = null;
        }
        byte why = AiEntryBase.lookWhy;
        if (thrown != null) threw++;
        else if (r == null) none++;
        else if (why == AiEntryBase.CORNER) corner++;
        else if (why == AiEntryBase.HELD) held++;
        else killer++;
        if (fell0 == Long.MIN_VALUE && op.downIn != Long.MIN_VALUE) fell++;
        AiEnterOld.cornerAims = 0;
        AiEnterOld.heldAfter = 0;
        AiEnterOld.journal.clear();
        String at = "entering at " + tick + ", ";
        AiEntry.Look old;
        try {
            old = AiEnterOld.entering(c, plan, (AiBot) bot, i, tick);
            if (thrown != null) differs(at + "core's threw " + thrown + ", the former code not");
        } catch (RuntimeException e) {
            if (thrown == null || thrown.getClass() != e.getClass()) differs(at + "the former code threw " + e + ", core's " + thrown);
            old = null;
        }
        if (thrown == null) {
            if (!sameBits(old == null ? null : old.at(), r)) differs(at + "answer: " + r + ", the former code " + (old == null ? null : old.at()));
            AiThoughts.Why w = why == AiEntryBase.CORNER ? AiThoughts.Why.ENTRY_CORNER : why == AiEntryBase.HELD ? AiThoughts.Why.ENTRY_HELD : AiThoughts.Why.ENTRY_KILLER;
            if (old != null && r != null && old.why() != w) differs(at + "why: " + w + ", the former code " + old.why());
        }
        if (!AiEnterOld.journal.equals(journal)) differs(at + "doings: " + journal + ", the former code " + AiEnterOld.journal);
        sameFields(at, op, c);
        if (AiEnterOld.cornerAims != AiEntryBase.cornerAims - corners0) differs(at + "cornerAims: +" + (AiEntryBase.cornerAims - corners0) + ", the former code +" + AiEnterOld.cornerAims);
        if (AiEnterOld.heldAfter != AiEntryBase.heldAfter - held0) differs(at + "heldAfter: +" + (AiEntryBase.heldAfter - held0) + ", the former code +" + AiEnterOld.heldAfter);
        if (thrown != null) throw thrown;
        return (V) r;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends AiBotBase, V> void watchIn(AiEntryBase.Staff<V> staff, Op<B, V> o, AiRooms.Plan plan, long tick) {
        watches++;
        Op<AiBot, Vec3> op = cast(o), c = copy(op);
        int held0 = AiEntryBase.heldAfter;
        long fell0 = op.downIn;
        AiEntryBase.watchIn((AiEntryBase.Staff<Vec3>) staff, op, plan, tick);
        if (fell0 == Long.MIN_VALUE && op.downIn != Long.MIN_VALUE) fell++;
        AiEnterOld.heldAfter = 0;
        String at = "watchIn at " + tick + ", ";
        try {
            AiEnterOld.watchIn(c, plan, tick);
        } catch (RuntimeException e) {
            differs(at + "the former code threw " + e);
            return;
        }
        sameFields(at, op, c);
        if (AiEnterOld.heldAfter != AiEntryBase.heldAfter - held0) differs(at + "heldAfter: +" + (AiEntryBase.heldAfter - held0) + ", the former code +" + AiEnterOld.heldAfter);
    }

    boolean agrees() {
        return enters > 0 && differ == 0;
    }

    /** the part the stands go through every run: its corner looked at (one killed in there going in: not every run; counted) */
    boolean complete() {
        return corner > 0;
    }

    String info() {
        return enters + " entering (" + none + " none, " + corner + " corner, " + held + " held, " + killer + " killer, " + threw + " threw), " + watches + " watchIn, "
                + fell + " fell, " + differ + " differ" + (differ > 0 ? "; first: " + first : "");
    }
}
