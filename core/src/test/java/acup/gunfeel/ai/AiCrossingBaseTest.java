package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.ai.AiEntryBaseTest.Grid;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.WorldView;

// A squad at its bank of a river with a foe across and no order (AiCrossingBase, N15), on hand-made ground: the banks
// of a swim off a path and off a line, the watch begun and joined, the scouts sent along the bank, the looks across
// (a swim narrow enough, a bridge, a ford), the watch kept and let go, the report, the sweep.
class AiCrossingBaseTest {
    private static final Object LEVEL = new Object();
    static final byte WATER = Voxel.of(Voxel.OPEN, false, 0, true, false, false);

    /** a river along x at z 12 to `to`, three deep (y -3..-1), its top at y 0; a ford at x 22..23 (the bed at y -2) if asked */
    static Grid river(boolean ford, int to) {
        return river(ford, to, 2);
    }

    /** as above, on ground w sections a side (the river all across it) */
    static Grid river(boolean ford, int to, int w) {
        Grid g = new Grid(w);
        for (int x = 0; x < 16 * w; x++)
            for (int z = 12; z <= to; z++)
                for (int y = -3; y <= -1; y++) {
                    boolean bed = ford && (x == 22 || x == 23) && y < -1;
                    g.set(x, y, z, bed ? AiEntryBaseTest.STONE : WATER);
                }
        return g;
    }

    /** 26.2's PathSearchTest.river, built: z 12..19 */
    static Grid river(boolean ford) {
        return river(ford, 19).build();
    }

    static long at(int x, int y, int z) {
        return PosLong.block(x, y, z);
    }

    // ------------------------------------------------------------------ the banks (moved from AiCrossingTest)

    @Test
    void theBanksOfTheSwimOnAPath() {
        Grid g = river(false);
        PathSearch.Result r = PathSearch.find(g, at(16, 0, 8), at(16, 0, 23), 0, 4000, PathSearch.Cost.NONE);
        assertTrue(r.reached);
        long[] b = AiCrossingBase.banks(g, r.cells);
        assertNotNull(b);
        // the last cell on the near bank, the first on the far one: dry, either side of the river (z 12..19)
        assertTrue(PosLong.blockZ(b[0]) <= 11, PosLong.shortString(b[0]));
        assertTrue(PosLong.blockZ(b[1]) >= 20, PosLong.shortString(b[1]));
    }

    @Test
    void aWadeIsNoSwimToCross() {
        Grid g = river(true);
        PathSearch.Result r = PathSearch.find(g, at(16, 0, 8), at(16, 0, 23), 0, 4000, PathSearch.Cost.NONE);
        assertTrue(r.reached);
        assertNull(AiCrossingBase.banks(g, r.cells));
    }

    @Test
    void theBanksOnAStraightLineAcross() {
        Grid g = river(false);
        long[] b = AiCrossingBase.line(g, new Vec3d(16.5, 0, 6.5), new Vec3d(16.5, 0, 26.5));
        assertNotNull(b);
        assertEquals(11, PosLong.blockZ(b[0]));
        assertEquals(20, PosLong.blockZ(b[1]));
        // along the bank: no water to cross
        assertNull(AiCrossingBase.line(g, new Vec3d(2.5, 0, 6.5), new Vec3d(28.5, 0, 6.5)));
    }

    @Test
    void aSwimOfTwoIsNoRiverToCross() {
        Grid g = river(false, 13).build();
        assertNull(AiCrossingBase.line(g, new Vec3d(16.5, 0, 6.5), new Vec3d(16.5, 0, 26.5)), "two cells of water: SWIMS is three");
        Grid three = river(false, 14).build();
        long[] b = AiCrossingBase.line(three, new Vec3d(16.5, 0, 6.5), new Vec3d(16.5, 0, 26.5));
        assertNotNull(b);
        assertEquals(15, PosLong.blockZ(b[1]));
    }

    @Test
    void theEdgeIsTheLastDryCellBeforeTheWater() {
        Grid g = river(false);
        assertEquals(at(16, 0, 11), AiCrossingBase.edge(g, 16.5, 0, 4.5, 16.5, 26.5));
        // along the bank: no water, none
        assertEquals(AiCrossingBase.NONE, AiCrossingBase.edge(g, 2.5, 0, 6.5, 28.5, 6.5));
        // a wade is water too (wet): its edge as well
        Grid f = river(true);
        assertEquals(at(22, 0, 11), AiCrossingBase.edge(f, 22.5, 0, 4.5, 22.5, 26.5));
    }

    // ------------------------------------------------------------------ the watch

    private Grid grid = river(false);
    private long time = 1000;
    private final List<String> log = new ArrayList<>();
    /** set: the dry way search's answer, instead of the grid's */
    private PathSearch.@Nullable Result way;

    private final AiCrossingBase.Staff<Bot> staff = new AiCrossingBase.Staff<>() {
        @Override
        public CellSource map(Object level) {
            assertSame(LEVEL, level);
            return grid;
        }

        @Override public boolean on() { return true; }

        @Override
        public void reported(Object level, String team) {
            assertSame(LEVEL, level);
            log.add("reported " + team);
        }

        @Override
        public PathSearch.Result find(CellSource map, long start, long end, int nodes) {
            assertSame(grid, map);
            log.add("find " + PosLong.shortString(start) + " " + PosLong.shortString(end) + " " + nodes);
            return way != null ? way : PathSearch.find(map, start, end, 1.5, nodes, PathSearch.Cost.NONE, true);
        }

        @Override public AiCrossingBase.@Nullable Task task(Bot b, long tick) { return null; }
        @Override public void scout(Bot b, long to, long far, long tick) { throw new AssertionError("the drill's"); }
        @Override public void crossing(Bot b, long cell, boolean run, boolean look, double lookX, double lookY, double lookZ, long tick, String what) { throw new AssertionError("the drill's"); }
        @Override public void coverFire(Bot b, double x, double y, double z, long tick, boolean lifted) { throw new AssertionError("the drill's"); }
        @Override public boolean smokeOver(Bot b, Object level, double x, double y, double z, long tick) { throw new AssertionError("the drill's"); }
        @Override public boolean liveFoe(Object level, Bot b, int id) { throw new AssertionError("the drill's"); }
        @Override public long shotTick(Bot b) { throw new AssertionError("the drill's"); }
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

    /** a mover whose way, goal and its ends the test sets */
    static final class Walk extends AiMoverBase {
        long goal = Long.MIN_VALUE;
        long[] path = new long[0];
        boolean arrived, failed, refused, noWay;

        Walk(Body b) {
            super(b);
        }

        @Override public long goal() { return goal; }
        @Override public boolean goalIs(long cell) { return goal == cell; }
        @Override public boolean arrived() { return arrived; }
        @Override public boolean failed() { return failed; }
        @Override public boolean refused() { return refused; }
        @Override public boolean noWay() { return noWay; }
        @Override public long[] path() { return path; }
    }

    final class Bot extends AiBotBase {
        double x, y, z;
        String team = "red";
        AiRole as = AiRole.RIFLE;
        boolean alive = true, inWater, eyeInWater;
        final Walk mover;
        final AiProneBase prone;

        Bot(int id, double x, double z) {
            super(body(id), SensesTest.P);
            this.x = x;
            this.z = z;
            bodies.put(id, this);
            mover = new Walk(body);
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
    }

    private final java.util.Map<Integer, Bot> bodies = new java.util.HashMap<>();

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
                case "lastHurtBy" -> null;
                case "hashCode" -> id;
                case "equals" -> p == a[0];
                case "toString" -> "body " + id;
                default -> throw new AssertionError("the body not asked: " + m.getName());
            };
        });
    }

    @AfterEach
    void forget() {
        AiCrossingBase.forget(LEVEL);
        AiSquadsBase.forgetLevel(LEVEL);
        AiBotsBase.LEVELS.remove(LEVEL);
    }

    /** three of the red on the near bank (z 6.5) at x 10.5, 14.5, 18.5, a squad */
    private List<Bot> squad() {
        List<Bot> out = List.of(new Bot(1, 10.5, 6.5), new Bot(2, 14.5, 6.5), new Bot(3, 18.5, 6.5));
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        assertNotNull(AiSquadsBase.squadOf(out.get(0)));
        return out;
    }

    /** a foe (id 9) in its sight at x z, across the river, its focus */
    private static TargetMemory.Contact seen(Bot b, double x, double z) {
        TargetMemory.Contact c = new TargetMemory.Contact(9);
        c.state = TargetMemory.State.VISIBLE;
        c.x = c.lostX = x;
        c.z = c.lostZ = z;
        b.memory.contacts().add(c);
        b.memory.focusId = 9;
        return c;
    }

    /** a foe (id) lost at x z at this tick */
    private static TargetMemory.Contact lost(Bot b, int id, double x, double z, long tick) {
        TargetMemory.Contact c = new TargetMemory.Contact(id);
        c.state = TargetMemory.State.LOST;
        c.x = c.lostX = x;
        c.z = c.lostZ = z;
        c.lostTick = tick;
        b.memory.contacts().add(c);
        return c;
    }

    /** its way to the foe over the river at 16 (its own place to z 23) */
    private void wayOver(Bot b) {
        b.mover.path = PathSearch.find(grid, PathSearch.snap(grid, b.x, 0, b.z), at(16, 0, 23), 0, 4000, PathSearch.Cost.NONE).cells;
    }

    /** the tick on or after `from` at which (tick + id) % LOOK is 0 (and % LOOK_FAR too, if asked) */
    private static long tickFor(Bot b, long from, int every) {
        long t = from;
        while ((t + b.body.id()) % every != 0) t++;
        return t;
    }

    private long watch(Bot b, long tick) {
        return AiCrossingBase.watch(staff, b, LEVEL, tick);
    }

    private AiCrossingBase.@Nullable Watch<Bot> watchOf(Bot b) {
        return AiCrossingBase.watching(LEVEL, b);
    }

    private AiCrossingBase.PerLevel level() {
        return AiCrossingBase.per(LEVEL);
    }

    /** one of an ordered crossing going on in the level (the drill's: of has it) */
    private void crossing(Bot b) {
        level().of.put(b.body.id(), new AiCrossingDrillBase.Op<Bot>("red", new AiCrossingBase.Task(16.5, 11.5, CrossingKind.SWIM, 16.5, 26.5), at(16, 0, 10), at(16, 0, 22), 0, 1, time));
    }

    @Test
    void aSquadWhoseWayToAFoeSwimsWatchesItsBank() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        int watches0 = AiCrossingBase.watches, scouted0 = AiCrossingBase.scouted, found0 = AiCrossingBase.found;
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        long to = watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertNotNull(w);
        assertEquals(1, AiCrossingBase.watches - watches0);
        assertEquals("red", w.team);
        assertEquals(1, w.id, "the watch is the squad's of the one that began it");
        assertEquals(AiSquadsBase.squadOf(a).bots, w.members, "all of the squad, in its order");
        assertEquals(Set.copyOf(sq), Set.copyOf(w.members));
        for (Bot b : sq) assertSame(w, watchOf(b));
        assertEquals(Set.of(9), w.foes);
        assertTrue(PosLong.blockZ(w.near) <= 11 && PosLong.blockZ(w.far) >= 20, "the banks of the path's swim");
        assertEquals(1, Math.hypot(w.ux, w.uz), 1e-9);
        assertTrue(w.uz > 0.9, "the way over: toward the far bank");
        assertEquals(t, w.made);
        assertEquals(t, w.last);
        // two scouts, one each way along the bank, out of the water, their first point theirs to go to
        assertEquals(2, w.scouts.size());
        for (List<Long> pts : w.scouts.values()) for (long p : pts) assertTrue(PosLong.blockZ(p) < 12, PosLong.shortString(p));
        // a: the first of the squad's order that may scout (none here is base or marksman) goes +v; the one asked
        if (w.scouts.containsKey(a)) assertEquals(w.scouts.get(a).get(0), to);
        else assertEquals(AiCrossingBase.NONE, to);
        // it looked across from where it is: water 8 across, a place to swim
        assertTrue(AiCrossingBase.scouted - scouted0 >= 1);
        assertEquals(1, AiCrossingBase.found - found0);
        assertEquals(1, w.spots.size());
        assertEquals(CrossingKind.SWIM, w.spots.get(0).kind());
        assertEquals(16.0, w.spots.get(0).z(), 1e-9, "the middle of the river");
        // its first report, its staff told at once
        assertNotNull(w.report);
        assertEquals(t, w.report.tick());
        assertArrayEquals(new int[] {9}, w.report.foeIds());
        assertEquals(w.spots, w.report.spots());
        assertEquals(PosLong.blockX(w.near) + 0.5, w.report.bankX());
        assertEquals(PosLong.blockZ(w.near) + 0.5, w.report.bankZ());
        assertEquals(List.of("reported red"), log);
        assertEquals(List.of(w.report), AiCrossingBase.reports(LEVEL, "red", t));
        assertEquals(List.of(), AiCrossingBase.reports(LEVEL, "blue", t));
    }

    @Test
    void notOffItsTickNorSwimmingNorASquadTooSmall() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        assertEquals(AiCrossingBase.NONE, watch(a, t + 1), "off its LOOK tick");
        assertNull(watchOf(a));
        a.inWater = a.eyeInWater = true;
        assertEquals(AiCrossingBase.NONE, watch(a, t), "swimming already");
        assertNull(watchOf(a));
        a.inWater = a.eyeInWater = false;
        sq.get(2).alive = false;
        time += 100;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        assertEquals(2, AiSquadsBase.squadOf(a).bots.size());
        assertEquals(AiCrossingBase.NONE, watch(a, t + AiCrossingBase.LOOK * 10), "a squad of two: SQUAD is three");
        assertNull(watchOf(a));
    }

    @Test
    void aWayNotTowardTheFoeOrAFoeThisSideIsNoWatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        // the way over, its end no nearer the foe (on this side, east): not toward it
        seen(a, 30.5, 6.5);
        wayOver(a);
        assertEquals(AiCrossingBase.NONE, watch(a, t));
        assertNull(watchOf(a));
        // toward a foe this side that the way goes round through the river: the far bank no nearer it than the near
        a.memory.contacts().clear();
        seen(a, 16.5, 9.5);
        a.mover.path = PathSearch.find(grid, at(10, 0, 6), at(16, 0, 23), 0, 4000, PathSearch.Cost.NONE).cells;
        // (the way's end is further from it than a is: not toward it either; make it toward with a foe just past the end)
        assertEquals(AiCrossingBase.NONE, watch(a, t + AiCrossingBase.LOOK));
        assertNull(watchOf(a));
    }

    @Test
    void aFoeTooFarIsNoWatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        // 64 away and a little: NEAR
        seen(a, 10.5, 6.5 + 64.01);
        wayOver(a);
        assertEquals(AiCrossingBase.NONE, watch(a, tickFor(a, time, AiCrossingBase.LOOK)));
        assertNull(watchOf(a));
    }

    @Test
    void keptOutOfTheWaterWithNoWayItLooksAlongALine() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 10.5, 26.5);
        // no way (its paths begin no swim): refused, failed, its goal over the river
        a.mover.refused = true;
        a.mover.failed = true;
        a.mover.goal = at(10, 0, 24);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertNotNull(w);
        assertEquals(at(10, 0, 11), w.near, "the line's near bank");
        assertEquals(at(10, 0, 20), w.far);
        // noWay does as failed
        forget();
        List<Bot> sq2 = squad();
        Bot b = sq2.get(0);
        seen(b, 10.5, 26.5);
        b.mover.refused = true;
        b.mover.noWay = true;
        b.mover.goal = at(10, 0, 24);
        watch(b, tickFor(b, time, AiCrossingBase.LOOK));
        assertNotNull(watchOf(b));
    }

    @Test
    void notRefusedOrNoGoalOrStillOnItsWayIsNoLine() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 10.5, 26.5);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        a.mover.failed = true;
        a.mover.goal = at(10, 0, 24);
        assertEquals(AiCrossingBase.NONE, watch(a, t), "not refused");
        assertNull(watchOf(a));
        a.mover.refused = true;
        a.mover.failed = false;
        assertEquals(AiCrossingBase.NONE, watch(a, t + AiCrossingBase.LOOK), "neither failed nor no way");
        assertNull(watchOf(a));
        a.mover.failed = true;
        a.mover.goal = Long.MIN_VALUE;
        assertEquals(AiCrossingBase.NONE, watch(a, t + 2 * AiCrossingBase.LOOK), "no goal");
        assertNull(watchOf(a));
        a.mover.goal = at(10, 0, 8);
        assertEquals(AiCrossingBase.NONE, watch(a, t + 3 * AiCrossingBase.LOOK), "its goal not toward the foe by 4");
        assertNull(watchOf(a));
    }

    @Test
    void aFoeLostAcrossTheRiverAWhileIsWatchedOnTheFarLookOnly() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        long t = tickFor(a, time + 200, AiCrossingBase.LOOK_FAR);
        lost(a, 7, 10.5, 26.5, t - AiCrossingBase.OUT_OF_SIGHT);
        assertEquals(AiCrossingBase.NONE, watch(a, t + AiCrossingBase.LOOK), "a LOOK tick, not a LOOK_FAR one");
        assertNull(watchOf(a));
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertNotNull(w);
        assertEquals(Set.of(7), w.foes);
        assertEquals(at(10, 0, 11), w.near);
        // its dry way searched first: none (the river all along)
        assertTrue(log.get(0).startsWith("find "), log.toString());
    }

    @Test
    void aFoeLostTooLatelyOrTooLongAgoOrTooFarIsNoWatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        long t = tickFor(a, time + 2000, AiCrossingBase.LOOK_FAR);
        TargetMemory.Contact c = lost(a, 7, 10.5, 26.5, t - AiCrossingBase.OUT_OF_SIGHT + 1);
        assertEquals(AiCrossingBase.NONE, watch(a, t), "out of sight less than OUT_OF_SIGHT");
        c.lostTick = t - AiCrossingBase.KNOWN - 1;
        assertEquals(AiCrossingBase.NONE, watch(a, t), "lost more than KNOWN ago");
        c.lostTick = t - AiCrossingBase.KNOWN;
        c.lostZ = 6.5 + 64.01;
        assertEquals(AiCrossingBase.NONE, watch(a, t), "further than NEAR");
        c.lostZ = 26.5;
        c.state = TargetMemory.State.GLIMPSED;
        assertEquals(AiCrossingBase.NONE, watch(a, t), "only glimpsed");
        assertNull(watchOf(a));
        assertTrue(log.isEmpty(), log.toString());
        c.state = TargetMemory.State.LOST;
        watch(a, t);
        assertNotNull(watchOf(a), "lost KNOWN ago at most, NEAR at most");
    }

    @Test
    void aDryWayOverIsKeptAndNotLookedForAgain() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        long t = tickFor(a, time + 200, AiCrossingBase.LOOK_FAR);
        lost(a, 7, 10.5, 26.5, t - AiCrossingBase.OUT_OF_SIGHT);
        way = new PathSearch.Result(new long[] {at(10, 0, 6), at(10, 0, 20)}, true, 0, 0, new long[0], new long[0], new int[0], 0);
        assertEquals(AiCrossingBase.NONE, watch(a, t));
        assertNull(watchOf(a));
        assertEquals(t + AiCrossingBase.DRY_KEEP, level().dryWay.get("red:7"));
        log.clear();
        watch(a, t + AiCrossingBase.LOOK_FAR);
        assertTrue(log.isEmpty(), "not looked for again: " + log);
        assertNull(watchOf(a));
        // the sweep lets it go once its time is past (and not a tick before)
        AiCrossingBase.sweep(staff, LEVEL, t + AiCrossingBase.DRY_KEEP);
        assertTrue(level().dryWay.containsKey("red:7"));
        AiCrossingBase.sweep(staff, LEVEL, t + AiCrossingBase.DRY_KEEP + AiCrossingBase.STALE + 1);
        assertFalse(level().dryWay.containsKey("red:7"));
    }

    @Test
    void anotherSquadAtTheSameBankJoinsTheWatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        // a second squad of the red further east, a foe of its own across
        Bot d = new Bot(11, 26.5, 7.5), e = new Bot(12, 28.5, 7.5), f = new Bot(13, 30.5, 7.5);
        for (Bot b : List.of(d, e, f)) b.x += 40;
        time += 100;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        for (Bot b : List.of(d, e, f)) b.x -= 40;
        assertNotSame(AiSquadsBase.squadOf(a), AiSquadsBase.squadOf(d));
        TargetMemory.Contact c = new TargetMemory.Contact(8);
        c.state = TargetMemory.State.VISIBLE;
        c.x = c.lostX = 26.5;
        c.z = c.lostZ = 26.5;
        d.memory.contacts().add(c);
        d.memory.focusId = 8;
        d.mover.path = PathSearch.find(grid, at(26, 0, 7), at(26, 0, 23), 0, 4000, PathSearch.Cost.NONE).cells;
        int watches0 = AiCrossingBase.watches;
        long t2 = tickFor(d, t + 1, AiCrossingBase.LOOK);
        watch(d, t2);
        assertSame(w, watchOf(d), "within JOIN of its near bank: the same watch");
        assertEquals(watches0, AiCrossingBase.watches);
        assertEquals(Set.of(9, 8), w.foes);
        List<Bot> all = new ArrayList<>(AiSquadsBase.squadOf(a).bots);
        assertEquals(sq.size(), all.size());
        // (the first squad's members as when the watch began, then the second's in its squad's order)
        assertEquals(3, w.members.indexOf(AiSquadsBase.squadOf(d).bots.get(0)));
        assertEquals(Set.of(sq.get(0), sq.get(1), sq.get(2), d, e, f), Set.copyOf(w.members));
        assertEquals(AiSquadsBase.squadOf(d).bots, w.members.subList(3, 6));
        for (Bot b : List.of(d, e, f)) assertSame(w, watchOf(b));
        // the other side's watch is not joined
        assertEquals(1, level().watches.size());
    }

    @Test
    void aWatchTooFarOrOfTheOtherSideIsNotJoined() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        // one put in by a report alone (no banks, far 0): never joined
        AiCrossingBase.report(staff, LEVEL, "red", new AiCrossingBase.Report(77, time, 16.5, 11.5, new int[] {9}, List.of()));
        assertEquals(2, level().watches.size());
        assertEquals(0, level().watches.get(1).far);
        // of the blue, the same place
        List<Bot> blue = List.of(new Bot(21, 10.5, 7.5), new Bot(22, 14.5, 7.5), new Bot(23, 18.5, 7.5));
        for (Bot b : blue) b.team = "blue";
        time += 100;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        Bot b = blue.get(0);
        seen(b, 16.5, 26.5);
        wayOver(b);
        watch(b, tickFor(b, time, AiCrossingBase.LOOK));
        assertNotNull(watchOf(b));
        assertNotSame(w, watchOf(b));
        assertEquals("blue", watchOf(b).team);
        assertEquals(3, level().watches.size());
    }

    @Test
    void theScoutsAreTwoRiflemenNotTheBaseNorTheMarksman() {
        List<Bot> sq = new ArrayList<>(List.of(new Bot(1, 10.5, 6.5), new Bot(2, 14.5, 6.5), new Bot(3, 18.5, 6.5), new Bot(4, 12.5, 6.5)));
        sq.get(1).as = AiRole.MARKSMAN;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertEquals(2, w.scouts.size());
        assertFalse(w.scouts.containsKey(sq.get(1)), "the marksman");
        // the first two that may, in the members' order: one each way along the bank (the way's left: +, right: -)
        List<Bot> may = w.members.stream().filter(b -> !b.marksman()).toList();
        double vx = -w.uz;
        long first = w.scouts.get(may.get(0)).get(0), second = w.scouts.get(may.get(1)).get(0);
        double nx = PosLong.blockX(w.near) + 0.5;
        assertTrue((PosLong.blockX(first) + 0.5 - nx) * vx > 0, "the first along +v");
        assertTrue((PosLong.blockX(second) + 0.5 - nx) * vx < 0, "the second along -v");
        assertFalse(w.scouts.containsKey(may.get(2)));
        // SCOUT_STEP apart, 2 back from the water at least
        assertEquals(AiCrossingBase.SCOUT_STEP, Math.abs(PosLong.blockX(first) - PosLong.blockX(w.near)), 1);
        assertTrue(PosLong.blockZ(first) <= PosLong.blockZ(w.near) - 2 + 1);
    }

    @Test
    void theBaseOfFireIsNoScout() {
        List<Bot> sq = new ArrayList<>(List.of(new Bot(1, 10.5, 6.5), new Bot(2, 14.5, 6.5), new Bot(3, 18.5, 6.5), new Bot(4, 12.5, 6.5)));
        sq.get(1).as = AiRole.BASE;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        assertTrue(AiSquadsBase.baseOfFire(sq.get(1)));
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertEquals(2, w.scouts.size());
        assertFalse(w.scouts.containsKey(sq.get(1)));
    }

    @Test
    void aScoutGoesPointByPointAndLooksWhereItGotTo() {
        // a wide river (z 12..23): water 12 across, no place to swim
        grid = river(false, 23).build();
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 30.5);
        a.mover.path = PathSearch.find(grid, at(10, 0, 6), at(16, 0, 27), 0, 6000, PathSearch.Cost.NONE).cells;
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertTrue(w.spots.isEmpty(), "12 across: no swim");
        a = w.scouts.keySet().iterator().next();
        long to = watch(a, t);
        List<Long> pts = w.scouts.get(a);
        assertNotNull(pts);
        assertEquals(pts.get(0), to);
        int n = pts.size();
        // on its way: the same point
        a.mover.goal = to;
        int scouted0 = AiCrossingBase.scouted;
        assertEquals(to, watch(a, t + 1));
        assertEquals(scouted0, AiCrossingBase.scouted);
        // failed there: no look, the next point
        a.mover.failed = true;
        long next = watch(a, t + 2);
        assertEquals(scouted0, AiCrossingBase.scouted, "failed: no look");
        assertEquals(n - 1, pts.size());
        if (n > 1) assertEquals(pts.get(0), next);
        else assertEquals(AiCrossingBase.NONE, next);
    }

    @Test
    void aScoutThatGotThereLooksAndAtItsLastPointIsDone() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        long to = watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        // one point only here (the second is off the ground): there, it looks, and is done
        w.scouts.put(a, new ArrayList<>(List.of(to, at(2, 0, 9))));
        a.mover.goal = to;
        a.mover.arrived = true;
        int scouted0 = AiCrossingBase.scouted;
        assertEquals(at(2, 0, 9), watch(a, t + 1));
        assertEquals(scouted0 + 1, AiCrossingBase.scouted);
        a.mover.goal = at(2, 0, 9);
        assertEquals(AiCrossingBase.NONE, watch(a, t + 2), "its last point: done");
        assertFalse(w.scouts.containsKey(a));
        assertEquals(scouted0 + 2, AiCrossingBase.scouted);
        assertEquals(AiCrossingBase.NONE, watch(a, t + 3));
    }

    @Test
    void aScoutUnderFireFightsAsItWill() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        a = watchOf(a).scouts.keySet().iterator().next();
        assertNotEquals(AiCrossingBase.NONE, watch(a, t));
        a.prone.pin(t);
        assertEquals(AiCrossingBase.NONE, watch(a, t + 1));
        assertFalse(watchOf(a).scouts.containsKey(a));
        for (Bot b : sq) assertSame(watchOf(a), watchOf(b), "still of the watch");
    }

    @Test
    void oneNotAScoutIsInTheWatchButGoesNowhere() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        Bot other = sq.stream().filter(b -> !w.scouts.containsKey(b)).findFirst().orElseThrow();
        assertEquals(AiCrossingBase.NONE, watch(other, t));
        assertSame(w, watchOf(other));
    }

    @Test
    void theWatchKeptReportsAgainEveryLookFarAndTellsTheStaffOnlyOfNews() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        AiCrossingBase.Report first = w.report;
        log.clear();
        watch(a, t + AiCrossingBase.LOOK_FAR - 1);
        assertSame(first, w.report, "fresh: kept");
        watch(a, t + AiCrossingBase.LOOK_FAR);
        assertNotSame(first, w.report);
        assertEquals(t + AiCrossingBase.LOOK_FAR, w.report.tick());
        assertTrue(log.isEmpty(), "no news: the staff not told " + log);
        // a place found since: the report let go, made anew and told
        w.report = null;
        watch(a, t + AiCrossingBase.LOOK_FAR + 1);
        assertEquals(List.of("reported red"), log);
        // twice in a tick: kept once
        long last = w.last;
        watch(sq.get(1), last);
        assertEquals(last, w.last);
    }

    @Test
    void aLongWatchGoesOn() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        watch(a, t + AiCrossingBase.WATCH_MAX);
        assertEquals(t, w.made);
        watch(a, t + AiCrossingBase.WATCH_MAX + 1);
        assertEquals(t + AiCrossingBase.WATCH_MAX + 1, w.made);
        assertSame(w, watchOf(a));
    }

    @Test
    void theDeadAndThoseCrossingLeaveTheWatchAndAFoeForgottenEndsIt() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        // the one left a scout: let go, it is sent nowhere
        a = w.scouts.keySet().iterator().next();
        List<Bot> rest = new ArrayList<>(sq);
        rest.remove(a);
        TargetMemory.Contact c = seen(a, 16.5, 26.5);
        rest.get(0).memory.contacts().clear();
        sq.get(0).memory.contacts().removeIf(k -> k != c);
        rest.get(0).alive = false;
        crossing(rest.get(1));
        watch(a, t + 1);
        assertEquals(List.of(a), w.members);
        assertFalse(w.scouts.containsKey(rest.get(0)));
        assertFalse(w.scouts.containsKey(rest.get(1)));
        // the foe lost KNOWN ago: still known; a tick more, let go
        c.state = TargetMemory.State.LOST;
        c.lostTick = t + 2 - AiCrossingBase.KNOWN;
        watch(a, t + 2);
        assertSame(w, watchOf(a));
        assertEquals(AiCrossingBase.NONE, watch(a, t + 3));
        assertTrue(level().watches.isEmpty());
        for (Bot b : sq) assertNull(watchOf(b));
    }

    @Test
    void aFoeGlimpsedOrKnownByAnyOfItKeepsTheWatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        TargetMemory.Contact c = seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        c.state = TargetMemory.State.GLIMPSED;
        c.lostTick = Long.MIN_VALUE / 2;
        watch(a, t + 1);
        assertNotNull(watchOf(a), "glimpsed: known");
        a.memory.contacts().clear();
        lost(sq.get(2), 9, 16.5, 26.5, t + 2);
        watch(a, t + 2);
        assertNotNull(watchOf(a), "another of it knows it");
    }

    @Test
    void allDeadEndsTheWatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        for (Bot b : sq) crossing(b);
        assertEquals(AiCrossingBase.NONE, watch(a, t + 1));
        assertTrue(level().watches.isEmpty());
    }

    @Test
    void aWatchNoneCameByIsSweptOnceInStaleAndOneOfAReportByItsAge() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        AiCrossingBase.sweep(staff, LEVEL, t);
        watch(a, t);
        AiCrossingBase.report(staff, LEVEL, "red", new AiCrossingBase.Report(77, t, 16.5, 11.5, new int[] {9}, List.of()));
        assertEquals(2, level().watches.size());
        // a crossing none came by since t - 1, one since t; fire a tick too long ago, fire just FIRED ago
        long s = t + AiCrossingBase.STALE;
        AiCrossingDrillBase.Op<Bot> stale = new AiCrossingDrillBase.Op<>("red", new AiCrossingBase.Task(16.5, 11.5, CrossingKind.SWIM, 16.5, 26.5), at(16, 0, 10), at(16, 0, 22), 0, 1, t);
        AiCrossingDrillBase.Op<Bot> fresh = new AiCrossingDrillBase.Op<>("red", new AiCrossingBase.Task(30.5, 11.5, CrossingKind.SWIM, 30.5, 26.5), at(30, 0, 10), at(30, 0, 22), 0, 1, t);
        stale.last = t - 1;
        fresh.last = t;
        level().ops.put("a", stale);
        level().ops.put("b", fresh);
        level().of.put(500, stale);
        level().of.put(501, fresh);
        level().fired.put(502, s - AiCrossingDrillBase.FIRED - 1);
        level().fired.put(503, s - AiCrossingDrillBase.FIRED);
        int why3 = AiCrossingDrillBase.whyNot[3], notOver = AiCrossingDrillBase.notOver;
        // within STALE of the last sweep: nothing
        AiCrossingBase.sweep(staff, LEVEL, s - 1);
        assertEquals(2, level().ops.size());
        assertEquals(2, level().fired.size());
        // a sweep: the crossing none came by STALE + 1 let go (not over, none came by), the other kept; the fire
        // FIRED + 1 ago let go; the watch came by STALE ago: kept
        AiCrossingBase.sweep(staff, LEVEL, s);
        assertEquals(java.util.Map.of("b", fresh), level().ops);
        assertEquals(java.util.Set.of(501), level().of.keySet());
        assertEquals(java.util.Set.of(503), level().fired.keySet());
        assertEquals(why3 + 1, AiCrossingDrillBase.whyNot[3]);
        assertEquals(notOver + 1, AiCrossingDrillBase.notOver);
        assertEquals(2, level().watches.size());
        level().ops.clear();
        level().of.clear();
        log.clear();
        // a second call in the same tick does not touch the watches, nor call the version's parts
        AiCrossingBase.Watch<?> w = level().watches.get(0);
        w.last = t - 1;
        AiCrossingBase.sweep(staff, LEVEL, t + AiCrossingBase.STALE);
        assertEquals(2, level().watches.size());
        assertTrue(log.isEmpty(), log.toString());
        // STALE more: the watch none came by since t - 1 let go, the report FRESH old kept
        AiCrossingBase.sweep(staff, LEVEL, t + 2 * AiCrossingBase.STALE);
        assertEquals(1, level().watches.size());
        assertEquals(77, level().watches.get(0).id);
        assertNull(watchOf(a));
        AiCrossingBase.sweep(staff, LEVEL, t + AiCrossingBase.FRESH);
        assertEquals(1, level().watches.size(), "FRESH old: kept");
        AiCrossingBase.sweep(staff, LEVEL, t + AiCrossingBase.FRESH + AiCrossingBase.STALE);
        assertTrue(level().watches.isEmpty());
    }

    @Test
    void aWatchNeverCameByIsNotSweptForThat() {
        AiCrossingBase.PerLevel l = level();
        AiCrossingBase.Watch<Bot> w = new AiCrossingBase.Watch<>("red", 5, at(1, 0, 1), at(1, 0, 9), 0, 1, 0);
        l.watches.add(w);
        AiCrossingBase.sweep(staff, LEVEL, 5000);
        assertEquals(List.of(w), l.watches, "last unset: none of it came by yet");
        // a report alone with none: let go
        AiCrossingBase.Watch<Bot> r = new AiCrossingBase.Watch<>("red", 6, at(1, 0, 1), 0, 0, 0, 0);
        l.watches.add(r);
        AiCrossingBase.sweep(staff, LEVEL, 5000 + AiCrossingBase.STALE);
        assertEquals(List.of(w), l.watches);
    }

    @Test
    void aReportPutInFindsItsWatchOrMakesOne() {
        AiCrossingBase.Report r = new AiCrossingBase.Report(5, 100, 16.7, 11.2, new int[] {9}, List.of());
        AiCrossingBase.report(staff, LEVEL, "red", r);
        assertEquals(List.of("reported red"), log);
        AiCrossingBase.Watch<?> w = level().watches.get(0);
        assertEquals(at(16, 0, 11), w.near);
        assertEquals(0, w.far);
        assertEquals(100, w.made);
        assertSame(r, w.report);
        AiCrossingBase.Report r2 = new AiCrossingBase.Report(5, 150, 16.7, 11.2, new int[] {9}, List.of());
        AiCrossingBase.report(staff, LEVEL, "red", r2);
        assertEquals(1, level().watches.size());
        assertSame(r2, w.report);
        // another side's of the same id: its own
        AiCrossingBase.report(staff, LEVEL, "blue", r2);
        assertEquals(2, level().watches.size());
        assertEquals(List.of("reported red", "reported red", "reported blue"), log);
        // fresh: FRESH ago at most
        assertEquals(List.of(r2), AiCrossingBase.reports(LEVEL, "red", 150 + AiCrossingBase.FRESH));
        assertEquals(List.of(), AiCrossingBase.reports(LEVEL, "red", 151 + AiCrossingBase.FRESH));
        assertEquals(List.of(), AiCrossingBase.reports(new Object(), "red", 150));
    }

    @Test
    void leaveAndUnwatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        AiCrossingBase.leave(LEVEL, sq.get(1));
        assertNull(watchOf(sq.get(1)));
        List<Bot> left = new ArrayList<>(AiSquadsBase.squadOf(a).bots);
        left.remove(sq.get(1));
        assertEquals(left, w.members);
        AiCrossingBase.leave(LEVEL, sq.get(1));
        AiCrossingBase.unwatchOf(LEVEL, a);
        assertTrue(level().watches.isEmpty());
        assertNull(watchOf(sq.get(2)));
        AiCrossingBase.unwatchOf(LEVEL, a);
    }

    // ------------------------------------------------------------------ the looks across

    private AiCrossingBase.Watch<Bot> across(int near, int far) {
        return new AiCrossingBase.Watch<>("red", 1, at(16, 0, near), at(16, 0, far), 0, 1, 0);
    }

    @Test
    void waterNarrowEnoughIsAPlaceToSwim() {
        // 9 of water (z 12..20): banks 11 and 21, 10 apart: NARROW + SLANT + 1 at most
        grid = river(false, 20).build();
        AiCrossingBase.Watch<Bot> w = across(11, 21);
        AiCrossingBase.look(w, staff, grid, at(16, 0, 11), 0);
        assertEquals(1, w.spots.size());
        assertEquals(CrossingKind.SWIM, w.spots.get(0).kind());
        assertEquals(16.5, w.spots.get(0).z(), 1e-9);
        // 10 of water: none
        grid = river(false, 21).build();
        AiCrossingBase.Watch<Bot> v = across(11, 22);
        AiCrossingBase.look(v, staff, grid, at(16, 0, 11), 0);
        assertTrue(v.spots.isEmpty());
    }

    @Test
    void aPlaceFoundAgainIsNotAddedAndOneFoundLetsTheReportGo() {
        AiCrossingBase.Watch<Bot> w = across(11, 20);
        w.report = new AiCrossingBase.Report(1, 0, 0, 0, new int[0], List.of());
        int found0 = AiCrossingBase.found;
        AiCrossingBase.look(w, staff, grid, at(16, 0, 11), 0);
        assertEquals(1, w.spots.size());
        assertNull(w.report);
        assertEquals(found0 + 1, AiCrossingBase.found);
        w.report = new AiCrossingBase.Report(1, 0, 0, 0, new int[0], List.of());
        AiCrossingBase.look(w, staff, grid, at(17, 0, 11), 0);
        assertEquals(1, w.spots.size(), "less than 4 from the one found");
        assertNotNull(w.report);
        AiCrossingBase.look(w, staff, grid, at(22, 0, 11), 0);
        assertEquals(2, w.spots.size(), "6 along: another");
    }

    @Test
    void aBridgeOverAWideRiverIsAPlaceToCross() {
        // 12 of water (z 12..23), a bridge one wide at x 16 (dry at y -1); looked from x 12, the band's first look is on it (BAND
        // to the -v side): the fan's lines to the side are off it before the water, all of them 12 or more across (from x 20,
        // a line slant to it would swim three and get onto it: a narrow place to swim)
        Grid g = river(false, 23);
        for (int z = 12; z <= 23; z++) g.set(16, -1, z, AiEntryBaseTest.STONE);
        grid = g.build();
        AiCrossingBase.Watch<Bot> w = across(11, 24);
        AiCrossingBase.look(w, staff, grid, at(12, 0, 11), 0);
        assertEquals(1, w.spots.size(), log.toString());
        AiCrossingBase.Spot s = w.spots.get(0);
        assertEquals(CrossingKind.BRIDGE, s.kind());
        // across from where it looked, half the river and 3 on
        assertEquals(16.5, s.x(), 1e-9);
        assertEquals(11.5 + 13 / 2.0 + 3, s.z(), 1e-9);
        assertEquals(1, log.stream().filter(l -> l.startsWith("find ")).count());
    }

    @Test
    void aFordOverAWideRiverIsAPlaceToCrossWet() {
        // 12 of water, a ford one wide at x 16 (the bed at y -2: wading)
        Grid g = river(false, 23);
        for (int z = 12; z <= 23; z++) for (int y = -3; y <= -2; y++) g.set(16, y, z, AiEntryBaseTest.STONE);
        grid = g.build();
        AiCrossingBase.Watch<Bot> w = across(11, 24);
        AiCrossingBase.look(w, staff, grid, at(12, 0, 11), 0);
        assertEquals(1, w.spots.size());
        assertEquals(CrossingKind.FORD, w.spots.get(0).kind());
    }

    /** a look from x 12 with this answer to the dry way: whether it found a bridge (beside the bridge, further along the band,
     * a line slant to it swims three and gets onto it: a place to swim, not asked here) */
    private boolean bridgeWith(long[] cells, boolean reached) {
        AiCrossingBase.Watch<Bot> w = across(11, 24);
        way = new PathSearch.Result(cells, reached, 0, 0, new long[0], new long[0], new int[0], 0);
        AiCrossingBase.look(w, staff, grid, at(12, 0, 11), 0);
        return w.spots.stream().anyMatch(s -> s.kind() == CrossingKind.BRIDGE);
    }

    @Test
    void aDryWayThatDoesNotGetOverOrIsTooLongIsNoPlace() {
        Grid g = river(false, 23);
        for (int z = 12; z <= 23; z++) g.set(16, -1, z, AiEntryBaseTest.STONE);
        grid = g.build();
        assertFalse(bridgeWith(new long[] {at(16, 0, 8), at(16, 0, 30)}, false), "not reached");
        // reached but ending short of the far bank (width along the way over at most)
        assertFalse(bridgeWith(new long[] {at(16, 0, 8), at(16, 0, 24)}, true));
        assertTrue(bridgeWith(new long[] {at(16, 0, 8), at(16, 0, 25)}, true), "just over");
        // too long: more than twice (width + 10)
        long[] cells = new long[(13 + 10) * 2 + 1];
        java.util.Arrays.fill(cells, at(16, 0, 8));
        cells[cells.length - 1] = at(16, 0, 30);
        assertFalse(bridgeWith(cells, true));
        cells = java.util.Arrays.copyOf(cells, cells.length - 1);
        cells[cells.length - 1] = at(16, 0, 30);
        assertTrue(bridgeWith(cells, true));
        // no way at all: no cells
        assertFalse(bridgeWith(new long[0], true));
    }

    @Test
    void noRiverBesideIsNoBridge() {
        // dry all along: no water to the sides either, so no place, and no way searched
        grid = new Grid(2).build();
        AiCrossingBase.Watch<Bot> w = across(11, 24);
        AiCrossingBase.look(w, staff, grid, at(16, 0, 11), 0);
        assertTrue(w.spots.isEmpty());
        assertTrue(log.isEmpty(), log.toString());
    }

    @Test
    void theLookGoesAlongABandTillAPlaceIsFound() {
        // the river narrow only at x 10..12 (z 12..19), wide (z 12..23) elsewhere
        Grid g = river(false, 23);
        for (int x = 10; x <= 12; x++) for (int z = 20; z <= 23; z++) for (int y = -3; y <= -1; y++) g.set(x, y, z, AiEntryBaseTest.STONE);
        grid = g.build();
        AiCrossingBase.Watch<Bot> w = across(11, 24);
        int scouted0 = AiCrossingBase.scouted;
        // from x 15: the band reaches 11 (BAND 4 to the -v side, v = (-1, 0): x + 4)... and 19: either way, one look
        AiCrossingBase.look(w, staff, grid, at(15, 0, 11), 0);
        assertEquals(scouted0 + 1, AiCrossingBase.scouted);
        assertEquals(1, w.spots.size(), "found from the band's end near x 11");
        assertEquals(CrossingKind.SWIM, w.spots.get(0).kind());
        assertTrue(w.spots.get(0).x() < 14, String.valueOf(w.spots.get(0)));
    }

    // ------------------------------------------------------------------ for the mutants (n15-mut/run.py)

    @Test
    void theWatchIsKeptOnceATick() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        Bot c = w.members.get(0) != a ? w.members.get(0) : w.members.get(1);
        crossing(c);
        for (Bot b : sq) if (b != c) watch(b, t);
        assertTrue(w.members.contains(c), "kept already this tick: none looked at again");
        watch(a, t + 1);
        assertFalse(w.members.contains(c));
    }

    @Test
    void aScoutThatGotElsewhereIsStillOnItsWay() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        Bot s = w.scouts.keySet().iterator().next();
        long to = watch(s, t);
        s.mover.goal = at(1, 0, 1);
        s.mover.arrived = true;
        int scouted0 = AiCrossingBase.scouted, n = w.scouts.get(s).size();
        assertEquals(to, watch(s, t + 1));
        assertEquals(scouted0, AiCrossingBase.scouted);
        assertEquals(n, w.scouts.get(s).size());
    }

    @Test
    void aFoeInSightIsWhereItIsNotWhereItWasLost() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        TargetMemory.Contact c = seen(a, 16.5, 26.5);
        // lost this side long ago
        c.lostX = 10.5;
        c.lostZ = 2.5;
        wayOver(a);
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        assertNotNull(watchOf(a));
    }

    @Test
    void aWayOverNotTowardTheFoeOrToAFoeNotAcrossIsNoWatch() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        // the foe across to the east, its way over to the west (x 2): its end no nearer it than a is
        seen(a, 30.5, 26.5);
        long[] west = PathSearch.find(grid, at(10, 0, 6), at(2, 0, 23), 0, 4000, PathSearch.Cost.NONE).cells;
        a.mover.path = west;
        assertNotNull(AiCrossingBase.banks(grid, west));
        assertEquals(AiCrossingBase.NONE, watch(a, t));
        assertNull(watchOf(a));
        // the same way on to x 30 at the far side, toward a foe this side (x 30, z 10): the near bank nearer it than the far
        a.memory.contacts().clear();
        seen(a, 30.5, 10.5);
        a.mover.path = java.util.Arrays.copyOf(west, west.length + 1);
        a.mover.path[west.length] = at(30, 0, 23);
        assertEquals(AiCrossingBase.NONE, watch(a, t + AiCrossingBase.LOOK));
        assertNull(watchOf(a));
    }

    @Test
    void aWatchOfAReportAloneIsNotJoined() {
        AiCrossingBase.report(staff, LEVEL, "red", new AiCrossingBase.Report(77, time, 16.5, 11.5, new int[] {9}, List.of()));
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        assertEquals(2, level().watches.size());
        assertSame(level().watches.get(1), watchOf(a));
    }

    @Test
    void theDeadThoseCrossingAndThoseOfAnotherWatchJoinNot() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        List<Bot> first = new ArrayList<>(w.members);
        Bot d = new Bot(11, 66.5, 7.5), e = new Bot(12, 68.5, 7.5), f = new Bot(13, 70.5, 7.5), g = new Bot(14, 72.5, 7.5);
        time += 100;
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        for (Bot b : List.of(d, e, f, g)) b.x -= 40;
        assertEquals(4, AiSquadsBase.squadOf(d).bots.size());
        e.alive = false;
        crossing(f);
        AiCrossingBase.Watch<Bot> other = new AiCrossingBase.Watch<>("red", 99, at(1, 0, 1), at(1, 0, 9), 0, 1, 0);
        level().watching.put(g.body.id(), other);
        TargetMemory.Contact c = new TargetMemory.Contact(8);
        c.state = TargetMemory.State.VISIBLE;
        c.x = c.lostX = 26.5;
        c.z = c.lostZ = 26.5;
        d.memory.contacts().add(c);
        d.memory.focusId = 8;
        d.mover.path = PathSearch.find(grid, at(26, 0, 7), at(26, 0, 23), 0, 4000, PathSearch.Cost.NONE).cells;
        watch(d, tickFor(d, t + 1, AiCrossingBase.LOOK));
        assertSame(w, watchOf(d));
        List<Bot> all = new ArrayList<>(first);
        all.add(d);
        assertEquals(all, w.members);
        assertSame(other, level().watching.get(g.body.id()));
        assertNull(watchOf(e));
        assertNull(watchOf(f));
    }

    @Test
    void thoseCrossingAreNoneOfANewWatchAndNoneLeftIsNone() {
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        seen(a, 16.5, 26.5);
        wayOver(a);
        crossing(sq.get(2));
        long t = tickFor(a, time, AiCrossingBase.LOOK);
        watch(a, t);
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertNotNull(w);
        assertFalse(w.members.contains(sq.get(2)));
        assertNull(watchOf(sq.get(2)));
        forget();
        List<Bot> sq2 = squad();
        Bot b = sq2.get(0);
        for (Bot x : sq2) crossing(x);
        seen(b, 16.5, 26.5);
        wayOver(b);
        int watches0 = AiCrossingBase.watches, scouted0 = AiCrossingBase.scouted;
        assertEquals(AiCrossingBase.NONE, watch(b, t));
        assertTrue(level().watches.isEmpty());
        assertEquals(watches0, AiCrossingBase.watches, "none to watch: none begun");
        assertEquals(scouted0, AiCrossingBase.scouted);
    }

    @Test
    void aScoutsPointsAreEveryScoutStepAlongTheBankAndBackOutOfTheWater() {
        // a wider ground (x 0..63); a row of water two back from the near bank (z 9): back 2 is wet, back 3 dry
        Grid g = river(false, 19, 4);
        for (int x = 0; x < 64; x++) for (int y = -3; y <= -1; y++) g.set(x, y, 9, WATER);
        grid = g.build();
        List<Bot> sq = List.of(new Bot(1, 32.5, 6.5), new Bot(2, 36.5, 6.5), new Bot(3, 28.5, 6.5));
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        Bot a = sq.get(0);
        seen(a, 32.5, 26.5);
        a.mover.path = PathSearch.find(grid, at(32, 0, 6), at(32, 0, 23), 0, 8000, PathSearch.Cost.NONE).cells;
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertNotNull(w);
        assertEquals(at(32, 0, 11), w.near);
        assertEquals(at(32, 0, 20), w.far);
        // v = (-1, 0): the first scout west, the second east, SCOUT_POINTS each
        assertEquals(Set.of(List.of(at(20, 0, 8), at(8, 0, 8)), List.of(at(44, 0, 8), at(56, 0, 8))), Set.copyOf(w.scouts.values()));
    }

    @Test
    void aScoutWithNoPointIsNoScout() {
        // ground 16 across: the points SCOUT_STEP along are off it
        grid = river(false, 14, 1).build();
        List<Bot> sq = List.of(new Bot(1, 8.5, 6.5), new Bot(2, 6.5, 6.5), new Bot(3, 10.5, 6.5));
        AiSquadsBase.make(squads, LEVEL, world, registry.bots.values());
        Bot a = sq.get(0);
        seen(a, 8.5, 15.5);
        a.mover.path = PathSearch.find(grid, at(8, 0, 6), at(8, 0, 15), 0, 4000, PathSearch.Cost.NONE).cells;
        watch(a, tickFor(a, time, AiCrossingBase.LOOK));
        AiCrossingBase.Watch<Bot> w = watchOf(a);
        assertNotNull(w);
        assertTrue(w.scouts.isEmpty(), String.valueOf(w.scouts));
    }

    @Test
    void theBandsLastLookToo() {
        // wide (z 12..23) but at x 9..10, 9 across (z 12..20): straight across there only, a slant look measures it wider
        Grid g = river(false, 23);
        for (int x = 9; x <= 10; x++) for (int z = 21; z <= 23; z++) for (int y = -3; y <= -1; y++) g.set(x, y, z, AiEntryBaseTest.STONE);
        grid = g.build();
        AiCrossingBase.Watch<Bot> w = across(11, 24);
        // from x 14 the band's last look (+BAND, x 10) is the one at it
        AiCrossingBase.look(w, staff, grid, at(14, 0, 11), 0);
        assertEquals(List.of(new AiCrossingBase.Spot(10.5, 16.5, CrossingKind.SWIM)), w.spots);
    }

    @Test
    void theDryWayIsSearchedFromBehindTheBankToPastTheRiver() {
        Grid g = river(false, 23);
        for (int z = 12; z <= 23; z++) g.set(16, -1, z, AiEntryBaseTest.STONE);
        grid = g.build();
        AiCrossingBase.look(across(11, 24), staff, grid, at(12, 0, 11), 0);
        assertEquals(List.of("find " + PosLong.shortString(at(16, 0, 8)) + " " + PosLong.shortString(at(16, 0, 31)) + " " + AiCrossingBase.DRY_NODES),
                log.stream().filter(l -> l.startsWith("find ")).toList());
        // past the river off the ground: none searched
        log.clear();
        AiCrossingBase.look(across(11, 30), staff, grid, at(12, 0, 11), 0);
        assertTrue(log.stream().noneMatch(l -> l.startsWith("find ")), log.toString());
    }

    @Test
    void noWaterStraightAcrossOnlyIsADryWayLookedFor() {
        // deep at x 0..14, a wade from x 15 on: the looks from x 14 to the side (east) see no water to swim, straight across swims
        Grid g = river(false, 23);
        for (int x = 15; x < 32; x++) for (int z = 12; z <= 23; z++) for (int y = -3; y <= -2; y++) g.set(x, y, z, AiEntryBaseTest.STONE);
        grid = g.build();
        AiCrossingBase.Watch<Bot> w = across(11, 24);
        AiCrossingBase.look(w, staff, grid, at(10, 0, 11), 0);
        assertTrue(w.spots.stream().noneMatch(s -> s.kind() != CrossingKind.SWIM), String.valueOf(w.spots));
        assertTrue(log.stream().noneMatch(l -> l.startsWith("find ")), log.toString());
    }

    @Test
    void threeToSwimOnAPathIsARiverAndTwoStretchesOfTwoAreNot() {
        Grid three = river(false, 14).build();
        PathSearch.Result r = PathSearch.find(three, at(16, 0, 8), at(16, 0, 18), 0, 4000, PathSearch.Cost.NONE);
        long[] b = AiCrossingBase.banks(three, r.cells);
        assertNotNull(b);
        assertEquals(15, PosLong.blockZ(b[1]));
        // two of water, a dry cell, two more: no river on the line
        Grid g = river(false, 13);
        for (int x = 0; x < 32; x++) for (int y = -3; y <= -1; y++) for (int z = 15; z <= 16; z++) g.set(x, y, z, WATER);
        Grid two = g.build();
        assertNull(AiCrossingBase.line(two, new Vec3d(16.5, 0, 6.5), new Vec3d(16.5, 0, 26.5)));
    }

    @Test
    void aLineFromHighUpFindsTheGroundTwoDownAndKeepsToIt() {
        Grid g = river(false).build();
        long[] b = AiCrossingBase.line(g, new Vec3d(16.5, 4, 6.5), new Vec3d(16.5, 4, 26.5));
        assertNotNull(b);
        assertEquals(at(16, 0, 11), b[0]);
        assertEquals(at(16, 0, 20), b[1]);
    }

    @Test
    void banksOneAboveTheOtherAreNoWayAcross() {
        // a way (as given) out of the water back to its own column, higher up, the foe up there: no way across to watch
        List<Bot> sq = squad();
        Bot a = sq.get(0);
        a.z = 2.5;
        TargetMemory.Contact c = seen(a, 10.5, 10.5);
        c.y = c.lostY = 5;
        a.mover.path = new long[] {at(10, 0, 10), at(10, -1, 13), at(10, -1, 14), at(10, -1, 15), at(10, 4, 10)};
        assertArrayEquals(new long[] {at(10, 0, 10), at(10, 4, 10)}, AiCrossingBase.banks(grid, a.mover.path));
        assertEquals(AiCrossingBase.NONE, watch(a, tickFor(a, time, AiCrossingBase.LOOK)));
        assertNull(watchOf(a));
        assertTrue(level().watches.isEmpty());
    }

    @Test
    void aSlantLineCountsACellItStepsInTwiceOnce() {
        // water two rows deep (z 12..13); a line at 45° steps twice in the cell at z 12 (x 22): two to swim, no river
        Grid g = river(false, 13).build();
        assertNull(AiCrossingBase.line(g, new Vec3d(16.5, 0, 6.5), new Vec3d(30.5, 0, 20.5)));
    }
}

