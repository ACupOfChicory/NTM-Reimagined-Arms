package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiEntryBase.Op;
import acup.gunfeel.host.Body;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N13a's check, to go with its cleanup: core's slicing (AiEntryBase.slice and sliceStep) against the former code run
 * dry right after it (AiSliceOld) on a copy of the entry as it was before core's. slice: its answer, those slicing (the
 * same soldiers, in order), their places, the aims by their raw bits, arcAt and arcSince, the fates. sliceStep: what it
 * did (core's through a recording staff, the former code's journal), its answer by bits, arcAt and arcSince, and
 * slicePoints.
 */
final class AiN13aAlike implements AiEntryBase.SliceCheck {
    static @Nullable AiN13aAlike on;

    long slices, found, steps, differ;
    /** sliceStep's ends: through its places (halt), its walk failed, at a place first, its dwell over, on its way or dwelling */
    long ends, failed, reached, dwelt, under;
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
        @Override public void watchIn(Op<?, Vec3> op, long tick) { s.watchIn(op, tick); }
        @Override public boolean fragOn() { return s.fragOn(); }
        @Override public boolean powder() { return s.powder(); }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3> planStick(Object level, double x, double eye, double z, Vec3 at, java.util.function.Predicate<Vec3> safe) {
            journal.add("planStick");
            return s.planStick(level, x, eye, z, at, safe);
        }

        @Override
        public void go(AiBotBase bot, long cell, double radius, PathSearch.Cost costs) {
            journal.add("go " + cell);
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

        @Override
        public @Nullable Vec3 corner(Op<?, Vec3> op, int i) {
            journal.add("corner " + i);
            return s.corner(op, i);
        }
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    private void same(String what, long a, long b) {
        if (a != b) differs(what + ": " + b + ", the former code " + a);
    }

    private static boolean sameBits(@Nullable Vec3 a, @Nullable Vec3 b) {
        if (a == null || b == null) return a == b;
        return Double.doubleToRawLongBits(a.x) == Double.doubleToRawLongBits(b.x) && Double.doubleToRawLongBits(a.y) == Double.doubleToRawLongBits(b.y)
                && Double.doubleToRawLongBits(a.z) == Double.doubleToRawLongBits(b.z);
    }

    private void sameArrays(String at, Op<AiBot, Vec3> op, Op<AiBot, Vec3> c) {
        if (!Arrays.equals(c.arcAt, op.arcAt)) differs(at + "arcAt: " + Arrays.toString(op.arcAt) + ", the former code " + Arrays.toString(c.arcAt));
        if (!Arrays.equals(c.arcSince, op.arcSince)) differs(at + "arcSince: " + Arrays.toString(op.arcSince) + ", the former code " + Arrays.toString(c.arcSince));
    }

    /** the entry as the former code reads it: what slice and sliceStep read; its arcAt and arcSince its own */
    private static Op<AiBot, Vec3> copy(Op<AiBot, Vec3> o) {
        Op<AiBot, Vec3> c = new Op<>(Vec3.ZERO);
        c.plan = o.plan;
        c.way = o.way;
        c.room = o.room;
        c.members.addAll(o.members);
        c.slicers.addAll(o.slicers);
        c.arcs.addAll(o.arcs);
        c.arcAims.addAll(o.arcAims);
        c.arcAt = o.arcAt.clone();
        c.arcSince = o.arcSince.clone();
        return c;
    }

    @SuppressWarnings("unchecked")
    private static Op<AiBot, Vec3> cast(Op<?, ?> op) {
        return (Op<AiBot, Vec3>) op;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends AiBotBase, V> boolean slice(AiEntryBase.Staff<V> staff, Op<B, V> o, Object level) {
        slices++;
        Op<AiBot, Vec3> op = cast(o), c = copy(op);
        int fatesWas = AiEntryBase.fates.size();
        boolean r = AiEntryBase.slice(staff, o, level);
        if (r) found++;
        AiSliceOld.fates.clear();
        boolean old;
        try {
            old = AiSliceOld.slice(c, (ServerLevel) level);
        } catch (RuntimeException e) {
            differs("the former slice threw " + e);
            return r;
        }
        String at = "slice at " + op.made + ", ";
        if (old != r) differs(at + "answer: " + r + ", the former code " + old);
        if (c.slicers.size() != op.slicers.size()) differs(at + "slicers: " + op.slicers.size() + ", the former code " + c.slicers.size());
        else for (int i = 0; i < op.slicers.size(); i++) {
            if (c.slicers.get(i) != op.slicers.get(i)) differs(at + "slicer " + i);
            if (!Arrays.equals(c.arcs.get(i), op.arcs.get(i))) differs(at + "arc " + i + ": " + Arrays.toString(op.arcs.get(i)) + ", the former code " + Arrays.toString(c.arcs.get(i)));
            Vec3[] a = op.arcAims.get(i), b = c.arcAims.get(i);
            boolean eq = a.length == b.length && a.getClass() == Vec3[].class;
            for (int k = 0; eq && k < a.length; k++) eq = sameBits(b[k], a[k]);
            if (!eq) differs(at + "aims " + i + ": " + Arrays.toString(a) + ", the former code " + Arrays.toString(b));
        }
        sameArrays(at, op, c);
        // (core's fates stop at 256, the former code's list is its own)
        List<String> made = AiEntryBase.fates.subList(fatesWas, AiEntryBase.fates.size());
        List<String> want = AiSliceOld.fates.subList(0, Math.min(AiSliceOld.fates.size(), Math.max(0, 256 - fatesWas)));
        if (!made.equals(want)) differs(at + "fates: " + made + ", the former code " + want);
        return r;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends AiBotBase, V> V sliceStep(AiEntryBase.Staff<V> staff, Op<B, V> o, int k, B bot, long tick) {
        steps++;
        Op<AiBot, Vec3> op = cast(o), c = copy(op);
        int points0 = AiEntryBase.slicePoints, at0 = op.arcAt[k];
        long since0 = op.arcSince[k];
        journal.clear();
        Vec3 r = (Vec3) AiEntryBase.sliceStep((AiEntryBase.Staff<Vec3>) new Rec((AiEntryBase.Staff<Vec3>) staff), op, k, (AiBot) bot, tick);
        int points = AiEntryBase.slicePoints - points0;
        if (at0 >= op.arcs.get(k).length) ends++;
        else if (op.arcAt[k] > at0 && op.arcSince[k] == Long.MIN_VALUE && since0 == Long.MIN_VALUE) failed++;
        else if (points > 0) reached++;
        else if (op.arcAt[k] > at0) dwelt++;
        else under++;
        AiSliceOld.slicePoints = 0;
        AiSliceOld.journal.clear();
        Vec3 old;
        try {
            old = AiSliceOld.sliceStep(c, k, (AiBot) bot, tick);
        } catch (RuntimeException e) {
            differs("the former sliceStep threw " + e);
            return (V) r;
        }
        String at = "sliceStep " + k + " at " + tick + ", ";
        if (!sameBits(old, r)) differs(at + "answer: " + r + ", the former code " + old);
        if (!AiSliceOld.journal.equals(journal)) differs(at + "doings: " + journal + ", the former code " + AiSliceOld.journal);
        sameArrays(at, op, c);
        same(at + "slicePoints", AiSliceOld.slicePoints, points);
        return (V) r;
    }

    boolean agrees() {
        return slices > 0 && differ == 0;
    }

    /** the parts the stands go through every run: a slicing found, a place reached, its dwell over, the end of the arc */
    boolean complete() {
        return found > 0 && reached > 0 && dwelt > 0 && ends > 0;
    }

    String info() {
        return slices + " slices (" + found + " found), " + steps + " steps (" + ends + " at the end, " + failed + " failed, " + reached + " reached, " + dwelt
                + " dwelt, " + under + " on the way), " + differ + " differ" + (differ > 0 ? "; first: " + first : "");
    }
}
