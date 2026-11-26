package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiCrossingBase.Report;
import net.minecraft.server.level.ServerLevel;

/**
 * N15's check, to go with its cleanup: core's watch at a bank (AiCrossingBase.watch) against the former code run dry
 * right after it (AiCrossOld) on a copy of the level's watches as they were before core's call. Compared: the answer
 * (the scout's cell, and the far bank it looks at); the watches in order, each whole (banks, way, made, last, the foes
 * in their set's order, the members in order, the scouts, the spots, the report); who is in which watch; the dry ways
 * found; the counters' steps; the staff told of a report; the dry ways searched (the former code is given core's
 * answers, asked for the same cells: another ask is a differ, with the whole line); a fault alike.
 */
final class AiN15Alike implements AiCrossingBase.CrossCheck {
    static @Nullable AiN15Alike on;

    long steps, differ;
    /** answers: none, a scout's cell; watches begun, looks, places found; dry ways searched */
    long none, scouts, begun, looks, places, searched;
    String first = "";

    private final List<String> journal = new ArrayList<>();
    private final List<AiCrossOld.Found> finds = new ArrayList<>();

    /** the staff it was given: the staff told journaled, the dry ways searched kept */
    private final class Rec implements AiCrossingBase.Staff<AiBot> {
        final AiCrossingBase.Staff<AiBot> s;

        Rec(AiCrossingBase.Staff<AiBot> s) {
            this.s = s;
        }

        @Override public CellSource map(Object level) { return s.map(level); }
        @Override public boolean inCrossing(Object level, AiBot b) { return s.inCrossing(level, b); }

        @Override
        public void reported(Object level, String team) {
            journal.add("reported " + team);
            s.reported(level, team);
        }

        @Override
        public PathSearch.Result find(CellSource map, long start, long end, int nodes) {
            PathSearch.Result r = s.find(map, start, end, nodes);
            finds.add(new AiCrossOld.Found(start, end, nodes, r));
            return r;
        }

        @Override public void sweepOps(Object level, long tick) { s.sweepOps(level, tick); }
        @Override public void sweepFired(Object level, long tick) { s.sweepFired(level, tick); }
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    /** the watches as the former code keeps them, in order; who is in which */
    private static AiCrossOld.PerLevel copy(AiCrossingBase.@Nullable PerLevel l) {
        AiCrossOld.PerLevel c = new AiCrossOld.PerLevel();
        if (l == null) return c;
        Map<AiCrossingBase.Watch<?>, AiCrossOld.Watch> to = new HashMap<>();
        for (AiCrossingBase.Watch<?> w : l.watches) {
            @SuppressWarnings("unchecked")
            AiCrossingBase.Watch<AiBot> wb = (AiCrossingBase.Watch<AiBot>) w;
            AiCrossOld.Watch o = new AiCrossOld.Watch(w.team, w.id, w.near, w.far, w.ux, w.uz, w.made);
            // a new HashSet grown by the same adds in the original's order (foes only grow): the same table, the same order
            o.foes.addAll(w.foes);
            o.members.addAll(wb.members);
            for (var e : wb.scouts.entrySet()) o.scouts.put(e.getKey(), new ArrayList<>(e.getValue()));
            o.spots.addAll(w.spots);
            o.last = w.last;
            o.report = w.report;
            c.watches.add(o);
            to.put(w, o);
        }
        for (var e : l.watching.int2ObjectEntrySet()) {
            AiCrossOld.Watch o = to.get(e.getValue());
            // one in a watch let go and not in the list (none such: unwatch takes both): its own copy, kept apart
            if (o == null) o = new AiCrossOld.Watch(e.getValue().team, e.getValue().id, e.getValue().near, e.getValue().far, e.getValue().ux, e.getValue().uz, e.getValue().made);
            c.watching.put(e.getIntKey(), o);
        }
        c.dryWay.putAll(l.dryWay);
        return c;
    }

    private static boolean sameReport(@Nullable Report a, @Nullable Report b) {
        if (a == null || b == null) return a == b;
        return a.squadId() == b.squadId() && a.tick() == b.tick() && Double.doubleToRawLongBits(a.bankX()) == Double.doubleToRawLongBits(b.bankX())
                && Double.doubleToRawLongBits(a.bankZ()) == Double.doubleToRawLongBits(b.bankZ()) && Arrays.equals(a.foeIds(), b.foeIds()) && a.spots().equals(b.spots());
    }

    private static String of(@Nullable Report r) {
        return r == null ? "none" : "(" + r.squadId() + " at " + r.tick() + ", bank " + r.bankX() + " " + r.bankZ() + ", foes " + Arrays.toString(r.foeIds()) + ", " + r.spots() + ")";
    }

    private void same(String at, AiCrossingBase.@Nullable PerLevel l, AiCrossOld.PerLevel o) {
        List<AiCrossingBase.Watch<?>> ws = l == null ? List.of() : l.watches;
        if (ws.size() != o.watches.size()) {
            differs(at + "watches: " + ws.size() + ", the former code " + o.watches.size());
            return;
        }
        for (int i = 0; i < ws.size(); i++) {
            AiCrossingBase.Watch<?> w = ws.get(i);
            AiCrossOld.Watch f = o.watches.get(i);
            String in = at + "watch " + i + " (" + w.team + " " + w.id + "): ";
            if (!w.team.equals(f.team) || w.id != f.id || w.near != f.near || w.far != f.far || Double.doubleToRawLongBits(w.ux) != Double.doubleToRawLongBits(f.ux)
                    || Double.doubleToRawLongBits(w.uz) != Double.doubleToRawLongBits(f.uz))
                differs(in + "banks " + w.near + " " + w.far + " way " + w.ux + " " + w.uz + ", the former code " + f.team + " " + f.id + " " + f.near + " " + f.far + " " + f.ux + " " + f.uz);
            if (w.made != f.made || w.last != f.last) differs(in + "made/last " + w.made + "/" + w.last + ", the former code " + f.made + "/" + f.last);
            // the foes in their set's order: the report's foeIds are made in it
            if (!new ArrayList<>(w.foes).equals(new ArrayList<>(f.foes))) differs(in + "foes " + w.foes + ", the former code " + f.foes);
            if (!w.members.equals(f.members)) differs(in + "members " + w.members.size() + ", the former code " + f.members.size());
            if (!w.scouts.equals(f.scouts)) differs(in + "scouts " + w.scouts.values() + ", the former code " + f.scouts.values());
            if (!w.spots.equals(f.spots)) differs(in + "spots " + w.spots + ", the former code " + f.spots);
            if (!sameReport(w.report, f.report)) differs(in + "report " + of(w.report) + ", the former code " + of(f.report));
        }
        Map<Integer, Integer> a = new HashMap<>(), b = new HashMap<>();
        if (l != null) for (var e : l.watching.int2ObjectEntrySet()) a.put(e.getIntKey(), ws.indexOf(e.getValue()));
        for (var e : o.watching.int2ObjectEntrySet()) b.put(e.getIntKey(), o.watches.indexOf(e.getValue()));
        if (!a.equals(b)) differs(at + "who watches: " + a + ", the former code " + b);
        Map<String, Long> dry = l == null ? Map.of() : l.dryWay;
        if (!Objects.equals(new HashMap<>(dry), new HashMap<>(o.dryWay))) differs(at + "dry ways: " + dry + ", the former code " + o.dryWay);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends AiBotBase> long watch(AiCrossingBase.Staff<B> staff, B bot, Object level, long tick) {
        steps++;
        AiBot b = (AiBot) bot;
        ServerLevel lv = (ServerLevel) level;
        AiCrossOld.PerLevel old = copy(AiCrossingBase.LEVELS.get(level));
        int watches0 = AiCrossingBase.watches, scouted0 = AiCrossingBase.scouted, found0 = AiCrossingBase.found;
        journal.clear();
        finds.clear();
        Rec rec = new Rec((AiCrossingBase.Staff<AiBot>) staff);
        long r;
        RuntimeException thrown = null;
        try {
            r = AiCrossingBase.watchOf(rec, b, level, tick);
        } catch (RuntimeException e) {
            thrown = e;
            r = AiCrossingBase.NONE;
        }
        AiCrossingBase.Watch<AiBot> mine = r == AiCrossingBase.NONE ? null : AiCrossingBase.watching(level, b);
        long far = mine == null ? 0 : mine.far;
        int watches = AiCrossingBase.watches - watches0, scouted = AiCrossingBase.scouted - scouted0, found = AiCrossingBase.found - found0;
        if (r == AiCrossingBase.NONE) none++;
        else scouts++;
        begun += watches;
        looks += scouted;
        places += found;
        searched += finds.size();

        String at = "watch at " + tick + " of " + b.mob.getId() + ", ";
        AiCrossOld.l = old;
        AiCrossOld.staff = rec.s;
        AiCrossOld.lv = lv;
        AiCrossOld.journal.clear();
        AiCrossOld.finds = List.copyOf(finds);
        AiCrossOld.findAt = 0;
        AiCrossOld.findDiffers = null;
        AiCrossOld.watches = AiCrossOld.scouted = AiCrossOld.found = 0;
        AiCrossOld.movedTo = Long.MIN_VALUE;
        AiCrossOld.movedFar = 0;
        try {
            RuntimeException oldThrown = null;
            boolean moved = false;
            try {
                moved = AiCrossOld.watch(b, lv, tick);
            } catch (RuntimeException e) {
                oldThrown = e;
            }
            if ((thrown == null) != (oldThrown == null) || thrown != null && !thrown.getClass().equals(oldThrown.getClass()))
                differs(at + "fault: core's " + thrown + ", the former code " + oldThrown);
            long o = moved ? AiCrossOld.movedTo : AiCrossingBase.NONE;
            if (o != r || moved && AiCrossOld.movedFar != far)
                differs(at + "answer: " + r + " (far bank " + far + "), the former code " + o + " (far bank " + AiCrossOld.movedFar + ")");
            if (!AiCrossOld.journal.equals(journal)) differs(at + "staff told: " + journal + ", the former code " + AiCrossOld.journal);
            if (AiCrossOld.findDiffers != null) differs(at + "dry way searched: " + AiCrossOld.findDiffers);
            else if (AiCrossOld.findAt != finds.size()) differs(at + "dry ways searched: core's " + finds.size() + ", the former code " + AiCrossOld.findAt);
            if (AiCrossOld.watches != watches || AiCrossOld.scouted != scouted || AiCrossOld.found != found)
                differs(at + "counters: +" + watches + " +" + scouted + " +" + found + ", the former code +" + AiCrossOld.watches + " +" + AiCrossOld.scouted + " +" + AiCrossOld.found);
            same(at, AiCrossingBase.LEVELS.get(level), old);
        } finally {
            AiCrossOld.l = new AiCrossOld.PerLevel();
            AiCrossOld.staff = null;
            AiCrossOld.lv = null;
            AiCrossOld.finds = List.of();
        }
        if (thrown != null) throw thrown;
        return r;
    }

    boolean agrees() {
        return steps > 0 && differ == 0;
    }

    /** the parts the stands go through every run: a watch begun, a look across, a scout sent */
    boolean complete() {
        return begun > 0 && looks > 0 && scouts > 0;
    }

    String info() {
        return steps + " calls (" + none + " none, " + scouts + " a scout's cell), " + begun + " watches begun, " + looks + " looks, " + places + " places found, " + searched
                + " dry ways searched, " + differ + " differ" + (differ > 0 ? "; first: " + first : "");
    }
}
