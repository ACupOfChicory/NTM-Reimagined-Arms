package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ai.AiEntryBase.Op;
import acup.gunfeel.host.Body;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * N11's check, to go with its cleanup: core's thrower and safe (AiEntryBase) against the former code run dry right
 * after them (AiEntrySafeOld) on the entry as it was before core's: the answer, the entry's hurts, the spared read and
 * when, why by element and how many points the throw's plan asked about (the plan's own answer rests on them);
 * keeps, holds and going by their answers.
 */
final class AiN11Alike {
    static @Nullable AiN11Alike on;
    /** points a throw's plan asked safe about: core's (AiEntry's staff) and the former code's */
    static long newCalls, oldCalls;
    /** whether a throw might be worked out this tick before core's thrower (the former code takes this as mayPlan's answer) */
    private static boolean free;

    private final int[] whyStart = new int[5];
    long throwers, safes, trues, others, differ;
    String first = "";

    static boolean mayPlan() {
        boolean r = free;
        free = false;
        return r;
    }

    /** the former code's why from core's (the stands' before ran with core's alone) */
    void start() {
        System.arraycopy(AiEntryBase.why, 0, AiEntrySafeOld.WHY, 0, 5);
        System.arraycopy(AiEntryBase.why, 0, whyStart, 0, 5);
        Arrays.fill(AiEntrySafeOld.B, 0);
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    void same(String what, boolean old, boolean now) {
        others++;
        if (old != now) differs(what + ": " + old + " now " + now);
    }

    /** what of the entry its thrower and safe change: hurts, when the spared were read, the spared */
    private record Kept(double hurts, long sparedAt, List<Body> spared) {
        static Kept of(Op<AiBot, Vec3> op) {
            return new Kept(op.hurts, op.sparedAt, new ArrayList<>(op.spared));
        }

        void back(Op<AiBot, Vec3> op) {
            op.hurts = hurts;
            op.sparedAt = sparedAt;
            op.spared.clear();
            op.spared.addAll(spared);
        }

        boolean same(Kept o) {
            if (Double.doubleToRawLongBits(hurts) != Double.doubleToRawLongBits(o.hurts) || sparedAt != o.sparedAt || spared.size() != o.spared.size()) return false;
            for (int i = 0; i < spared.size(); i++) if (spared.get(i) != o.spared.get(i)) return false;
            return true;
        }

        @Override
        public String toString() {
            return Long.toHexString(Double.doubleToRawLongBits(hurts)) + " at " + sparedAt + " spared " + spared.size();
        }
    }

    private void compare(String what, Kept core, Kept old) {
        if (!core.same(old)) differs(what + " entry: " + old + " now " + core);
        if (!Arrays.equals(AiEntryBase.why, AiEntrySafeOld.WHY)) differs(what + " why: " + Arrays.toString(AiEntrySafeOld.WHY) + " now " + Arrays.toString(AiEntryBase.why));
    }

    @Nullable AiBot thrower(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        throwers++;
        Kept before = Kept.of(op);
        free = AiGrenadesBase.planFree(level, tick);
        newCalls = oldCalls = 0;
        AiBot now = AiEntryBase.thrower(AiEntry.STAFF, op, level, tick);
        Kept core = Kept.of(op);
        before.back(op);
        AiBot old = AiEntrySafeOld.thrower(op, level, tick);
        free = false;
        String what = "thrower " + op.lost + " at " + tick;
        if (old != now) differs(what + ": " + id(old) + " now " + id(now));
        if (oldCalls != newCalls) differs(what + " points asked: " + oldCalls + " now " + newCalls);
        compare(what, core, Kept.of(op));
        return now;
    }

    /** one point a throw's plan asks about (the thrower's own throw, AiEntry.frag) */
    boolean safe(Op<AiBot, Vec3> op, ServerLevel level, VoxelRay.Source src, Body thrower, Vec3 b) {
        safes++;
        Kept before = Kept.of(op);
        boolean now = AiEntryBase.safe(AiEntry.STAFF, op, level, src, thrower, b);
        if (now) trues++;
        Kept core = Kept.of(op);
        before.back(op);
        boolean old = AiEntrySafeOld.safe(op, level, src, (Mob) EntityBody.entity(thrower), b);
        String what = "safe " + op.lost + " " + b;
        if (old != now) differs(what + ": " + old + " now " + now);
        compare(what, core, Kept.of(op));
        return now;
    }

    private static String id(@Nullable AiBot b) {
        return b == null ? "none" : Integer.toString(b.mob.getId());
    }

    boolean agrees() {
        return differ == 0 && throwers + safes + others > 0;
    }

    /** every branch of the former code taken (why's five by its counts) */
    /**
     * every branch taken but those the stands do not reach every run, held by core's AiEntryThrowTest instead: no plan
     * (another planned this tick: one per level a tick), none of the entry fit to throw (some runs 5, some 0), why[1] (one of the entry seen at its place: the plan asks no
     * such point here), why[3] (a player of the side: the AI check has none), why[4] (one to be spared by a point
     * asked: some runs 16, some 0)
     */
    boolean complete() {
        for (int i = 0; i < AiEntrySafeOld.B.length; i++) if (i != 1 && i != 3 && AiEntrySafeOld.B[i] == 0) return false;
        for (int i = 0; i < 5; i++) if (i != 1 && i != 3 && i != 4 && AiEntrySafeOld.WHY[i] == whyStart[i]) return false;
        return true;
    }

    String info() {
        return throwers + " throwers, " + safes + " safe (" + trues + " true), " + others + " keeps/holds/going, " + differ + " differ" + (differ == 0 ? "" : " (first: " + first + ")")
                + ", branches " + Arrays.toString(AiEntrySafeOld.B) + ", why " + Arrays.toString(AiEntrySafeOld.WHY);
    }
}
