package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** The stands' pure answers, after the working call; no second budget charge. */
final class AiGrenadesAlike implements AiGrenadesBase.BurstObserver, AiGrenadesBase.DecisionObserver {
    private final Consumer<String> log;
    private int logged;
    private boolean recording;
    private @Nullable ServerLevel diagnosticLevel;
    private String diagnosticMob = "none", diagnosticGrenades = "[]";

    AiGrenadesAlike() { this(line -> acup.gunfeel.DebugLog.LOGGER.info(line)); }
    AiGrenadesAlike(Consumer<String> log) { this.log = log; }

    private void context(ServerLevel level, String mob, String grenades) {
        diagnosticLevel = level;
        diagnosticMob = mob;
        diagnosticGrenades = grenades;
    }

    private void context(acup.gunfeel.host.Body body, List<AiGrenadesBase.Live> live) {
        var m = mob(body);
        context((ServerLevel) m.level(), Integer.toString(m.getId()),
                live.stream().map(g -> Integer.toString(g.e.id())).toList().toString());
    }

    private void clearContext() {
        if (recording) return;
        diagnosticLevel = null;
        diagnosticMob = "none";
        diagnosticGrenades = "[]";
    }

    void beforeFlight(ServerLevel level, net.minecraft.world.entity.projectile.Projectile p) {
        context(level, "none", "[" + p.getId() + "]");
    }

    private void different(String input, Supplier<String> detail) {
        differ++;
        if (logged >= 50) return;
        logged++;
        String level = diagnosticLevel == null ? "none" : diagnosticLevel.dimension().toString();
        String tick = diagnosticLevel == null ? "none" : Long.toString(diagnosticLevel.getGameTime());
        log.accept(("[grenades alike] differ: " + input + " level=" + level + " tick=" + tick
                + " mob=" + diagnosticMob + " grenades=" + diagnosticGrenades + " " + detail.get())
                .replace("\r", "\\r").replace("\n", "\\n"));
    }

    static String value(@Nullable Object v) {
        if (v == null) return "null";
        if (v instanceof Double d) return Double.toHexString(d) + "/raw=" + Long.toHexString(Double.doubleToRawLongBits(d));
        if (v instanceof Float f) return value((double) f) + "/floatRaw=" + Integer.toHexString(Float.floatToRawIntBits(f));
        if (v instanceof Vec3 p) return "Vec3@" + System.identityHashCode(p) + "(" + value(p.x) + "," + value(p.y) + "," + value(p.z) + ")";
        if (v instanceof AiGrenades.Throw t) return "Throw(" + value(t.yaw()) + "," + value(t.pitch()) + "," + value(t.burst()) + "," + value(t.share()) + ")";
        if (v instanceof AiGrenadesOld.Throw t) return "Throw(" + value(t.yaw()) + "," + value(t.pitch()) + "," + value(t.burst()) + "," + value(t.share()) + ")";
        if (v instanceof AiGrenades.Danger d) return "Danger(" + value(d.burst()) + "," + value(d.clear()) + "," + d.own() + ")";
        if (v instanceof AiGrenadesOld.Danger d) return "Danger(" + value(d.burst()) + "," + value(d.clear()) + "," + d.own() + ")";
        if (v instanceof net.minecraft.world.entity.Entity e) return "Entity(id=" + e.getId() + ",token@" + System.identityHashCode(e) + ")";
        if (v instanceof AiGrenadesBase.Live g) return "Live(id=" + g.e.id() + ",burst=" + value(g.burstRef) + ",known=" + g.known + ")";
        if (v instanceof AiGrenadesOld.Live g) return "Live(id=" + g.e.getId() + ",burst=" + value(g.burst) + ",known=" + g.known + ")";
        if (v instanceof double[] a) {
            List<String> out = new ArrayList<>();
            for (double d : a) out.add(value(d));
            return out.toString();
        }
        if (v instanceof Object[] a) return value(java.util.Arrays.asList(a));
        if (v instanceof List<?> list) return list.stream().map(AiGrenadesAlike::value).toList().toString();
        return v.toString();
    }

    static String answers(@Nullable Object a, @Nullable Object b) {
        String out = "new=" + value(a) + " old=" + value(b) + " ==" + (a == b);
        if (a instanceof AiGrenades.Danger x && b instanceof AiGrenadesOld.Danger y) out += " burst==" + (x.burst() == y.burst());
        if (a instanceof AiGrenades.Throw x && b instanceof AiGrenadesOld.Throw y) out += " burst==" + (x.burst() == y.burst());
        if (a instanceof List<?> x && b instanceof List<?> y) {
            for (int i = 0; i < Math.min(x.size(), y.size()); i++) {
                Object p = x.get(i), q = y.get(i);
                if (p instanceof AiGrenadesBase.Live g && q instanceof AiGrenadesOld.Live h)
                    out += " [" + i + "].entity==" + (acup.gunfeel.EntityBody.entity(g.e) == h.e) + " burst==" + (g.burstRef == h.burst);
                else out += " [" + i + "]==" + (p == q);
            }
        }
        return out;
    }

    static String journals(List<String> a, List<String> b) {
        int i = 0;
        while (i < Math.min(a.size(), b.size()) && a.get(i).equals(b.get(i))) i++;
        return answers(a, b) + " first=" + i + " newLine=" + (i < a.size() ? a.get(i) : "<end>")
                + " oldLine=" + (i < b.size() ? b.get(i) : "<end>");
    }
    enum Input { BURST, AIR, PATH, PLAN, STICK, SHARE, SHIELD, BOX, SAFE, COVER }
    enum LiveInput { BOUNCY, MK4, UNIVERSAL, OTHER, S3, S7, S15, IMPACT, UNKNOWN, GLUE, EXPIRED, NO_CONFIG,
        BELOW, PERIOD4, PERIOD1, PREDICTED, PARTED, BURSTING, ANY, IDENTITY }
    enum Event { JOIN, DUP, REMOVE, EMPTY, FORGET, AT, BURST, PARTED, TRACED, PATH, KNOW, NOTE, CHOICE, OTHER, REFUGE }

    enum DecisionInput { DANGER, OWN_SIDE, IN_OTHERS, OTHERS, OTHERS_REACH, REFUGE, RINGS, OWN_NEAR, KNOWS }
    final long[] decisions = new long[DecisionInput.values().length];
    final long[] branches = new long[AiGrenadesBase.DecisionBranch.values().length];

    @Override public void hit(AiGrenadesBase.DecisionBranch branch) { branches[branch.ordinal()]++; }

    private void decisionCompared(DecisionInput input, boolean same, Supplier<String> detail) {
        decisions[input.ordinal()]++;
        if (!same) different("DecisionInput." + input, detail);
        clearContext();
    }

    boolean decisionComplete() {
        for (long n : decisions) if (n == 0) return false;
        for (long n : branches) if (n == 0) return false;
        return true;
    }

    private static Mob mob(acup.gunfeel.host.Body body) { return (Mob) acup.gunfeel.EntityBody.entity(body); }

    private static AiGrenadesOld.Live old(AiGrenadesBase.Live live) {
        AiGrenadesOld.Live old = new AiGrenadesOld.Live((net.minecraft.world.entity.projectile.Projectile) acup.gunfeel.EntityBody.entity(live.e));
        old.burst = (Vec3) live.burstRef;
        old.known.addAll(live.known);
        return old;
    }

    private static List<AiGrenadesOld.Live> old(List<AiGrenadesBase.Live> live) {
        List<AiGrenadesOld.Live> out = new ArrayList<>();
        for (AiGrenadesBase.Live g : live) out.add(old(g));
        return out;
    }

    @Override public void ownSide(acup.gunfeel.host.Body mob, AiGrenadesBase.Live live, boolean answer) {
        context(mob, List.of(live));
        boolean expected = AiGrenadesOld.ownSide(mob(mob), old(live));
        decisionCompared(DecisionInput.OWN_SIDE, answer == expected, () -> answers(answer, expected) + " " + value(live));
    }

    @Override public void knows(VoxelRay.Source src, acup.gunfeel.host.Body mob, AiGrenadesBase.Live live, boolean knew, boolean answer) {
        context(mob, List.of(live));
        AiGrenadesOld.Live copy = old(live);
        if (!knew) copy.known.remove(mob.id());
        var journal = AiGrenadesOld.journal;
        AiGrenadesOld.journal = null;
        try {
            boolean expected = AiGrenadesOld.knows(src, mob(mob), copy);
            decisionCompared(DecisionInput.KNOWS, answer == expected && copy.known.equals(live.known),
                    () -> answers(answer, expected) + " knew=" + knew + " field=Live.known " + answers(live.known, copy.known));
        }
        finally { AiGrenadesOld.journal = journal; }
    }

    @Override public void others(VoxelRay.Source src, acup.gunfeel.host.Body mob, Object burstRef,
            List<AiGrenadesBase.Live> source, List<AiGrenadesBase.Live> answer) {
        context(mob, source);
        var journal = AiGrenadesOld.journal;
        AiGrenadesOld.journal = null;
        try {
            List<AiGrenadesOld.Live> expected = AiGrenadesOld.others(old(source), src, mob(mob), (Vec3) burstRef);
            boolean same = answer.size() == expected.size();
            if (same) for (int i = 0; i < answer.size(); i++)
                same &= acup.gunfeel.EntityBody.entity(answer.get(i).e) == expected.get(i).e && answer.get(i).burstRef == expected.get(i).burst;
            decisionCompared(DecisionInput.OTHERS, same, () -> answers(answer, expected) + " excluded=" + value(burstRef));
        } finally { AiGrenadesOld.journal = journal; }
    }

    @Override public void inOthers(VoxelRay.Source src, acup.gunfeel.host.Body mob, List<AiGrenadesBase.Live> live,
            double x, double y, double z, boolean answer) {
        context(mob, live);
        boolean expected = AiGrenadesOld.inOthers(src, mob(mob), old(live), x, y, z);
        decisionCompared(DecisionInput.IN_OTHERS, answer == expected, () -> answers(answer, expected)
                + " at=" + value(new double[] {x, y, z}) + " live=" + value(live));
    }

    @Override public void rings(TacticalMapBase map, VoxelRay.Source src, acup.gunfeel.host.Body mob, Object burstRef,
            double clear, boolean own, it.unimi.dsi.fastutil.longs.LongSet tried, List<AiGrenadesBase.Live> live, long answer) {
        context(mob, live);
        long expected = AiGrenadesOld.rings(map, src, mob(mob), (Vec3) burstRef, clear, own, tried, old(live));
        decisionCompared(DecisionInput.RINGS, answer == expected, () -> answers(answer, expected) + " burst=" + value(burstRef)
                + " clear=" + value(clear) + " own=" + own + " tried=" + tried);
    }

    @Override public void ownNear(AiGrenadesBase.Staff staff, Object level, VoxelRay.Source src, acup.gunfeel.host.Body mob,
            double x, double y, double z, double down, boolean answer) {
        context((ServerLevel) level, Integer.toString(mob.id()), "[]");
        List<AiBot> bots = new ArrayList<>();
        for (AiBotBase bot : staff.bots(level)) bots.add((AiBot) bot);
        var entities = staff.entities(level);
        acup.gunfeel.host.Body[] buffer = new acup.gunfeel.host.Body[0];
        int n = entities.players(buffer);
        if (n < 0) { buffer = new acup.gunfeel.host.Body[-n]; n = entities.players(buffer); }
        List<net.minecraft.world.entity.player.Player> players = new ArrayList<>();
        for (int i = 0; i < n; i++) players.add((net.minecraft.world.entity.player.Player) acup.gunfeel.EntityBody.entity(buffer[i]));
        boolean expected = AiGrenadesOld.ownNear(src, mob(mob), new Vec3(x, y, z), down, bots, players);
        decisionCompared(DecisionInput.OWN_NEAR, answer == expected, () -> answers(answer, expected)
                + " at=" + value(new double[] {x, y, z}) + " down=" + value(down)
                + " bots=" + bots.stream().map(b -> b.mob.getId()).toList() + " players=" + players.stream().map(p -> p.getId()).toList());
    }

    void beforeDecision(ServerLevel level, @Nullable AiBot bot) {
        before(level);
        if (bot != null) diagnosticMob = Integer.toString(bot.mob.getId());
        AiGrenadesOld.dodgeOn = AiGrenades.dodgeOn;
        AiGrenadesOld.notes.clear();
        if (bot != null && bot.brain instanceof AiSoldier s) AiGrenadesOld.notes.put(s, s.throwNote);
    }

    AiGrenades.@Nullable Danger danger(ServerLevel level, AiBot bot, double within, AiGrenades.@Nullable Danger answer) {
        return danger(level, bot, within, answer, null);
    }

    AiGrenades.@Nullable Danger danger(ServerLevel level, AiBot bot, double within, AiGrenades.@Nullable Danger answer, VoxelRay.@Nullable Source src) {
        try {
            AiGrenadesOld.Danger old = AiGrenadesOld.dangerNow(level, bot, within, src);
            boolean same = answer == null || old == null ? answer == null && old == null
                    : answer.burst() == old.burst() && bits(answer.clear(), old.clear()) && answer.own() == old.own();
            if (bot.brain instanceof AiSoldier s) same &= s.throwNote.equals(AiGrenadesOld.notes.get(s));
            context(level, Integer.toString(bot.mob.getId()), grenadeIds(level));
            decisionCompared(DecisionInput.DANGER, same, () -> answers(answer, old)
                    + " within=" + value(within) + (bot.brain instanceof AiSoldier s
                    ? " field=throwNote " + answers(s.throwNote, AiGrenadesOld.notes.get(s)) : ""));
        } finally { finishedDecision(level); }
        return answer;
    }

    long refuge(ServerLevel level, Mob mob, Vec3 burst, double clear, boolean own, it.unimi.dsi.fastutil.longs.LongSet tried, long answer) {
        return refuge(level, mob, burst, clear, own, tried, answer, TacticalMap.of(level), AiBots.voxels(level));
    }

    long refuge(ServerLevel level, Mob mob, Vec3 burst, double clear, boolean own, it.unimi.dsi.fastutil.longs.LongSet tried, long answer,
            TacticalMapBase map, VoxelRay.Source src) {
        try {
            long expected = AiGrenadesOld.refugeNow(level, mob, burst, clear, own, tried, map, src);
            context(level, Integer.toString(mob.getId()), grenadeIds(level));
            decisionCompared(DecisionInput.REFUGE, answer == expected, () -> answers(answer, expected)
                    + " burst=" + value(burst) + " clear=" + value(clear) + " own=" + own + " tried=" + tried);
        }
        finally { finishedDecision(level); }
        return answer;
    }

    boolean othersReach(ServerLevel level, Mob mob, Vec3 burst, long cell, boolean answer) {
        try {
            boolean expected = AiGrenadesOld.othersReach(level, mob, burst, cell);
            context(level, Integer.toString(mob.getId()), grenadeIds(level));
            decisionCompared(DecisionInput.OTHERS_REACH, answer == expected, () -> answers(answer, expected)
                    + " burst=" + value(burst) + " cell=" + cell);
        }
        finally { finishedDecision(level); }
        return answer;
    }

    private void finishedDecision(ServerLevel level) {
        try { finished(level); }
        finally { AiGrenadesOld.notes.clear(); }
    }

    final long[] liveCovered = new long[LiveInput.values().length];
    final long[] events = new long[Event.values().length];
    private final List<String> actual = new ArrayList<>(), expected = new ArrayList<>();

    private void liveCompared(LiveInput input, boolean same, Supplier<String> detail) {
        liveCovered[input.ordinal()]++;
        if (!same) different("LiveInput." + input, detail);
    }

    boolean liveComplete() {
        for (long n : liveCovered) if (n == 0) return false;
        for (long n : events) if (n == 0) return false;
        return true;
    }

    void close() {
        AiGrenadesBase.journal = null;
        AiGrenadesOld.journal = null;
        AiGrenadesOld.LEVELS.clear();
        AiGrenadesOld.partings.clear();
        AiGrenadesOld.notes.clear();
        actual.clear();
        expected.clear();
        recording = false;
        diagnosticLevel = null;
        diagnosticMob = "none";
        diagnosticGrenades = "[]";
    }

    /** Two independent Live lists; entities and immutable vectors are inputs, never written by the replay. */
    private void snapshot(ServerLevel level) {
        List<AiGrenadesBase.Live> source = AiGrenadesBase.LEVELS.get(level);
        AiGrenadesOld.LEVELS.remove(level);
        if (source == null) return;
        List<AiGrenadesOld.Live> copy = new ArrayList<>();
        for (AiGrenadesBase.Live live : source) {
            AiGrenadesOld.Live old = new AiGrenadesOld.Live((net.minecraft.world.entity.projectile.Projectile) acup.gunfeel.EntityBody.entity(live.e));
            old.at = live.at;
            old.burst = (Vec3) live.burstRef;
            old.known.addAll(live.known);
            old.path = live.path == null ? null : copy(live.path);
            old.start = live.start;
            old.parted = live.parted;
            copy.add(old);
        }
        AiGrenadesOld.LEVELS.put(level, copy);
    }

    private static String grenadeIds(ServerLevel level) {
        java.util.Set<Integer> ids = new java.util.LinkedHashSet<>();
        var now = AiGrenadesBase.LEVELS.get(level);
        var old = AiGrenadesOld.LEVELS.get(level);
        if (now != null) for (var g : now) ids.add(g.e.id());
        if (old != null) for (var g : old) ids.add(g.e.getId());
        return ids.toString();
    }

    private static void field(List<String> out, String name, boolean same, @Nullable Object a, @Nullable Object b) {
        if (!same) out.add("field=" + name + " " + answers(a, b));
    }

    private String state(@Nullable List<AiGrenadesBase.Live> now, @Nullable List<AiGrenadesOld.Live> old) {
        List<String> out = new ArrayList<>();
        field(out, "Live.list", now == null || old == null ? now == null && old == null : now.size() == old.size(), now, old);
        if (now != null && old != null) for (int i = 0; i < Math.min(now.size(), old.size()); i++) {
            var a = now.get(i);
            var b = old.get(i);
            String at = "Live[" + i + ",id=" + a.e.id() + "/" + b.e.getId() + "].";
            field(out, at + "e", acup.gunfeel.EntityBody.entity(a.e) == b.e, acup.gunfeel.EntityBody.entity(a.e), b.e);
            field(out, at + "at", a.at == b.at, a.at, b.at);
            field(out, at + "burstRef", vector((Vec3) a.burstRef, b.burst), a.burstRef, b.burst);
            field(out, at + "known", a.known.equals(b.known), a.known, b.known);
            field(out, at + "start", java.util.Objects.equals(a.start, b.start), a.start, b.start);
            field(out, at + "parted", java.util.Objects.equals(a.parted, b.parted), a.parted, b.parted);
            field(out, at + "path", a.path == null || b.path == null ? a.path == null && b.path == null : path(a.path, b.path), a.path, b.path);
            boolean coherent = a.burst == null ? a.burstRef == null : a.burstRef != null && bits(a.burst.x(), ((Vec3) a.burstRef).x)
                    && bits(a.burst.y(), ((Vec3) a.burstRef).y) && bits(a.burst.z(), ((Vec3) a.burstRef).z);
            field(out, at + "burst/burstRef", coherent,
                    a.burst == null ? null : new double[] {a.burst.x(), a.burst.y(), a.burst.z()}, a.burstRef);
            if (a.burstRef != null && b.burst != null)
                field(out, at + "positionIdentity", (a.burstRef == b.e.position()) == (b.burst == b.e.position()),
                        value(a.burstRef) + " position==" + (a.burstRef == b.e.position()),
                        value(b.burst) + " position==" + (b.burst == b.e.position()));
            for (int j = 0; j < Math.min(now.size(), old.size()); j++)
                field(out, at + "alias[" + j + "]", (a.burstRef == now.get(j).burstRef) == (b.burst == old.get(j).burst),
                        value(a.burstRef) + "/" + value(now.get(j).burstRef) + " ==" + (a.burstRef == now.get(j).burstRef),
                        value(b.burst) + "/" + value(old.get(j).burst) + " ==" + (b.burst == old.get(j).burst));
        }
        field(out, "traced", AiGrenadesBase.traced == AiGrenadesOld.traced, AiGrenadesBase.traced, AiGrenadesOld.traced);
        var appended = actual.stream().filter(s -> s.startsWith("PARTED ")).map(s -> s.substring(7)).toList();
        field(out, "partings.size", appended.size() == AiGrenadesOld.partings.size(), appended, AiGrenadesOld.partings);
        return out.toString();
    }

    void before(ServerLevel level) {
        recording = true;
        context(level, "none", grenadeIds(level));
        snapshot(level);
        actual.clear();
        expected.clear();
        AiGrenadesBase.journal = actual::add;
        AiGrenadesOld.journal = expected::add;
        AiGrenadesOld.trace = AiGrenadesBase.trace;
        AiGrenadesOld.traced = AiGrenadesBase.traced;
        AiGrenadesOld.partings.clear();
    }

    private void finished(ServerLevel level) {
        try {
            String ids = grenadeIds(level);
            if (!ids.equals("[]")) diagnosticGrenades = ids;
            if (!actual.equals(expected)) different("journal", () -> journals(actual, expected));
            for (String event : actual) events[Event.valueOf(event.split(" ", 2)[0]).ordinal()]++;
            List<AiGrenadesBase.Live> now = AiGrenadesBase.LEVELS.get(level);
            List<AiGrenadesOld.Live> old = AiGrenadesOld.LEVELS.get(level);
            boolean same = now == null || old == null ? now == null && old == null : now.size() == old.size();
            if (same && now != null) for (int i = 0; i < now.size(); i++) {
                AiGrenadesBase.Live a = now.get(i);
                AiGrenadesOld.Live b = old.get(i);
                same &= acup.gunfeel.EntityBody.entity(a.e) == b.e && a.at == b.at && vector((Vec3) a.burstRef, b.burst)
                        && a.known.equals(b.known) && java.util.Objects.equals(a.start, b.start) && java.util.Objects.equals(a.parted, b.parted)
                        && (a.path == null || b.path == null ? a.path == null && b.path == null : path(a.path, b.path));
                same &= a.burst == null ? a.burstRef == null : a.burstRef != null && bits(a.burst.x(), ((Vec3) a.burstRef).x)
                        && bits(a.burst.y(), ((Vec3) a.burstRef).y) && bits(a.burst.z(), ((Vec3) a.burstRef).z);
                if (a.burstRef != null && b.burst != null)
                    same &= (a.burstRef == b.e.position()) == (b.burst == b.e.position());
                for (int j = 0; j < now.size(); j++)
                    same &= (a.burstRef == now.get(j).burstRef) == (b.burst == old.get(j).burst);
            }
            same &= AiGrenadesBase.traced == AiGrenadesOld.traced;
            List<String> appended = actual.stream().filter(s -> s.startsWith("PARTED ")).map(s -> s.substring(7)).toList();
            same &= appended.size() == AiGrenadesOld.partings.size();
            liveCompared(LiveInput.IDENTITY, same, () -> state(now, old));
        } finally {
            AiGrenadesOld.LEVELS.remove(level);
            AiGrenadesBase.journal = null;
            AiGrenadesOld.journal = null;
            AiGrenadesOld.partings.clear();
            actual.clear();
            expected.clear();
            recording = false;
            diagnosticLevel = null;
            diagnosticMob = "none";
            diagnosticGrenades = "[]";
        }
    }

    void joined(ServerLevel level, net.minecraft.world.entity.projectile.Projectile g) {
        diagnosticGrenades = "[" + g.getId() + "]";
        AiGrenadesOld.joined(level, g);
        finished(level);
    }

    void forgot(ServerLevel level) {
        AiGrenadesOld.forget(level);
        finished(level);
    }

    void ticked(ServerLevel level) {
        List<AiGrenadesOld.Live> before = AiGrenadesOld.LEVELS.get(level);
        if (before != null) for (AiGrenadesOld.Live g : before) {
            if (g.e.isRemoved()) continue;
            boolean mk4 = g.e instanceof com.hbm.entity.projectile.EntityBulletBaseMK4;
            if (g.at == Long.MIN_VALUE || level.getGameTime() - g.at >= (mk4 ? 1 : 4)) {
                liveCovered[(mk4 ? LiveInput.PERIOD1 : LiveInput.PERIOD4).ordinal()]++;
                flightInput(g.e);
            }
        }
        AiGrenadesOld.tick(level);
        finished(level);
    }

    private void flightInput(net.minecraft.world.entity.projectile.Projectile p) {
        LiveInput kind = p instanceof com.hbm.entity.grenade.EntityGrenadeBouncyGeneric ? LiveInput.BOUNCY
                : p instanceof com.hbm.entity.projectile.EntityBulletBaseMK4 ? LiveInput.MK4
                : p instanceof com.hbm.entity.grenade.EntityGrenadeUniversal ? LiveInput.UNIVERSAL : LiveInput.OTHER;
        liveCovered[kind.ordinal()]++;
        if (p.getY() < p.level().getMinY()) liveCovered[LiveInput.BELOW.ordinal()]++;
        if (p instanceof com.hbm.entity.grenade.EntityGrenadeBouncyGeneric b) {
            Vec3 answer = new Vec3(b.getX(), b.getY(), b.getZ()), old = b.position();
            liveCompared(LiveInput.BOUNCY, vector(answer, old), () -> answers(answer, old));
            if (b.getGrenade().getMaxTimer() - b.tickCount <= 0) liveCovered[LiveInput.EXPIRED.ordinal()]++;
        }
        if (p instanceof com.hbm.entity.projectile.EntityBulletBaseMK4 b) {
            if (b.config == null) liveCovered[LiveInput.NO_CONFIG.ordinal()]++;
            else if (b.config.expires > 0 && b.config.expires - b.tickCount <= 0) liveCovered[LiveInput.EXPIRED.ordinal()]++;
        }
        if (p instanceof com.hbm.entity.grenade.EntityGrenadeUniversal e) {
            liveCovered[switch (e.getFuze()) {
                case S3 -> LiveInput.S3.ordinal();
                case S7 -> LiveInput.S7.ordinal();
                case S15 -> LiveInput.S15.ordinal();
                case IMPACT -> LiveInput.IMPACT.ordinal();
                default -> LiveInput.UNKNOWN.ordinal();
            }]++;
            if (e.getExtra() == com.hbm.items.weapon.grenade.ItemGrenadeExtra.EnumGrenadeExtra.GLUE) liveCovered[LiveInput.GLUE.ordinal()]++;
            if (e.getFuze() != com.hbm.items.weapon.grenade.ItemGrenadeFuze.EnumGrenadeFuze.IMPACT && e.getTimer() >= 300)
                liveCovered[LiveInput.EXPIRED.ordinal()]++;
        }
    }

    void tossed(ServerLevel level, Mob mob, com.hbm.entity.grenade.EntityGrenadeUniversal g, AiGrenades.Throw t) {
        AiGrenadesOld.replayToss(level, mob, g, new AiGrenadesOld.Throw(t.yaw(), t.pitch(), t.burst(), t.share()));
        finished(level);
    }

    @Nullable Vec3 burstOf(ServerLevel level, net.minecraft.world.entity.projectile.Projectile p, @Nullable Vec3 answer) {
        beforeFlight(level, p);
        Vec3 old = AiGrenadesOld.burstOf(level, p);
        flightInput(p);
        liveCompared(LiveInput.IDENTITY, vector(answer, old) && (answer == p.position()) == (old == p.position()),
                () -> answers(answer, old) + " position=" + value(p.position())
                        + " newPosition==" + (answer == p.position()) + " oldPosition==" + (old == p.position()));
        clearContext();
        return answer;
    }

    @Nullable Vec3 predicted(ServerLevel level, net.minecraft.world.entity.Entity e, @Nullable Vec3 answer) {
        context(level, "none", "[" + e.getId() + "]");
        snapshot(level);
        try {
            Vec3 old = AiGrenadesOld.predicted(level, e);
            liveCompared(LiveInput.PREDICTED, answer == old, () -> answers(answer, old));
        }
        finally { AiGrenadesOld.LEVELS.remove(level); clearContext(); }
        return answer;
    }

    @Nullable String parted(ServerLevel level, net.minecraft.world.entity.Entity owner, @Nullable String answer) {
        context(level, Integer.toString(owner.getId()), grenadeIds(level));
        snapshot(level);
        try {
            String old = AiGrenadesOld.parted(level, owner);
            liveCompared(LiveInput.PARTED, java.util.Objects.equals(answer, old), () -> answers(answer, old));
        }
        finally { AiGrenadesOld.LEVELS.remove(level); clearContext(); }
        return answer;
    }

    Vec3 @Nullable [] bursting(ServerLevel level, net.minecraft.world.entity.Entity owner, Vec3 @Nullable [] answer) {
        context(level, Integer.toString(owner.getId()), grenadeIds(level));
        snapshot(level);
        try {
            Vec3[] old = AiGrenadesOld.bursting(level, owner);
            liveCompared(LiveInput.BURSTING, old == null || answer == null ? old == answer : old[0] == answer[0] && old[1] == answer[1],
                    () -> answers(answer == null ? null : java.util.Arrays.asList(answer), old == null ? null : java.util.Arrays.asList(old)));
        } finally { AiGrenadesOld.LEVELS.remove(level); clearContext(); }
        return answer;
    }

    boolean any(ServerLevel level, boolean answer) {
        context(level, "none", grenadeIds(level));
        snapshot(level);
        try {
            boolean old = AiGrenadesOld.any(level);
            liveCompared(LiveInput.ANY, answer == old, () -> answers(answer, old));
        }
        finally { AiGrenadesOld.LEVELS.remove(level); clearContext(); }
        return answer;
    }

    final long[] covered = new long[Input.values().length];
    long differ;

    private void compared(Input input, boolean same, Supplier<String> detail) {
        covered[input.ordinal()]++;
        if (!same) different("Input." + input, detail);
    }

    boolean complete() {
        for (long n : covered) if (n == 0) return false;
        return true;
    }

    boolean agrees() {
        if (differ != 0) return false;
        for (long n : covered) if (n > 0) return true;
        return false;
    }

    static boolean needsEveryInput(List<String> stages) {
        return stages.isEmpty();
    }

    static boolean bits(double a, double b) { return Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(b); }
    static boolean bits(float a, float b) { return Float.floatToRawIntBits(a) == Float.floatToRawIntBits(b); }

    static boolean vector(@Nullable Vec3 a, @Nullable Vec3 b) {
        return a == null || b == null ? a == b : bits(a.x, b.x) && bits(a.y, b.y) && bits(a.z, b.z);
    }

    private static boolean array(double[] a, double[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) if (!bits(a[i], b[i])) return false;
        return true;
    }

    static List<double[]> copy(List<double[]> path) {
        List<double[]> out = new ArrayList<>();
        for (double[] p : path) out.add(p.clone());
        return out;
    }

    private static boolean path(List<double[]> a, List<double[]> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!array(a.get(i), b.get(i))) return false;
        return true;
    }

    @Override public void burst(VoxelRay.Source src, double x, double y, double z, double vx, double vy, double vz,
            int ticks, int armed, double bounce, int minY, double gravity, double drag, @Nullable List<double[]> path,
            double @Nullable [] land, acup.gunfeel.@Nullable Vec3d answer, int input) {
        burst(src, x, y, z, vx, vy, vz, ticks, armed, bounce, minY, gravity, drag, path, land, null,
                answer == null ? null : new Vec3(answer.x(), answer.y(), answer.z()), input);
    }

    @Nullable Vec3 burst(VoxelRay.Source src, double x, double y, double z, double vx, double vy, double vz,
            int ticks, int armed, double bounce, int minY, double gravity, double drag, @Nullable List<double[]> path,
            double @Nullable [] land, @Nullable List<double[]> before, @Nullable Vec3 answer, int input) {
        double[] oldLand = land == null ? null : new double[land.length];
        Vec3 old = switch (input) {
            case 0 -> AiGrenadesOld.burst(src, x, y, z, vx, vy, vz, ticks, armed, bounce, minY);
            case 1 -> AiGrenadesOld.burst(src, x, y, z, vx, vy, vz, ticks, armed, bounce, minY, gravity, drag);
            default -> AiGrenadesOld.burst(src, x, y, z, vx, vy, vz, ticks, armed, bounce, minY, gravity, drag, before, oldLand);
        };
        compared(Input.values()[input], vector(answer, old) && (land == null || array(land, oldLand))
                && (path == null || path(path, before)), () -> answers(answer, old)
                + " land " + answers(land, oldLand) + " path " + answers(path, before)
                + " at/velocity=" + value(new double[] {x, y, z, vx, vy, vz}) + " ticks=" + ticks + " armed=" + armed
                + " bounce/gravity/drag=" + value(new double[] {bounce, gravity, drag}) + " minY=" + minY);
        return answer;
    }

    static boolean throwing(AiGrenades.@Nullable Throw a, AiGrenadesOld.@Nullable Throw b) {
        return a == null || b == null ? a == null && b == null
                : bits(a.yaw(), b.yaw()) && bits(a.pitch(), b.pitch()) && bits(a.share(), b.share()) && vector(a.burst(), b.burst());
    }

    AiGrenades.@Nullable Throw planNow(ServerLevel level, Mob mob, Vec3 at, boolean smoke, double down, double force,
            AiGrenades.@Nullable Throw answer) {
        context(level, Integer.toString(mob.getId()), grenadeIds(level));
        double far = Math.hypot(at.x - mob.getX(), at.z - mob.getZ());
        share(far, AiGrenadesBase.share(far));
        planned(answer, AiGrenadesOld.plan(level, mob, at, smoke, down, force));
        clearContext();
        return answer;
    }

    void planned(AiGrenades.@Nullable Throw answer, AiGrenadesOld.@Nullable Throw old) {
        compared(Input.PLAN, throwing(answer, old), () -> answers(answer, old));
    }

    /** Records the working predicate once; the former code replays those same answers. */
    static final class Trials implements Predicate<Vec3> {
        private final Predicate<Vec3> safe;
        final List<Vec3> points = new ArrayList<>();
        final List<Boolean> answers = new ArrayList<>();
        int read;
        boolean same = true;

        Trials(Predicate<Vec3> safe) { this.safe = safe; }

        @Override public boolean test(Vec3 p) {
            boolean answer = safe.test(p);
            points.add(p);
            answers.add(answer);
            return answer;
        }

        boolean replay(Vec3 p) {
            int i = read++;
            if (i >= points.size()) {
                same = false;
                return false;
            }
            same &= vector(p, points.get(i));
            return answers.get(i);
        }
    }

    AiGrenades.@Nullable Throw planStick(ServerLevel level, double x, double eye, double z, Vec3 at, Trials safe,
            AiGrenades.@Nullable Throw answer) {
        context(level, "none", grenadeIds(level));
        double far = Math.hypot(at.x - x, at.z - z);
        share(far, AiGrenadesBase.share(far));
        AiGrenadesOld.Throw old = AiGrenadesOld.planStick(level, x, eye, z, at, safe::replay);
        stuck(answer, old, safe);
        clearContext();
        return answer;
    }

    void stuck(AiGrenades.@Nullable Throw answer, AiGrenadesOld.@Nullable Throw old, Trials safe) {
        compared(Input.STICK, throwing(answer, old) && safe.same && safe.read == safe.points.size(),
                () -> answers(answer, old) + " trials.same=" + safe.same + " read=" + safe.read
                        + " points=" + value(safe.points) + " answers=" + safe.answers);
    }

    double share(double far, double answer) {
        double old = AiGrenadesOld.share(far);
        compared(Input.SHARE, bits(answer, old), () -> answers(answer, old) + " far=" + value(far));
        return answer;
    }

    boolean shielded(VoxelRay.Source src, double x, double y, double z, double height, double bx, double by, double bz, boolean lying, boolean answer,
            boolean explicit) {
        Vec3 burst = new Vec3(bx, by, bz);
        boolean old = explicit ? AiGrenadesOld.shielded(src, x, y, z, height, burst, lying)
                : AiGrenadesOld.shielded(src, x, y, z, height, burst);
        compared(explicit ? Input.BOX : Input.SHIELD, answer == old, () -> answers(answer, old)
                + " at/height=" + value(new double[] {x, y, z, height}) + " burst=" + value(burst) + " lying=" + lying);
        return answer;
    }

    boolean safe(VoxelRay.Source src, Vec3 burst, long cell, double clear, boolean own, boolean answer) {
        boolean old = AiGrenadesOld.safe(src, burst, cell, clear, own);
        compared(Input.SAFE, answer == old, () -> answers(answer, old) + " burst=" + value(burst)
                + " cell=" + cell + " clear=" + value(clear) + " own=" + own);
        return answer;
    }

    boolean cover(VoxelRay.Source src, Vec3 burst, double x, double y, double z, boolean own, boolean answer) {
        boolean old = AiGrenadesOld.cover(src, burst, x, y, z, own);
        compared(Input.COVER, answer == old, () -> answers(answer, old) + " burst=" + value(burst)
                + " at=" + value(new double[] {x, y, z}) + " own=" + own);
        return answer;
    }

    String info() {
        StringBuilder out = new StringBuilder();
        for (Input input : Input.values()) out.append(input.name().toLowerCase(java.util.Locale.ROOT)).append('=')
                .append(covered[input.ordinal()]).append(' ');
        for (LiveInput input : LiveInput.values()) out.append("live_").append(input.name().toLowerCase(java.util.Locale.ROOT)).append('=')
                .append(liveCovered[input.ordinal()]).append(' ');
        for (Event event : Event.values()) out.append(event.name()).append('=').append(events[event.ordinal()]).append(' ');
        for (DecisionInput input : DecisionInput.values()) out.append("decision_").append(input.name().toLowerCase(java.util.Locale.ROOT)).append('=')
                .append(decisions[input.ordinal()]).append(' ');
        for (AiGrenadesBase.DecisionBranch branch : AiGrenadesBase.DecisionBranch.values()) out.append("branch_").append(branch.name().toLowerCase(java.util.Locale.ROOT)).append('=')
                .append(branches[branch.ordinal()]).append(' ');
        return out.append("answers, ").append(differ).append(" differ").toString();
    }
}
