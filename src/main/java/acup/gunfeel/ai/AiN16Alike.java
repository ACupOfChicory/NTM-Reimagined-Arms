package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiCrossingBase.Task;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * N16's check, to go with its cleanup: core's step at a river (AiCrossingDrillBase.step) against the former code run
 * dry right after it (AiCrossOld2) on a copy of the level's crossings as they were before core's step. Core's moves and
 * fire (crossing, coverFire, the scout's) are held back till the former code has run, so both read the movers as they
 * were, then made in order. Compared: the answer; the moves and fire, and the watches left (core's: the bot in no watch
 * after); the staff's orders and smokes asked, in order, by bot and tick (the former code is given core's answers); the
 * crossings by key, each whole; who is in which; the fire kept; the counters' steps; dry and role after; a fault alike.
 */
final class AiN16Alike implements AiCrossingDrillBase.StepCheck {
    static @Nullable AiN16Alike on;

    long steps, differ;
    /** answers: none, a part done; crossings begun, orders asked, smokes asked, moves, fire */
    long none, done, begun, tasks, smokes, moves, fires, scouts;
    String first = "";

    private final List<String> journal = new ArrayList<>();
    private final List<Runnable> held = new ArrayList<>();
    private final List<AiCrossOld2.Asked> asked = new ArrayList<>();
    private long scoutTo;

    /** the staff it was given: the moves and fire journaled and held back, the orders and smokes kept with their answers */
    private final class Rec implements AiCrossingBase.Staff<AiBot> {
        final AiCrossingBase.Staff<AiBot> s;

        Rec(AiCrossingBase.Staff<AiBot> s) {
            this.s = s;
        }

        @Override public boolean on() { return s.on(); }
        @Override public CellSource map(Object level) { return s.map(level); }
        @Override public void reported(Object level, String team) { s.reported(level, team); }
        @Override public PathSearch.Result find(CellSource map, long start, long end, int nodes) { return s.find(map, start, end, nodes); }

        @Override
        public @Nullable Task task(AiBot b, long tick) {
            Task t = s.task(b, tick);
            asked.add(new AiCrossOld2.Asked("task " + b.mob.getId() + " " + tick, t));
            return t;
        }

        @Override
        public void scout(AiBot b, long to, long far, long tick) {
            scoutTo = to;
            journal.add(AiCrossOld2.move("moveFiring", b.mob.getId(), to, AiSoldier.WALK, AiCrossing.centre(far), tick, "along the bank, looking for a place to cross",
                    AiThoughts.Why.RECON));
            held.add(() -> s.scout(b, to, far, tick));
        }

        @Override
        public void crossing(AiBot b, long cell, boolean run, boolean look, double lookX, double lookY, double lookZ, long tick, String what) {
            journal.add(AiCrossOld2.move("crossing", b.mob.getId(), cell, run ? AiSoldier.RUN : AiSoldier.WALK, look ? new Vec3(lookX, lookY, lookZ) : null, tick, what, null));
            held.add(() -> s.crossing(b, cell, run, look, lookX, lookY, lookZ, tick, what));
        }

        @Override
        public void coverFire(AiBot b, double x, double y, double z, long tick, boolean lifted) {
            journal.add(AiCrossOld2.cover(b.mob.getId(), new Vec3(x, y, z), tick, lifted));
            held.add(() -> s.coverFire(b, x, y, z, tick, lifted));
        }

        @Override
        public boolean smokeOver(AiBot b, Object level, double x, double y, double z, long tick) {
            boolean r = s.smokeOver(b, level, x, y, z, tick);
            asked.add(new AiCrossOld2.Asked("smoke " + b.mob.getId() + " " + x + " " + y + " " + z + " " + tick, r));
            return r;
        }

        @Override public boolean liveFoe(Object level, AiBot b, int id) { return s.liveFoe(level, b, id); }
        @Override public long shotTick(AiBot b) { return s.shotTick(b); }
    }

    private void differs(String what) {
        if (differ++ == 0) first = what;
    }

    /** the crossings as the former code keeps them; each whole, its lists in order */
    private static AiCrossOld2.PerLevel copy(AiCrossingBase.@Nullable PerLevel l, Map<AiCrossingDrillBase.Op<?>, AiCrossOld2.Op> to) {
        AiCrossOld2.PerLevel c = new AiCrossOld2.PerLevel();
        if (l == null) return c;
        for (var e : l.ops.entrySet()) {
            AiCrossOld2.Op o = copy(e.getValue());
            to.put(e.getValue(), o);
            c.ops.put(e.getKey(), o);
        }
        for (var e : l.of.int2ObjectEntrySet()) {
            // one in a crossing let go and not in the list (none such: end takes both): its own copy, kept apart
            AiCrossOld2.Op o = to.computeIfAbsent(e.getValue(), AiN16Alike::copy);
            c.of.put(e.getIntKey(), o);
        }
        c.fired.putAll(l.fired);
        return c;
    }

    @SuppressWarnings("unchecked")
    private static AiCrossOld2.Op copy(AiCrossingDrillBase.Op<?> op) {
        AiCrossingDrillBase.Op<AiBot> p = (AiCrossingDrillBase.Op<AiBot>) op;
        AiCrossOld2.Op o = new AiCrossOld2.Op(p.team, p.task, p.near, p.far, p.ux, p.uz, p.made);
        o.members.addAll(p.members);
        o.cover.addAll(p.cover);
        o.security.addAll(p.security);
        o.main.addAll(p.main);
        o.going.putAll(p.going);
        o.over.addAll(p.over);
        o.stuck.addAll(p.stuck);
        o.onward.addAll(p.onward);
        o.fails.putAll(p.fails);
        o.holdOf.putAll(p.holdOf);
        o.backUntil.putAll(p.backUntil);
        o.bank.putAll(p.bank);
        o.phase = AiCrossOld2.Phase.valueOf(p.phase.name());
        o.made = p.made;
        o.phaseAt = p.phaseAt;
        o.last = p.last;
        o.smoked = p.smoked;
        o.holds = p.holds;
        o.sentMain = p.sentMain;
        o.securityTries = p.securityTries;
        return o;
    }

    private static String ids(java.util.Collection<AiBot> bots) {
        StringBuilder b = new StringBuilder("[");
        for (AiBot x : bots) b.append(b.length() > 1 ? " " : "").append(x.mob.getId());
        return b.append(']').toString();
    }

    /** a map keyed by the bot, by id (sorted, so two are compared as sets) */
    private static <V> String byId(Map<AiBot, V> m) {
        TreeMap<Integer, V> t = new TreeMap<>();
        for (var e : m.entrySet()) t.put(e.getKey().mob.getId(), e.getValue());
        return t.toString();
    }

    private static String sorted(java.util.Collection<AiBot> bots) {
        List<Integer> l = new ArrayList<>();
        for (AiBot b : bots) l.add(b.mob.getId());
        l.sort(null);
        return l.toString();
    }

    @SuppressWarnings("unchecked")
    private static String whole(AiCrossingDrillBase.Op<?> op) {
        AiCrossingDrillBase.Op<AiBot> p = (AiCrossingDrillBase.Op<AiBot>) op;
        return whole(p.team, p.task, p.near, p.far, p.ux, p.uz, p.members, p.cover, p.security, p.main, p.going, p.over, p.stuck, p.onward, p.fails, p.holdOf, p.backUntil,
                p.bank, p.phase.name(), p.made, p.phaseAt, p.last, p.smoked, p.holds, p.sentMain, p.securityTries);
    }

    private static String whole(AiCrossOld2.Op p) {
        return whole(p.team, p.task, p.near, p.far, p.ux, p.uz, p.members, p.cover, p.security, p.main, p.going, p.over, p.stuck, p.onward, p.fails, p.holdOf, p.backUntil,
                p.bank, p.phase.name(), p.made, p.phaseAt, p.last, p.smoked, p.holds, p.sentMain, p.securityTries);
    }

    private static String whole(String team, Task task, long near, long far, double ux, double uz, List<AiBot> members, List<AiBot> cover, List<AiBot> security, List<AiBot> main,
            Map<AiBot, Long> going, java.util.Set<AiBot> over, java.util.Set<AiBot> stuck, java.util.Set<AiBot> onward, Map<AiBot, Integer> fails, Map<AiBot, Long> holdOf,
            Map<AiBot, Long> backUntil, Map<AiBot, Long> bank, String phase, long made, long phaseAt, long last, boolean smoked, int holds, int sentMain, int securityTries) {
        return team + " " + task + " " + near + " " + far + " " + Double.doubleToRawLongBits(ux) + " " + Double.doubleToRawLongBits(uz) + " members " + ids(members) + " cover "
                + ids(cover) + " security " + ids(security) + " main " + ids(main) + " going " + byId(going) + " over " + sorted(over) + " stuck " + sorted(stuck) + " onward "
                + sorted(onward) + " fails " + byId(fails) + " holdOf " + byId(holdOf) + " backUntil " + byId(backUntil) + " bank " + byId(bank) + " " + phase + " made " + made
                + " phaseAt " + phaseAt + " last " + last + " smoked " + smoked + " holds " + holds + " sentMain " + sentMain + " tries " + securityTries;
    }

    private void same(String at, AiCrossingBase.@Nullable PerLevel l, AiCrossOld2.PerLevel o) {
        Map<String, String> a = new TreeMap<>(), b = new TreeMap<>();
        Map<Object, String> keyA = new IdentityHashMap<>(), keyB = new IdentityHashMap<>();
        if (l != null) for (var e : l.ops.entrySet()) {
            a.put(e.getKey(), whole(e.getValue()));
            keyA.put(e.getValue(), e.getKey());
        }
        for (var e : o.ops.entrySet()) {
            b.put(e.getKey(), whole(e.getValue()));
            keyB.put(e.getValue(), e.getKey());
        }
        if (!a.keySet().equals(b.keySet())) differs(at + "crossings " + a.keySet() + ", the former code " + b.keySet());
        else for (String k : a.keySet()) if (!a.get(k).equals(b.get(k))) differs(at + "crossing " + k + ": " + a.get(k) + "; the former code " + b.get(k));
        Map<Integer, String> ofA = new TreeMap<>(), ofB = new TreeMap<>();
        if (l != null) for (var e : l.of.int2ObjectEntrySet()) ofA.put(e.getIntKey(), keyA.getOrDefault(e.getValue(), "none: " + whole(e.getValue())));
        for (var e : o.of.int2ObjectEntrySet()) ofB.put(e.getIntKey(), keyB.getOrDefault(e.getValue(), "none: " + whole(e.getValue())));
        if (!ofA.equals(ofB)) differs(at + "who is in which: " + ofA + ", the former code " + ofB);
        Map<Integer, Long> fa = new TreeMap<>(), fb = new TreeMap<>();
        if (l != null) fa.putAll(l.fired);
        fb.putAll(o.fired);
        if (!fa.equals(fb)) differs(at + "fire: " + fa + ", the former code " + fb);
    }

    private static int[] counters() {
        return new int[] {AiCrossingDrillBase.begun, AiCrossingDrillBase.smoked, AiCrossingDrillBase.securitySent, AiCrossingDrillBase.pairsSent, AiCrossingDrillBase.lastSent,
                AiCrossingDrillBase.back, AiCrossingDrillBase.onward, AiCrossingDrillBase.over, AiCrossingDrillBase.notOver, AiCrossingDrillBase.joined, AiCrossingDrillBase.whyNot[0],
                AiCrossingDrillBase.whyNot[1], AiCrossingDrillBase.whyNot[2], AiCrossingDrillBase.whyNot[3], AiCrossingDrillBase.smokeWhy[0], AiCrossingDrillBase.smokeWhy[1],
                AiCrossingDrillBase.smokeWhy[2]};
    }

    private static int[] oldCounters() {
        return new int[] {AiCrossOld2.begun, AiCrossOld2.smoked, AiCrossOld2.securitySent, AiCrossOld2.pairsSent, AiCrossOld2.lastSent, AiCrossOld2.back, AiCrossOld2.onward,
                AiCrossOld2.over, AiCrossOld2.notOver, AiCrossOld2.joined, AiCrossOld2.whyNot[0], AiCrossOld2.whyNot[1], AiCrossOld2.whyNot[2], AiCrossOld2.whyNot[3],
                AiCrossOld2.smokeWhy[0], AiCrossOld2.smokeWhy[1], AiCrossOld2.smokeWhy[2]};
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends AiBotBase> boolean step(AiCrossingBase.Staff<B> staff, B bot, Object level, long tick) {
        steps++;
        AiBot b = (AiBot) bot;
        ServerLevel lv = (ServerLevel) level;
        AiCrossingBase.PerLevel l0 = AiCrossingBase.LEVELS.get(level);
        long swept0 = l0 == null ? 0 : l0.swept;
        Map<AiCrossingDrillBase.Op<?>, AiCrossOld2.Op> to = new IdentityHashMap<>();
        AiCrossOld2.PerLevel old = copy(l0, to);
        int[] c0 = counters();
        journal.clear();
        held.clear();
        asked.clear();
        scoutTo = AiCrossingBase.NONE;
        Rec rec = new Rec((AiCrossingBase.Staff<AiBot>) staff);
        boolean r;
        RuntimeException thrown = null;
        try {
            r = AiCrossingDrillBase.stepOf(rec, b, level, tick);
        } catch (RuntimeException e) {
            thrown = e;
            r = false;
        }
        int[] c1 = counters();
        if (r) done++;
        else none++;
        begun += c1[0] - c0[0];
        for (AiCrossOld2.Asked a : asked)
            if (a.what().startsWith("task")) tasks++;
            else smokes++;
        for (String j : journal)
            if (j.startsWith("crossing")) moves++;
            else if (j.startsWith("cover")) fires++;
            else scouts++;

        String at = "step at " + tick + " of " + b.mob.getId() + ", ";
        AiCrossOld2.l = old;
        AiCrossOld2.swept0 = swept0;
        AiCrossOld2.journal.clear();
        AiCrossOld2.asked = List.copyOf(asked);
        AiCrossOld2.askedAt = 0;
        AiCrossOld2.askDiffers = null;
        AiCrossOld2.watchTo = scoutTo;
        AiCrossOld2.watchAsked = 0;
        AiCrossOld2.counters0();
        try {
            RuntimeException oldThrown = null;
            boolean o = false;
            try {
                o = AiCrossOld2.step(AiCrossOld2.SOLDIER, b, lv, tick);
            } catch (RuntimeException e) {
                oldThrown = e;
            }
            if ((thrown == null) != (oldThrown == null) || thrown != null && !thrown.getClass().equals(oldThrown.getClass()))
                differs(at + "fault: core's " + thrown + ", the former code " + oldThrown);
            if (o != r) differs(at + "answer: " + r + ", the former code " + o);
            // the watches left: the former code's journal has them, core left them at once (the bot in no watch after)
            List<String> moved = new ArrayList<>();
            for (String j : AiCrossOld2.journal) {
                if (j.startsWith("leave ") || j.startsWith("unwatch ")) {
                    int id = Integer.parseInt(j.substring(j.indexOf(' ') + 1));
                    if (AiCrossingBase.per(level).watching.containsKey(id)) differs(at + "core's " + id + " still in a watch, the former code: " + j);
                } else moved.add(j);
            }
            if (!moved.equals(journal)) differs(at + "moves and fire: " + journal + ", the former code " + moved);
            if (AiCrossOld2.askDiffers != null) differs(at + "asked: " + AiCrossOld2.askDiffers);
            else if (AiCrossOld2.askedAt != asked.size()) differs(at + "asks: core's " + asked.size() + ", the former code " + AiCrossOld2.askedAt);
            if (scoutTo != AiCrossingBase.NONE && AiCrossOld2.watchAsked != 1) differs(at + "the watch: core moved the scout, the former code asked it " + AiCrossOld2.watchAsked + " times");
            int[] d = new int[c1.length];
            for (int i = 0; i < d.length; i++) d[i] = c1[i] - c0[i];
            if (!Arrays.equals(d, oldCounters())) differs(at + "counters: " + Arrays.toString(d) + ", the former code " + Arrays.toString(oldCounters()));
            AiCrossingBase.PerLevel l1 = AiCrossingBase.LEVELS.get(level);
            same(at, l1, old);
            for (boolean u : new boolean[] {false, true})
                if (AiCrossingDrillBase.dry(rec, level, b, u) != AiCrossOld2.dry(b, u)) differs(at + "dry(" + u + "): " + AiCrossingDrillBase.dry(rec, level, b, u) + ", the former code " + AiCrossOld2.dry(b, u));
            var role = AiCrossingDrillBase.role(level, b);
            var oldRole = AiCrossOld2.role(b);
            if (!String.valueOf(role).equals(String.valueOf(oldRole))) differs(at + "role: " + role + ", the former code " + oldRole);
        } finally {
            AiCrossOld2.l = new AiCrossOld2.PerLevel();
            AiCrossOld2.asked = List.of();
            // the moves and fire held back, made now in order
            for (Runnable h : held) h.run();
            held.clear();
        }
        if (thrown != null) throw thrown;
        return r;
    }

    boolean agrees() {
        return steps > 0 && differ == 0;
    }

    /** the parts the stands go through every run: a crossing begun, an order asked, a move, a scout's move */
    boolean complete() {
        return begun > 0 && tasks > 0 && moves > 0;
    }

    String info() {
        return steps + " calls (" + none + " none, " + done + " a part done), " + begun + " crossings begun, " + tasks + " orders asked, " + smokes + " smokes asked, " + moves + " moves, "
                + fires + " covering fire, " + scouts + " scouts' moves, " + differ + " differ" + (differ > 0 ? "; first: " + first : "");
    }
}
