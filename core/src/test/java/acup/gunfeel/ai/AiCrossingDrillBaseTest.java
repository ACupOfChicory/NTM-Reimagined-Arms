package acup.gunfeel.ai;

import static acup.gunfeel.ai.AiCrossingBaseTest.at;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.ai.AiCrossingBase.Task;
import acup.gunfeel.ai.AiCrossingDrillBase.Op;
import acup.gunfeel.ai.AiCrossingDrillBase.Phase;
import acup.gunfeel.ai.AiEntryBaseTest.Grid;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.WorldView;

// An ordered crossing by the drill (AiCrossingDrillBase, N16), on the hand-made river of AiCrossingBaseTest (water at
// z 12..19, dry ground at y 0): a squad of six at the near bank (z 6.5), a machine gun (1) and a marksman (2) among
// them, ordered over at x 16.5. The parts, the gathering, the smoke, the security over first, the pairs, the last;
// back when shot at swimming, over, let be; the crossing ended; one come in late; dry and the role.
class AiCrossingDrillBaseTest {
    private static final Object LEVEL = new Object();
    /** the order: from x 16.5 z 9.5 over to z 24.5, swimming */
    private static final Task ORDER = new Task(16.5, 9.5, CrossingKind.SWIM, 16.5, 24.5);
    private static final String KEY = "red:17:10";

    private final Grid grid = AiCrossingBaseTest.river(false);
    private long time = 1000;
    private final List<String> log = new ArrayList<>();
    /** the order by side; none for these bots (the order taken back from them) */
    private final Map<String, Task> orders = new HashMap<>();
    private final Set<Integer> noOrder = new HashSet<>();
    /** smokeOver: who throws (the rest cannot) */
    private final Set<Integer> throwers = new HashSet<>();
    private final Set<Integer> liveFoes = new HashSet<>();
    private final Map<Integer, Long> shot = new HashMap<>();
    private boolean on = true;

    private final AiCrossingBase.Staff<Bot> staff = new AiCrossingBase.Staff<>() {
        @Override public boolean on() { return on; }

        @Override
        public CellSource map(Object level) {
            assertSame(LEVEL, level);
            return grid;
        }

        @Override public void reported(Object level, String team) { log.add("reported " + team); }

        @Override
        public PathSearch.Result find(CellSource map, long start, long end, int nodes) {
            return PathSearch.find(map, start, end, 1.5, nodes, PathSearch.Cost.NONE, true);
        }

        @Override
        public @Nullable Task task(Bot b, long tick) {
            log.add("task " + b.body.id() + " " + tick);
            return noOrder.contains(b.body.id()) ? null : orders.get(b.team);
        }

        @Override public void scout(Bot b, long to, long far, long tick) { log.add("scout " + b.body.id()); }

        @Override
        public void crossing(Bot b, long cell, boolean run, boolean look, double lookX, double lookY, double lookZ, long tick, String what) {
            log.add("crossing " + b.body.id() + " " + PosLong.shortString(cell) + (run ? " run" : " walk") + (look ? " look " + lookX + " " + lookY + " " + lookZ : "") + ": " + what);
        }

        @Override
        public void coverFire(Bot b, double x, double y, double z, long tick, boolean lifted) {
            log.add("cover " + b.body.id() + " " + x + " " + y + " " + z + (lifted ? " lifted" : ""));
        }

        @Override
        public boolean smokeOver(Bot b, Object level, double x, double y, double z, long tick) {
            log.add("smoke " + b.body.id() + " " + x + " " + y + " " + z);
            return throwers.contains(b.body.id());
        }

        @Override
        public boolean liveFoe(Object level, Bot b, int id) {
            log.add("foe " + b.body.id() + " " + id);
            return liveFoes.contains(id);
        }

        @Override public long shotTick(Bot b) { return shot.getOrDefault(b.body.id(), Long.MIN_VALUE); }
    };

    private final WorldView world = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> {
        if (m.getName().equals("gameTime")) return time;
        throw new AssertionError("not asked: " + m.getName());
    });

    private final AiSquadsBase.Staff<Bot> squads = new AiSquadsBase.Staff<>() {
        @Override public AiSquadsBase.Squad<Bot> squad() { return new AiSquadsBase.Squad<>(); }
        @Override public void supply(List<Bot> bots, long now) { }
        @Override public boolean leashed(Bot bot, int target, long tick) { return false; }
        @Override public boolean presses(Bot bot, long tick) { return false; }
    };

    private final AiBotsBase.PerLevelBase<Bot> registry = new AiBotsBase.PerLevelBase<>();
    private final Map<Integer, Bot> bodies = new HashMap<>();

    final class Bot extends AiBotBase {
        double x, y, z;
        String team = "red";
        AiRole as = AiRole.RIFLE;
        boolean alive = true, inWater, eyeInWater;
        @Nullable Bot hurtBy;
        final AiCrossingBaseTest.Walk mover;
        final AiProneBase prone;

        Bot(int id, double x, double z) {
            super(body(id), SensesTest.P);
            this.x = x;
            this.z = z;
            bodies.put(id, this);
            mover = new AiCrossingBaseTest.Walk(body);
            prone = new AiProneBase(body, () -> true) {
            };
            registry.bots.put(id, this);
            AiBotsBase.LEVELS.put(LEVEL, registry);
        }

        @Override public AiRole role() { return as; }
        @Override public boolean soldier() { return true; }
        @Override public boolean onTheMove() { return false; }
        @Override public boolean inCover() { return false; }
        @Override public boolean searching() { return false; }
        @Override public boolean fightsFallen(int target) { return false; }
        @Override public boolean fallingBack() { return false; }
        @Override public boolean marksman() { return as == AiRole.MARKSMAN; }
        @Override public boolean perched() { return false; }
        @Override public boolean atPerch() { return false; }
        @Override public boolean grenadier() { return false; }
        @Override public @Nullable Object serverLevel() { return LEVEL; }
        @Override public WorldView world() { return world; }
        @Override public AiMoverBase mover() { return mover; }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiProneBase prone() { return prone; }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }

        /** in the water over its head (swims) */
        void swim(boolean s) {
            inWater = eyeInWater = s;
        }

        /** hit just now by one, or no more (null) */
        void hit(@Nullable Bot by) {
            hurtBy = by;
        }
    }

    private Body body(int id) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            Bot b = bodies.get(id);
            return switch (m.getName()) {
                case "id" -> id;
                case "x" -> b.x;
                case "y" -> b.y;
                case "z" -> b.z;
                case "team" -> b.team;
                case "alive" -> b.alive;
                case "removed" -> false;
                case "stance" -> Stance.STAND;
                case "inWater" -> b.inWater;
                case "eyeInWater" -> b.eyeInWater;
                case "lastHurtBy" -> b.hurtBy == null ? null : b.hurtBy.body;
                case "age", "lastHurtTime" -> 0;
                case "hashCode" -> id;
                case "equals" -> p == a[0];
                case "toString" -> "body " + id;
                default -> throw new AssertionError("the body not asked: " + m.getName());
            };
        });
    }

    private List<Bot> six;

    /** six of the red at the near bank, z 6.5, x 10.5 to 20.5: 1 a machine gun, 2 a marksman, the rest riflemen */
    @BeforeEach
    void squad() {
        six = new ArrayList<>();
        for (int i = 0; i < 6; i++) six.add(new Bot(i + 1, 10.5 + 2 * i, 6.5));
        six.get(0).as = AiRole.BASE;
        six.get(1).as = AiRole.MARKSMAN;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        assertEquals(6, AiSquadsBase.squadOf(six.get(0)).bots.size());
        orders.put("red", ORDER);
    }

    @AfterEach
    void forget() {
        AiCrossingBase.forget(LEVEL);
        AiSquadsBase.forgetLevel(LEVEL);
        AiBotsBase.LEVELS.remove(LEVEL);
        AiCrossingDrillBase.check = null;
    }

    /** all six riflemen, 5 and 6 a block further on (no ties): nearest the place 4, 3, 5, 2, 6, 1 */
    private void riflemen() {
        for (Bot b : six) b.as = AiRole.RIFLE;
        bot(5).x = 19.5;
        bot(6).x = 21.5;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        assertEquals(6, AiSquadsBase.squadOf(bot(1)).bots.size());
    }

    /** bot 4's step every STALE / 2 ticks from one tick to another (none came by STALE: the crossing let go) */
    private void steps(long from, long to) {
        for (long k = from; k < to; k += AiCrossingDrillBase.STALE / 2) step(bot(4), k);
        step(bot(4), to);
    }

    /** a foe across the river, far off (its fire from across) */
    private Bot across() {
        Bot f = new Bot(40, 16.5, 30.5);
        f.team = "blue";
        return f;
    }

    private Bot bot(int id) {
        return bodies.get(id);
    }

    private boolean step(Bot b, long t) {
        return AiCrossingDrillBase.step(staff, b, LEVEL, t);
    }

    private AiCrossingBase.PerLevel level() {
        return AiCrossingBase.per(LEVEL);
    }

    @SuppressWarnings("unchecked")
    private @Nullable Op<Bot> op() {
        return (Op<Bot>) level().ops.get(KEY);
    }

    private static List<Integer> ids(java.util.Collection<Bot> bots) {
        List<Integer> l = new ArrayList<>();
        for (Bot b : bots) l.add(b.body.id());
        return l;
    }

    /** the tick on or after `from` at which bot 1 looks for its order */
    private long lookTick(Bot b, long from) {
        long t = from;
        while ((t + b.body.id()) % AiCrossingDrillBase.LOOK != 0) t++;
        return t;
    }

    /** the crossing begun by bot 4 on its look tick; that tick */
    private long begin() {
        long t = lookTick(bot(4), time);
        assertTrue(step(bot(4), t));
        assertNotNull(op());
        return t;
    }

    /** all at their places at the near bank */
    private void allThere(Op<Bot> op) {
        for (Bot b : six) {
            b.mover.goal = op.bank.get(b);
            b.mover.arrived = true;
        }
    }

    /** on at its place over the river: there, out of the water */
    private void arrive(Op<Bot> op, Bot b) {
        long to = op.going.get(b);
        b.x = PosLong.blockX(to) + 0.5;
        b.z = PosLong.blockZ(to) + 0.5;
        b.swim(false);
        b.mover.goal = to;
        b.mover.arrived = true;
        b.mover.failed = false;
    }

    // ------------------------------------------------------------------ the order, the parts

    @Test
    void theCrossingIsMadeOnItsLookTickWithItsParts() {
        long t = lookTick(bot(4), time);
        int begun = AiCrossingDrillBase.begun;
        // off its look tick: none (and no watch: no foe)
        assertFalse(step(bot(4), t + 1));
        assertNull(op());
        assertTrue(step(bot(4), t));
        Op<Bot> op = op();
        assertNotNull(op);
        assertEquals(begun + 1, AiCrossingDrillBase.begun);
        assertEquals(at(16, 0, 11), op.near, "the water's edge on the line over");
        assertEquals(at(16, 0, 24), op.far);
        assertEquals(0, op.ux);
        assertEquals(1, op.uz);
        // its members in its squad's order (grown nearest-first: 2, 1, then on)
        assertEquals(ids(AiSquadsBase.squadOf(bot(4)).bots), ids(op.members));
        assertEquals(List.of(2, 1, 3, 4, 5, 6), ids(op.members));
        // nearest the place first: 4, 3 and 5, 2 and 6, 1; the machine gun and the marksman cover, and the farthest
        // rifleman (6, of four left); the base of fire last of them; the nearest two the far side's security
        assertEquals(List.of(2, 6, 1), ids(op.cover));
        assertEquals(List.of(4, 3), ids(op.security));
        assertEquals(List.of(5), ids(op.main));
        assertEquals(Phase.GATHER, op.phase);
        for (Bot b : six) assertSame(op, level().of.get(b.body.id()));
        // the places at the near bank: side by side in the members' order (1.5 apart from x 20.25 down), the cover 5 back
        assertEquals(at(20, 0, 6), op.bank.get(bot(2)));
        assertEquals(at(18, 0, 6), op.bank.get(bot(1)));
        assertEquals(at(17, 0, 10), op.bank.get(bot(3)));
        assertEquals(at(15, 0, 10), op.bank.get(bot(4)));
        assertEquals(at(14, 0, 10), op.bank.get(bot(5)));
        assertEquals(at(12, 0, 6), op.bank.get(bot(6)));
        // its first part: to its place, looking across
        assertEquals("crossing 4 15, 0, 10 run look 16.5 1.1 24.5: at the near bank, waits its turn to cross", log.get(log.size() - 1));
        log.clear();
        assertTrue(step(bot(2), t));
        assertEquals(List.of("crossing 2 20, 0, 6 run look 16.5 1.1 24.5: to the near bank, the near side's security"), log);
        assertEquals(AiCrossingDrillBase.Role.NEAR, AiCrossingDrillBase.role(LEVEL, bot(2)));
        assertEquals(AiCrossingDrillBase.Role.FAR, AiCrossingDrillBase.role(LEVEL, bot(3)));
        assertEquals(AiCrossingDrillBase.Role.MAIN, AiCrossingDrillBase.role(LEVEL, bot(5)));
    }

    @Test
    void noCrossingWithoutAnOrderASquadOrAWayOrFromTheWater() {
        long t = lookTick(bot(4), time);
        noOrder.add(4);
        assertFalse(step(bot(4), t));
        noOrder.clear();
        bot(4).swim(true);
        assertFalse(step(bot(4), t));
        bot(4).swim(false);
        // past the place already: the order done for it
        bot(4).z = 11.6;
        assertFalse(step(bot(4), t));
        bot(4).z = 6.5;
        orders.put("red", new Task(16.5, 9.5, CrossingKind.SWIM, 16.6, 9.9));
        assertFalse(step(bot(4), t), "no way over: under a block");
        assertNull(op());
        orders.put("red", ORDER);
        // a squad of two: too few
        forget();
        registry.bots.clear();
        bodies.clear();
        Bot a = new Bot(1, 14.5, 6.5), b = new Bot(2, 16.5, 6.5);
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        assertEquals(2, AiSquadsBase.squadOf(a).bots.size());
        assertFalse(step(a, lookTick(a, time)));
        assertTrue(level().ops.isEmpty());
        assertNotNull(b);
    }

    @Test
    void theDeadThoseInAnotherCrossingPastOrSwimmingAreNoneOfIt() {
        bot(6).alive = false;
        bot(5).z = 12.0;
        bot(3).swim(true);
        Op<Bot> other = new Op<>("red", ORDER, at(1, 0, 1), at(1, 0, 9), 0, 1, time);
        level().of.put(2, other);
        begin();
        assertEquals(List.of(1, 4), ids(op().members).stream().sorted().toList());
        assertFalse(op().bank.containsKey(bot(6)), "no place for the dead");
        assertSame(other, level().of.get(2));
    }

    @Test
    void onlyANearOneJoinsAndTheSmokeAndSecurityByWatched() {
        long t = begin();
        Op<Bot> op = op();
        // one of a squad made since, at the near bank within JOIN: with the main body
        Bot late = new Bot(7, 16.5, 5.5);
        int joined = AiCrossingDrillBase.joined;
        assertTrue(step(late, t + 1));
        assertEquals(joined + 1, AiCrossingDrillBase.joined);
        assertEquals(List.of(5, 7), ids(op.main));
        assertSame(op, level().of.get(7));
        // its bank place by the count of the members (7: i 7, lat (1 - 2.5) * 1.5)
        assertEquals(at(18, 0, 10), op.bank.get(late));
        // one too far: not
        Bot far = new Bot(8, 16.5, 11.5 - AiCrossingDrillBase.JOIN - 1);
        assertFalse(step(far, t + 1));
        assertNull(level().of.get(8));
        // over already before its security goes: not yet
        Bot over = new Bot(9, 16.5, 24.5);
        assertFalse(step(over, t + 1));
        assertNull(level().of.get(9));
    }

    // ------------------------------------------------------------------ the phases

    @Test
    void allAtTheBankUnwatchedSendTheSecurityFirstTheWatcherFurtherOn() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        int sent = AiCrossingDrillBase.securitySent;
        log.clear();
        assertTrue(step(bot(4), t + 1));
        assertEquals(Phase.SECURITY, op.phase);
        assertEquals(t + 1, op.phaseAt);
        assertEquals(sent + 1, AiCrossingDrillBase.securitySent);
        // the first of the security watches WATCH_PAST on; the second holds the rally point's first place
        assertEquals(at(16, 0, 30), op.going.get(bot(4)));
        assertEquals(at(21, 0, 24), op.going.get(bot(3)));
        assertEquals(1, op.holds);
        // the order asked of each not over, in their order, then its move over
        assertEquals(List.of("task 2 " + (t + 1), "task 1 " + (t + 1), "task 3 " + (t + 1), "task 4 " + (t + 1), "task 5 " + (t + 1), "task 6 " + (t + 1),
                "crossing 4 16, 0, 30 run: over the river first, the far side's security"), log);
        // the advance once a tick
        log.clear();
        assertTrue(step(bot(3), t + 1));
        assertEquals(List.of("crossing 3 21, 0, 24 run: over the river first, the far side's security"), log);
        // one over the river now joins it: to a place at the far bank
        Bot over = new Bot(9, 16.5, 24.5);
        assertTrue(step(over, t + 2));
        // the next place at the rally point (k 1: lat -1.5 across, x 18)
        assertEquals(at(18, 0, 24), op.going.get(over));
        assertEquals(2, op.holds);
        // the cover covers, at the foe in sight; else where it was last seen
        TargetMemory.Contact c = new TargetMemory.Contact(20);
        c.state = TargetMemory.State.LOST;
        c.lostX = 30.5;
        c.lostY = 2;
        c.lostZ = 40.5;
        bot(2).memory.contacts().add(c);
        // off its place at the bank: past the gathering it covers from where it is
        bot(2).mover.arrived = false;
        log.clear();
        assertTrue(step(bot(2), t + 2));
        assertEquals(List.of("cover 2 30.5 3.1 40.5"), log);
        // none known: it does nothing of the drill
        bot(1).memory.contacts().clear();
        assertFalse(step(bot(1), t + 2));
    }

    @Test
    void theCoverLiftsItsFireOffOneOfItsOwnOverTheRiver() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        step(bot(4), t + 1);
        TargetMemory.Contact c = new TargetMemory.Contact(20);
        c.state = TargetMemory.State.VISIBLE;
        c.x = 20.5;
        c.y = 0;
        c.z = 28.5;
        bot(2).memory.contacts().add(c);
        bot(3).x = 20.5;
        bot(3).z = 28.5 - AiCrossingDrillBase.LIFT + 0.5;
        log.clear();
        assertTrue(step(bot(2), t + 1));
        assertEquals(List.of("cover 2 20.5 1.1 28.5 lifted"), log);
        // in the water: not lifted
        bot(3).swim(true);
        log.clear();
        step(bot(2), t + 1);
        assertEquals(List.of("cover 2 20.5 1.1 28.5"), log);
        // out of LIFT: not lifted
        bot(3).swim(false);
        bot(3).z = 28.5 - AiCrossingDrillBase.LIFT;
        log.clear();
        step(bot(2), t + 1);
        assertEquals(List.of("cover 2 20.5 1.1 28.5"), log);
        // dead within LIFT: not lifted
        bot(3).z = 28.5 - AiCrossingDrillBase.LIFT + 0.5;
        bot(3).alive = false;
        log.clear();
        step(bot(2), t + 1);
        assertEquals(List.of("cover 2 20.5 1.1 28.5"), log);
        // one of its own within LIFT on the near side (4 at the bank, 7 off): not lifted
        bot(3).alive = true;
        bot(3).z = 40.5;
        c.x = 16.5;
        c.z = 13.5;
        log.clear();
        step(bot(2), t + 1);
        assertEquals(List.of("cover 2 16.5 1.1 13.5"), log);
    }

    @Test
    void underFireTheCrossingGoesUnderSmokeThrownByTheFirstThatCan() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        level().fired.put(6, t + 1 - AiCrossingDrillBase.FIRED);
        throwers.add(5);
        int why = AiCrossingDrillBase.smokeWhy[0], smoked = AiCrossingDrillBase.smoked;
        step(bot(4), t + 1);
        assertEquals(Phase.SMOKE, op.phase);
        assertEquals(why + 1, AiCrossingDrillBase.smokeWhy[0]);
        log.clear();
        step(bot(4), t + 2);
        // the security first, then the main body, then the cover; at the far bank's rally point less HOLD_DEEP - SMOKE_PAST
        assertEquals(List.of("smoke 4 16.5 0.0 23.5", "smoke 3 16.5 0.0 23.5", "smoke 5 16.5 0.0 23.5"), log.subList(6, 9));
        assertEquals(3, log.stream().filter(x -> x.startsWith("smoke")).count(), "none asked after the one that threw");
        assertTrue(op.smoked);
        assertEquals(smoked + 1, AiCrossingDrillBase.smoked);
        assertEquals(t + 2, op.phaseAt);
        // it settles SMOKE_SETTLE, then the security goes
        step(bot(4), t + 1 + AiCrossingDrillBase.SMOKE_SETTLE);
        assertEquals(Phase.SMOKE, op.phase);
        step(bot(4), t + 2 + AiCrossingDrillBase.SMOKE_SETTLE);
        assertEquals(Phase.SECURITY, op.phase);
        assertNotNull(op.going.get(bot(4)));
    }

    @Test
    void noSmokeThrownItGoesAfterSmokeTry() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        // fire FIRED + 1 ago: not watched by it; its own shot FIRED ago: heard
        level().fired.put(6, t + 1 - AiCrossingDrillBase.FIRED - 1);
        shot.put(3, t + 1 - AiCrossingDrillBase.FIRED);
        int why = AiCrossingDrillBase.smokeWhy[1];
        step(bot(4), t + 1);
        assertEquals(Phase.SMOKE, op.phase);
        assertEquals(why + 1, AiCrossingDrillBase.smokeWhy[1]);
        step(bot(4), t + AiCrossingDrillBase.SMOKE_TRY);
        assertEquals(Phase.SMOKE, op.phase);
        step(bot(4), t + 1 + AiCrossingDrillBase.SMOKE_TRY);
        assertEquals(Phase.SECURITY, op.phase);
        assertFalse(op.smoked);
    }

    @Test
    void aLiveFoeKnownNearTheFarBankIsWatched() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        // known of, seen FIRED ago, WATCHED from the far bank's middle: asked if it lives
        TargetMemory.Contact c = new TargetMemory.Contact(30);
        c.state = TargetMemory.State.LOST;
        c.x = 16.5 + AiCrossingDrillBase.WATCHED;
        c.z = 24.5;
        c.seenTick = t + 1 - AiCrossingDrillBase.FIRED;
        c.lostTick = c.seenTick;
        bot(5).memory.contacts().add(c);
        // one further off: not asked
        TargetMemory.Contact d = new TargetMemory.Contact(31);
        d.state = TargetMemory.State.LOST;
        d.x = 16.5;
        d.z = 24.5 + AiCrossingDrillBase.WATCHED + 0.1;
        d.seenTick = d.lostTick = t;
        bot(5).memory.contacts().add(d);
        // one there known of longer ago than FIRED: not asked
        TargetMemory.Contact e = new TargetMemory.Contact(32);
        e.state = TargetMemory.State.LOST;
        e.x = 16.5;
        e.z = 24.5;
        e.seenTick = e.lostTick = t + 1 - AiCrossingDrillBase.FIRED - 1;
        bot(5).memory.contacts().add(e);
        log.clear();
        step(bot(4), t + 1);
        assertTrue(log.contains("foe 5 30"));
        assertFalse(log.contains("foe 5 31"));
        assertFalse(log.contains("foe 5 32"));
        assertEquals(Phase.SECURITY, op.phase, "dead: not watched");
        forget();
        squad();
        t = begin();
        op = op();
        allThere(op);
        bot(5).memory.contacts().add(c);
        c.seenTick = c.lostTick = t + 1 - AiCrossingDrillBase.FIRED;
        liveFoes.add(30);
        int why = AiCrossingDrillBase.smokeWhy[2];
        step(bot(4), t + 1);
        assertEquals(Phase.SMOKE, op.phase);
        assertEquals(why + 1, AiCrossingDrillBase.smokeWhy[2]);
    }

    @Test
    void theGatheringEndsAfterGatherMaxIfNotAllAreThere() {
        long t = begin();
        Op<Bot> op = op();
        steps(t + 1, t + AiCrossingDrillBase.GATHER_MAX - 1);
        assertEquals(Phase.GATHER, op.phase);
        step(bot(4), t + AiCrossingDrillBase.GATHER_MAX);
        assertEquals(Phase.SECURITY, op.phase);
        // failed to its place counts as there
        forget();
        squad();
        t = begin();
        op = op();
        allThere(op);
        bot(1).mover.arrived = false;
        step(bot(4), t + 1);
        assertEquals(Phase.GATHER, op.phase);
        // there, but to another place: not there
        bot(1).mover.arrived = true;
        bot(1).mover.goal = at(1, 0, 1);
        step(bot(4), t + 2);
        assertEquals(Phase.GATHER, op.phase);
        bot(1).mover.goal = op.bank.get(bot(1));
        bot(1).mover.arrived = false;
        bot(1).mover.failed = true;
        step(bot(4), t + 3);
        assertEquals(Phase.SECURITY, op.phase);
    }

    /** the security over: both at their places past the middle */
    private long securityOver(long t) {
        Op<Bot> op = op();
        allThere(op);
        step(bot(4), t + 1);
        arrive(op, bot(4));
        arrive(op, bot(3));
        assertTrue(step(bot(4), t + 2));
        assertTrue(step(bot(3), t + 2));
        assertEquals(Set.of(bot(3), bot(4)), op.over);
        return t + 2;
    }

    @Test
    void theSecurityOverTheMainBodyByPairsThenTheCoverLast() {
        riflemen();
        long t = begin();
        Op<Bot> op = op();
        // no base, no marksman: the cover the farthest rifleman (six: more than SECURITY + 1 left)
        assertEquals(List.of(1), ids(op.cover));
        assertEquals(List.of(4, 3), ids(op.security));
        assertEquals(List.of(5, 2, 6), ids(op.main));
        t = securityOver(t);
        int pairs = AiCrossingDrillBase.pairsSent;
        step(bot(4), t + 1);
        assertEquals(Phase.MAIN, op.phase);
        assertEquals(Set.of(bot(5), bot(2)), op.going.keySet());
        assertEquals(2, op.sentMain);
        assertEquals(pairs + 1, AiCrossingDrillBase.pairsSent);
        // the pair not over yet: none more
        step(bot(4), t + 2);
        assertEquals(2, op.sentMain);
        // the pair over: the next
        arrive(op, bot(5));
        arrive(op, bot(2));
        step(bot(5), t + 2);
        step(bot(2), t + 2);
        step(bot(4), t + 3);
        assertEquals(Set.of(bot(6)), op.going.keySet());
        assertEquals(3, op.sentMain);
        assertEquals(pairs + 2, AiCrossingDrillBase.pairsSent);
        arrive(op, bot(6));
        step(bot(6), t + 3);
        int last = AiCrossingDrillBase.lastSent;
        step(bot(4), t + 4);
        assertEquals(Phase.LAST, op.phase);
        assertEquals(Set.of(bot(1)), op.going.keySet());
        assertEquals(last + 1, AiCrossingDrillBase.lastSent);
        log.clear();
        step(bot(1), t + 4);
        assertEquals(List.of("crossing 1 " + PosLong.shortString(op.going.get(bot(1))) + " run: over the river last, the near side's security"), log);
        // the last over: all over, the crossing ended
        arrive(op, bot(1));
        step(bot(1), t + 4);
        int over = AiCrossingDrillBase.over;
        assertFalse(step(bot(4), t + 5));
        assertEquals(over + 1, AiCrossingDrillBase.over);
        assertNull(op());
        assertTrue(level().of.isEmpty());
    }

    @Test
    void aPairNotOverInPairMaxTheNextGoes() {
        riflemen();
        long t = begin();
        Op<Bot> op = op();
        t = securityOver(t);
        step(bot(4), t + 1);
        assertEquals(2, op.sentMain);
        step(bot(4), t + AiCrossingDrillBase.PAIR_MAX);
        assertEquals(2, op.sentMain);
        step(bot(4), t + 1 + AiCrossingDrillBase.PAIR_MAX);
        assertEquals(3, op.sentMain);
        assertEquals(t + 1 + AiCrossingDrillBase.PAIR_MAX, op.phaseAt);
    }

    @Test
    void noneOfTheSecurityOverItGoesAgainFromTheMainBodyTwiceAtMost() {
        riflemen();
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        step(bot(4), t + 1);
        assertEquals(List.of(4, 3), ids(op.security));
        // the security down: made up again from the main body's first
        bot(4).alive = bot(3).alive = false;
        step(bot(5), t + 2);
        assertEquals(1, op.securityTries);
        assertEquals(List.of(5, 2), ids(op.security));
        assertEquals(List.of(6), ids(op.main));
        assertEquals(Set.of(bot(5), bot(2)), op.going.keySet());
        assertEquals(t + 2, op.phaseAt);
        // let be (failed FAILS times on its way): not over
        for (Bot b : List.of(bot(5), bot(2))) {
            b.mover.goal = op.going.get(b);
            b.mover.failed = true;
            b.mover.arrived = false;
            for (int i = 0; i < AiCrossingDrillBase.FAILS - 1; i++) assertTrue(step(b, t + 2));
            assertFalse(step(b, t + 2), "let be");
            assertFalse(op.going.containsKey(b));
        }
        assertEquals(Set.of(bot(5), bot(2)), op.stuck);
        // none over: again (its second), the security full already, none to send
        step(bot(6), t + 3);
        assertEquals(2, op.securityTries);
        assertEquals(Phase.SECURITY, op.phase);
        assertEquals(List.of(6), ids(op.main));
        // twice: the main body goes all the same
        step(bot(6), t + 4);
        assertEquals(Phase.MAIN, op.phase);
        assertEquals(Set.of(bot(6)), op.going.keySet());
    }

    @Test
    void shotAtSwimmingFromAcrossShortOfHalfItSwimsBackAndGoesWithTheNextPair() {
        riflemen();
        long t = begin();
        Op<Bot> op = op();
        t = securityOver(t);
        step(bot(4), t + 1);
        assertEquals(List.of(5, 2, 6), ids(op.main));
        assertEquals(2, op.sentMain);
        Bot s = bot(2);
        long first = op.going.get(s);
        s.swim(true);
        s.z = 16.4;
        s.hit(across());
        int back = AiCrossingDrillBase.back;
        log.clear();
        assertTrue(step(s, t + 1));
        assertEquals(back + 1, AiCrossingDrillBase.back);
        assertFalse(op.going.containsKey(s));
        assertEquals(t + 1 + AiCrossingDrillBase.BACK_WAIT, op.backUntil.get(s));
        // out of the pair sent (sentMain 2 to 1), in again at sentMain: with the next pair
        assertEquals(1, op.sentMain);
        assertEquals(List.of(5, 2, 6), ids(op.main));
        assertEquals(List.of("crossing 2 " + PosLong.shortString(op.bank.get(s)) + " run: shot at swimming over, from across and not half over: back to the near bank"), log);
        // the security shot at so: back, out of no list
        Bot f = bot(5);
        assertTrue(op.going.containsKey(f));
        // (made one of the security by hand: out of the main body, before the pairs' count)
        op.main.remove(f);
        op.sentMain--;
        op.security.add(f);
        f.swim(true);
        f.z = 16.4;
        f.hit(bot(40));
        assertTrue(step(f, t + 1));
        assertFalse(op.main.contains(f));
        assertEquals(List.of(2, 6), ids(op.main));
        // busy till BACK_WAIT is over: not sent again before
        s.swim(false);
        s.z = 6.5;
        s.hit(null);
        f.swim(false);
        f.z = 6.5;
        f.hit(null);
        step(bot(6), t + AiCrossingDrillBase.BACK_WAIT);
        assertFalse(op.going.containsKey(s));
        assertFalse(op.going.containsKey(bot(6)), "the pair waits for it");
        step(bot(6), t + 1 + AiCrossingDrillBase.BACK_WAIT);
        assertTrue(op.going.containsKey(s), "with the next pair");
        assertEquals(first, op.going.get(s), "to the place it had");
        assertTrue(op.going.containsKey(bot(6)));
    }

    @Test
    void shotAtFromTheNearSideOrPastHalfItGoesOn() {
        long t = begin();
        Op<Bot> op = op();
        t = securityOver(t);
        // the main body (5) sent
        step(bot(4), t + 1);
        Bot s = bot(5);
        assertTrue(op.going.containsKey(s));
        s.swim(true);
        s.z = 16.5;
        s.hit(across());
        int onward = AiCrossingDrillBase.onward;
        log.clear();
        assertTrue(step(s, t + 1));
        assertTrue(op.going.containsKey(s), "half over: on");
        assertEquals(onward + 1, AiCrossingDrillBase.onward);
        step(s, t + 2);
        assertEquals(onward + 1, AiCrossingDrillBase.onward, "once each");
        // short of half, the fire from the near side: on
        Bot foe = bot(40);
        foe.z = 2.5;
        s.z = 16.4;
        s.hit(foe);
        assertTrue(step(s, t + 3));
        assertTrue(op.going.containsKey(s));
        // from across: back
        foe.z = 16.6;
        assertTrue(step(s, t + 4));
        assertFalse(op.going.containsKey(s));
    }

    @Test
    void overItHoldsTheFarBankWatchingOnTillItSeesAFoe() {
        long t = begin();
        Op<Bot> op = op();
        t = securityOver(t);
        log.clear();
        assertTrue(step(bot(4), t));
        assertEquals(List.of("crossing 4 16, 0, 30 walk look 16.5 1.1 40.5: over, holds the far bank till all are over"), log);
        bot(4).mover.goal = Long.MIN_VALUE;
        log.clear();
        step(bot(4), t);
        assertEquals(List.of("crossing 4 16, 0, 24 walk look 16.5 1.1 40.5: over, holds the far bank till all are over"), log);
        TargetMemory.Contact c = new TargetMemory.Contact(20);
        c.state = TargetMemory.State.VISIBLE;
        c.x = 16.5;
        c.z = 40.5;
        bot(4).memory.contacts().add(c);
        assertFalse(step(bot(4), t), "a foe in sight: it fights");
    }

    @Test
    void notThereYetOrOnTheNearSideItIsNotOver() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        step(bot(4), t + 1);
        Bot b = bot(4);
        long to = op.going.get(b);
        b.mover.goal = to;
        b.mover.arrived = true;
        // arrived, but on the near side (z 16.5 is the middle): not over, on its way still
        b.z = 16.5;
        assertTrue(step(b, t + 1));
        assertFalse(op.over.contains(b));
        b.z = 16.6;
        b.swim(true);
        assertTrue(step(b, t + 1));
        assertFalse(op.over.contains(b));
        b.swim(false);
        b.mover.goal = to + 1;
        assertTrue(step(b, t + 1));
        assertFalse(op.over.contains(b), "another goal");
        b.mover.goal = to;
        assertTrue(step(b, t + 1));
        assertTrue(op.over.contains(b));
        assertFalse(op.going.containsKey(b));
    }

    // ------------------------------------------------------------------ the end of it

    @Test
    void theOrderTakenBackFromAllNotOverAndNoneOnItsWayEndsIt() {
        long t = begin();
        Op<Bot> op = op();
        for (Bot b : six) noOrder.add(b.body.id());
        int why = AiCrossingDrillBase.whyNot[2], notOver = AiCrossingDrillBase.notOver;
        assertFalse(step(bot(4), t + 1));
        assertEquals(why + 1, AiCrossingDrillBase.whyNot[2]);
        assertEquals(notOver + 1, AiCrossingDrillBase.notOver);
        assertNull(op());
        assertTrue(level().of.isEmpty());
        assertNotNull(op);
        // one on its way: kept
        forget();
        squad();
        noOrder.clear();
        t = begin();
        allThere(op());
        step(bot(4), t + 1);
        for (Bot b : six) noOrder.add(b.body.id());
        assertTrue(step(bot(4), t + 2));
        assertNotNull(op());
        // one with its order still: kept
        noOrder.remove(5);
        op().going.clear();
        assertTrue(step(bot(5), t + 3));
        assertNotNull(op());
    }

    @Test
    void allDeadOrTooLongEndsIt() {
        long t = begin();
        for (Bot b : six) b.alive = false;
        int why0 = AiCrossingDrillBase.whyNot[0];
        assertFalse(step(bot(4), t + 1));
        assertEquals(why0 + 1, AiCrossingDrillBase.whyNot[0]);
        assertNull(op());
        forget();
        squad();
        t = begin();
        Op<Bot> op = op();
        int why1 = AiCrossingDrillBase.whyNot[1];
        steps(t + 1, t + AiCrossingDrillBase.MAX);
        assertSame(op, op());
        assertFalse(step(bot(4), t + AiCrossingDrillBase.MAX + 1));
        assertNull(op());
        assertEquals(why1 + 1, AiCrossingDrillBase.whyNot[1]);
    }

    @Test
    void theDeadAreTakenOutOfItsParts() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        step(bot(4), t + 1);
        bot(3).alive = false;
        bot(2).alive = false;
        bot(5).alive = false;
        step(bot(4), t + 2);
        assertEquals(List.of(1, 4, 6), ids(op.members));
        assertEquals(List.of(), ids(op.main));
        assertEquals(List.of(6, 1), ids(op.cover));
        assertEquals(List.of(4), ids(op.security));
        assertFalse(op.going.containsKey(bot(3)));
        assertNull(level().of.get(3));
        assertNull(level().of.get(2));
    }

    @Test
    void offItIsLetGo() {
        long t = begin();
        on = false;
        int notOver = AiCrossingDrillBase.notOver;
        assertFalse(step(bot(4), t + 1));
        assertEquals(notOver + 1, AiCrossingDrillBase.notOver);
        assertNull(op());
        assertFalse(AiCrossingDrillBase.dry(staff, LEVEL, bot(4), false));
        assertTrue(AiCrossingDrillBase.dry(staff, LEVEL, bot(4), true));
    }

    // ------------------------------------------------------------------ dry, fire

    @Test
    void dryInACrossingUnlessSentOverSwimming() {
        long t = begin();
        Op<Bot> op = op();
        assertTrue(AiCrossingDrillBase.dry(staff, LEVEL, bot(4), false), "in it, not sent: dry");
        allThere(op);
        step(bot(4), t + 1);
        assertFalse(AiCrossingDrillBase.dry(staff, LEVEL, bot(4), true), "sent over swimming");
        // a ford: dry though sent
        Op<Bot> ford = new Op<>("red", new Task(16.5, 9.5, CrossingKind.FORD, 16.5, 24.5), op.near, op.far, 0, 1, t);
        ford.going.put(bot(4), op.far);
        level().of.put(4, ford);
        assertTrue(AiCrossingDrillBase.dry(staff, LEVEL, bot(4), false));
        // none: as under fire
        assertFalse(AiCrossingDrillBase.dry(staff, LEVEL, new Bot(50, 0.5, 0.5), false));
        assertTrue(AiCrossingDrillBase.dry(staff, LEVEL, new Bot(51, 0.5, 0.5), true));
        assertNull(AiCrossingDrillBase.role(LEVEL, bot(50)));
    }

    @Test
    void underFireTheTickIsKept() {
        long t = lookTick(bot(4), time) + 1;
        bot(4).hit(across());
        step(bot(4), t);
        assertEquals(t, level().fired.get(4));
        step(bot(5), t);
        assertFalse(level().fired.containsKey(5));
    }

    // ------------------------------------------------------------------ the rest of it

    @Test
    void theCheckTakesTheStepWhenSet() {
        List<Integer> asked = new ArrayList<>();
        AiCrossingDrillBase.check = new AiCrossingDrillBase.StepCheck() {
            @Override
            public <B extends AiBotBase> boolean step(AiCrossingBase.Staff<B> s, B bot, Object level, long tick) {
                asked.add(bot.body.id());
                return true;
            }
        };
        long t = lookTick(bot(4), time);
        assertTrue(step(bot(4), t));
        assertEquals(List.of(4), asked);
        assertNull(op(), "core's own step not run");
        assertTrue(log.isEmpty());
    }

    @Test
    void aCrossingNoneCameByIsLetGoAtAnothersStep() {
        long t = begin();
        Bot other = new Bot(50, 0.5, -40.5);
        noOrder.add(50);
        int why = AiCrossingDrillBase.whyNot[3];
        assertNotNull(op());
        assertFalse(step(other, t + AiCrossingDrillBase.STALE + 1));
        assertNull(op());
        assertEquals(why + 1, AiCrossingDrillBase.whyNot[3]);
    }

    /** a watch with the bot its scout, its next point that one, kept this tick */
    private void watchFor(Bot b, long tick, long point) {
        AiCrossingBase.Watch<Bot> w = new AiCrossingBase.Watch<>("red", 1, at(16, 0, 11), at(16, 0, 24), 0, 1, tick);
        w.members.add(b);
        w.scouts.put(b, new ArrayList<>(List.of(point)));
        w.last = tick;
        level().watches.add(w);
        level().watching.put(b.body.id(), w);
    }

    @Test
    void withoutAnOrderAScoutGoesAlongTheBankAndOffItsWatchIsLetGo() {
        long t = time;
        noOrder.add(4);
        watchFor(bot(4), t, at(20, 0, 10));
        assertTrue(AiCrossingDrillBase.dry(staff, LEVEL, bot(4), false), "in a watch: dry");
        log.clear();
        assertTrue(step(bot(4), t));
        assertEquals(List.of("task 4 " + t, "scout 4"), log);
        on = false;
        assertFalse(AiCrossingDrillBase.dry(staff, LEVEL, bot(4), false), "off: its watch not asked");
        assertFalse(step(bot(4), t + 1));
        assertNull(AiCrossingBase.watching(LEVEL, bot(4)));
        assertTrue(level().watches.isEmpty());
    }

    @Test
    void whoJoinsAndWhere() {
        long t = begin();
        Op<Bot> op = op();
        // swimming: not
        Bot wet = new Bot(7, 16.5, 13.5);
        wet.swim(true);
        assertFalse(step(wet, t));
        assertNull(level().of.get(7));
        // at the river's middle (side 0): with the near side
        Bot mid = new Bot(8, 16.5, 16.5);
        assertEquals(0, AiCrossingDrillBase.side(op, 16.5, 16.5));
        // (in it; it waits at its bank place only short of the middle, so not this tick)
        assertFalse(step(mid, t));
        assertSame(op, level().of.get(8));
        assertEquals(List.of(5, 8), ids(op.main));
        // a member out of `of`: not taken in again
        int joined = AiCrossingDrillBase.joined;
        level().of.remove(4);
        assertTrue(step(bot(4), t));
        assertEquals(7, op.members.size());
        assertEquals(joined, AiCrossingDrillBase.joined);
        // in the last part: with the near side's security
        op.phase = Phase.LAST;
        Bot late = new Bot(10, 16.5, 5.5);
        assertTrue(step(late, t));
        assertTrue(op.cover.contains(late));
        assertFalse(op.main.contains(late));
        // over, out of JOIN of the far bank: not
        op.phase = Phase.SECURITY;
        Bot far = new Bot(9, 16.5, 24.5 + AiCrossingDrillBase.JOIN + 1);
        assertFalse(step(far, t));
        assertNull(level().of.get(9));
    }

    @Test
    void aDeadOneMakesNoCrossing() {
        bot(4).alive = false;
        assertFalse(step(bot(4), lookTick(bot(4), time)));
        assertNull(op());
    }

    @Test
    void aPlaceInTheWaterIsTheRallyPointItself() {
        long t = time;
        Op<Bot> op = new Op<>("red", ORDER, at(16, 0, 11), at(16, 0, 15), 0, 1, t);
        op.phase = Phase.SECURITY;
        op.last = t;
        level().ops.put(KEY, op);
        Bot over = new Bot(9, 16.5, 20.5);
        assertTrue(step(over, t));
        assertEquals(op.far, op.going.get(over));
    }

    @Test
    void afterSecurityMaxTheSecurityGoesAgainNotOneJustBackNorOneOnItsWay() {
        long t = begin();
        Op<Bot> op = op();
        allThere(op);
        step(bot(4), t + 1);
        assertEquals(Set.of(bot(4), bot(3)), op.going.keySet());
        long b = t + AiCrossingDrillBase.SECURITY_MAX;
        steps(t + 2, b - 1);
        // 4 shot at swimming short of half: back
        bot(4).swim(true);
        bot(4).z = 14.5;
        bot(4).hit(across());
        assertTrue(step(bot(4), b));
        assertFalse(op.going.containsKey(bot(4)));
        int sent = AiCrossingDrillBase.securitySent;
        step(bot(3), b + 1);
        assertEquals(1, op.securityTries);
        assertEquals(b + 1, op.phaseAt);
        assertFalse(op.going.containsKey(bot(4)), "back a moment ago");
        assertEquals(sent, AiCrossingDrillBase.securitySent, "none sent: 3 on its way still");
    }

    @Test
    void sentBackOnlySwimmingShortOfHalfUnderFireFromAcrossNotInTheLast() {
        long t = begin();
        Op<Bot> op = op();
        t = securityOver(t);
        step(bot(4), t + 1);
        Bot s = bot(5);
        assertTrue(op.going.containsKey(s));
        // not swimming: on
        Bot foe = across();
        s.z = 14.5;
        s.hit(foe);
        assertTrue(step(s, t + 1));
        assertTrue(op.going.containsKey(s));
        // the fire from the middle: not from across
        s.swim(true);
        s.z = 16.4;
        foe.z = 16.5;
        assertTrue(step(s, t + 1));
        assertTrue(op.going.containsKey(s));
        // in the last part: on
        foe.z = 30.5;
        op.phase = Phase.LAST;
        assertTrue(step(s, t + 1));
        assertTrue(op.going.containsKey(s));
        op.phase = Phase.MAIN;
        // pinned, none known that hit it: from across, back
        s.hit(null);
        s.prone.pin(t + 1);
        assertTrue(step(s, t + 1));
        assertFalse(op.going.containsKey(s));
    }

    @Test
    void inTheLastAStuckCoverWaitsAndOneSwimmingIsNotSent() {
        long t = begin();
        Op<Bot> op = op();
        op.phase = Phase.LAST;
        op.stuck.add(bot(2));
        TargetMemory.Contact c = new TargetMemory.Contact(20);
        c.state = TargetMemory.State.VISIBLE;
        c.x = 16.5;
        c.z = 30.5;
        bot(2).memory.contacts().add(c);
        log.clear();
        assertTrue(step(bot(2), t));
        assertEquals(List.of("crossing 2 20, 0, 6 run look 16.5 1.1 24.5: at the near bank, waits its turn to cross"), log);
        bot(1).swim(true);
        step(bot(4), t + 1);
        assertFalse(op.going.containsKey(bot(1)));
        assertTrue(op.going.containsKey(bot(6)));
    }

    @Test
    void oneOfTheRestOverTheMiddleUnsentDoesNothing() {
        long t = begin();
        bot(5).z = 20.5;
        log.clear();
        assertFalse(step(bot(5), t));
        assertTrue(log.isEmpty());
    }

    @Test
    void allOverOrStuckEndsItOver() {
        long t = begin();
        Op<Bot> op = op();
        for (Bot b : six) (b.body.id() % 2 == 0 ? op.over : op.stuck).add(b);
        int over = AiCrossingDrillBase.over;
        assertFalse(step(bot(4), t + 1));
        assertEquals(over + 1, AiCrossingDrillBase.over);
        assertNull(op());
    }

    @Test
    void theOrderIsAskedOfThoseNotOverOnly() {
        long t = begin();
        Op<Bot> op = op();
        op.over.add(bot(3));
        op.over.add(bot(4));
        noOrder.addAll(List.of(1, 2, 5, 6));
        log.clear();
        assertFalse(step(bot(5), t + 1));
        assertNull(op());
        assertEquals(List.of("task 2 " + (t + 1), "task 1 " + (t + 1), "task 5 " + (t + 1), "task 6 " + (t + 1)), log);
    }

    @Test
    void onASlantTheSmokeAndTheMiddleGoAlongTheWay() {
        long t = begin();
        Op<Bot> op = op();
        Op<Bot> slant = new Op<>("red", ORDER, op.near, op.far, 0.6, 0.8, t);
        assertEquals(0, AiCrossingDrillBase.side(slant, 16.5 - 0.6 * 1.5, 18.0 - 0.8 * 1.5), 1e-9);
        slant.members.addAll(op.members);
        slant.cover.addAll(op.cover);
        slant.security.addAll(op.security);
        slant.main.addAll(op.main);
        slant.bank.putAll(op.bank);
        slant.phase = Phase.SMOKE;
        level().ops.put(KEY, slant);
        for (Bot b : six) level().of.put(b.body.id(), slant);
        throwers.add(4);
        log.clear();
        step(bot(4), t + 1);
        assertTrue(log.contains("smoke 4 " + (16.5 - 0.6 * 1) + " 0.0 " + (24.5 - 0.8 * 1)), log.toString());
    }

    @Test
    void aStuckOneOfTheMainBodyCountsOverForTheLast() {
        riflemen();
        long t = begin();
        Op<Bot> op = op();
        t = securityOver(t);
        step(bot(4), t + 1);
        arrive(op, bot(5));
        arrive(op, bot(2));
        step(bot(5), t + 1);
        step(bot(2), t + 1);
        step(bot(4), t + 2);
        assertEquals(Set.of(bot(6)), op.going.keySet());
        op.going.remove(bot(6));
        op.stuck.add(bot(6));
        step(bot(4), t + 3);
        assertEquals(Phase.LAST, op.phase);
    }

    @Test
    void oneLeftOutOfThePairsSentGoesWithTheNext() {
        riflemen();
        long t = begin();
        Op<Bot> op = op();
        t = securityOver(t);
        op.phase = Phase.MAIN;
        op.sentMain = 3;
        op.over.add(bot(5));
        op.over.add(bot(6));
        step(bot(4), t + 1);
        assertEquals(List.of(5, 6, 2), ids(op.main));
        assertEquals(3, op.sentMain);
        assertEquals(Set.of(bot(2)), op.going.keySet());
    }

    @Test
    void aPlaceInTheWaterLooksForTheEdgeFromBehindIt() {
        orders.put("red", new Task(16.5, 13.5, CrossingKind.SWIM, 16.5, 24.5));
        long t = lookTick(bot(4), time);
        assertTrue(step(bot(4), t));
        @SuppressWarnings("unchecked")
        Op<Bot> op = (Op<Bot>) level().ops.get("red:17:14");
        assertEquals(at(16, 0, 11), op.near);
    }
}
