package acup.gunfeel.ai;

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
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.ai.AiEntryBaseTest.Grid;
import acup.gunfeel.host.Body;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

// A building searched room after room for a target lost in it (AiClearingBase, N14), on hand-made ground: the sweep
// made and made again, the cells looked at, the room taken next, the going in through a doorway, the cells given to
// the search as before, a fault put aside.
class AiClearingBaseTest {
    private static final Object LEVEL = new Object();

    /** two rooms under one roof: west x 5..9, east x 11..15, z 5..9; a doorway between at (10, 7), one out of the west at (7, 10) */
    static Grid two() {
        Grid g = new Grid(2);
        AiEntryBaseTest.box(g, 4, 4, 16, 10);
        for (int z = 4; z <= 10; z++) for (int y = 0; y < 3; y++) g.set(10, y, z, AiEntryBaseTest.STONE);
        AiEntryBaseTest.hole(g, 10, 7);
        AiEntryBaseTest.hole(g, 7, 10);
        return g;
    }

    /** the same, the east with its own way out south as well, at (13, 10) */
    static Grid both() {
        Grid g = two();
        AiEntryBaseTest.hole(g, 13, 10);
        return g;
    }

    static long at(int x, int z) {
        return PosLong.block(x, 0, z);
    }

    private Grid grid = two().build();
    private boolean entryOn = true;
    private @Nullable RuntimeException voxelFault;
    /** set: the building the staff gives at any cell, instead of the grid's */
    private AiRooms.@Nullable Plan placed;
    /** what the staff was asked to do and asked about, in order */
    private final List<String> log = new ArrayList<>();
    private final Set<Bot> inSearch = new HashSet<>();

    private final AiClearingBase.Staff<Bot, Vec3d> staff = new AiClearingBase.Staff<>() {
        @Override
        public CellSource map(Object level) {
            assertSame(LEVEL, level);
            return grid;
        }

        @Override
        public VoxelRay.Source voxels(Object level) {
            assertSame(LEVEL, level);
            if (voxelFault != null) throw voxelFault;
            return grid::voxel;
        }

        @Override public AiGrenadesBase.Vectors<Vec3d> vectors() { return AiGrenadesBaseTest.VECTORS; }
        @Override public boolean entryOn() { return entryOn; }

        @Override
        public boolean inSearch(Bot b) {
            log.add("inSearch " + b.body.id());
            return inSearch.contains(b);
        }

        @Override
        public AiRooms.@Nullable Plan place(CellSource map, long cell) {
            assertSame(grid, map);
            log.add("place " + PosLong.blockX(cell) + " " + PosLong.blockZ(cell));
            return placed != null ? placed : AiRooms.of(map, cell);
        }

        @Override
        public void go(Bot b, long cell, double radius) {
            log.add("go " + b.body.id() + " " + PosLong.blockX(cell) + " " + PosLong.blockZ(cell) + " " + radius);
            b.mover.goal = cell;
            b.mover.arrived = b.mover.failed = false;
        }

        @Override
        public void stack(Bot b, long until) {
            log.add("stack " + b.body.id() + " " + until);
        }
    };

    /** a body's place, eye, view, team; alive */
    private static final class Who {
        double x, y, z;
        double[] eye = new double[3], view = {0, 0, 1};
        String team = "red";
        boolean alive = true;
    }

    private static Body body(int id, Who w) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "id" -> id;
            case "x" -> w.x;
            case "y" -> w.y;
            case "z" -> w.z;
            case "team" -> w.team;
            case "alive" -> w.alive;
            case "removed" -> false;
            case "eye" -> {
                System.arraycopy(w.eye, 0, (double[]) a[0], 0, 3);
                yield null;
            }
            case "view" -> {
                assertEquals(1F, (Float) a[0]);
                System.arraycopy(w.view, 0, (double[]) a[1], 0, 3);
                yield null;
            }
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> "body " + id;
            default -> throw new AssertionError(m.getName());
        });
    }

    /** a mover with its goal, whether there and whether failed set by the test and the staff */
    private static final class Move extends AiMoverBase {
        long goal = Long.MIN_VALUE;
        boolean arrived, failed;

        Move(Body body) {
            super(body);
        }

        @Override public long goal() { return goal; }
        @Override public boolean goalIs(long cell) { return goal == cell; }
        @Override public boolean arrived() { return arrived; }
        @Override public boolean failed() { return failed; }
        @Override public void goTo(long cell, double radius, double speed, double ox, double oz) { throw new AssertionError(); }
        @Override public void stop() { throw new AssertionError(); }
    }

    private static final class Bot extends AiBotBase {
        final Who who;
        final Move mover;
        int fallen = -1;

        Bot(Body body, Who who) {
            super(body, SensesTest.P);
            this.who = who;
            mover = new Move(body);
        }

        @Override public @Nullable Object serverLevel() { return LEVEL; }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiRole role() { throw new AssertionError(); }
        @Override public boolean soldier() { throw new AssertionError(); }
        @Override public boolean onTheMove() { throw new AssertionError(); }
        @Override public boolean inCover() { throw new AssertionError(); }
        @Override public boolean searching() { throw new AssertionError("searching() leaves out wayUpStuck: not the sweep's question"); }
        @Override public boolean fightsFallen(int target) { return fallen == target; }
        @Override public boolean fallingBack() { throw new AssertionError(); }
        @Override public boolean marksman() { throw new AssertionError(); }
        @Override public boolean perched() { throw new AssertionError(); }
        @Override public boolean atPerch() { throw new AssertionError(); }
        @Override public boolean grenadier() { throw new AssertionError(); }
        @Override public acup.gunfeel.host.WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { return mover; }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    /** a soldier after target 9 (its focus), in SEARCH, at x z, its eyes 1.6 up looking along vx vz */
    private Bot bot(int id, double x, double z, double vx, double vz) {
        Who w = new Who();
        Bot b = new Bot(body(id, w), w);
        b.memory.focusId = 9;
        inSearch.add(b);
        put(b, x, z, vx, vz);
        return b;
    }

    private static void put(Bot b, double x, double z, double vx, double vz) {
        b.who.x = x;
        b.who.z = z;
        b.who.eye = new double[] {x, 1.6, z};
        b.who.view = new double[] {vx, 0, vz};
    }

    private static TargetMemory.Contact lost(int x, int z, long tick) {
        TargetMemory.Contact c = new TargetMemory.Contact(9);
        c.x = c.lostX = x + 0.5;
        c.y = c.lostY = 0;
        c.z = c.lostZ = z + 0.5;
        c.lostTick = tick;
        return c;
    }

    private final int sweeps0 = AiClearingBase.sweeps, checks0 = AiClearingBase.checks, stacks0 = AiClearingBase.stacks, faults0 = AiRooms.faults;

    @AfterEach
    void forget() {
        AiClearingBase.forget(LEVEL);
        AiClearingBase.stack = true;
    }

    private long step(Bot b, TargetMemory.Contact c, LongOpenHashSet cleared, long tick) {
        return AiClearingBase.step(staff, b, LEVEL, c, cleared, tick);
    }

    private long step(Bot b, TargetMemory.Contact c, long tick) {
        return step(b, c, new LongOpenHashSet(), tick);
    }

    /** the log without the questions */
    private List<String> doings() {
        return log.stream().filter(l -> !l.startsWith("inSearch")).toList();
    }

    private AiClearingBase.Sweep<Bot, Vec3d> sweep(Bot b) {
        Map<Long, AiClearingBase.Sweep<Bot, Vec3d>> all = AiClearingBase.sweepsOf(LEVEL);
        assertNotNull(all);
        AiClearingBase.Sweep<Bot, Vec3d> s = all.get(AiClearingBase.key(b, 9));
        assertNotNull(s);
        return s;
    }

    private static Set<Long> unseen(AiClearingBase.Sweep<?, ?> s, int room) {
        Set<Long> out = new HashSet<>();
        for (int i = 0; i < s.left[room]; i++) out.add(s.cells[room][i]);
        return out;
    }

    /** every cell of the room seen */
    private static void clear(AiClearingBase.Sweep<?, ?> s, int room) {
        while (s.left[room] > 0) AiClearingBase.drop(s, room, 0);
    }

    @Test
    void noBuildingNoneAndReadAgainOnlyLaterWhereItWasLostAnew() {
        Bot me = bot(1, 20.5, 20.5, 0, 1);
        TargetMemory.Contact c = lost(20, 20, 10);
        assertEquals(AiClearingBase.NONE, step(me, c, 50));
        assertEquals(List.of("place 20 20"), log);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        assertNull(s.plan);
        assertEquals(50, s.made);
        assertEquals(50 + AiClearingBase.AGAIN, s.nextPlan);
        assertEquals(at(20, 20), s.lost);
        assertEquals(sweeps0, AiClearingBase.sweeps);
        assertTrue(AiClearingBase.over(me, LEVEL, c));
        // the same place, later: nothing read
        log.clear();
        assertEquals(AiClearingBase.NONE, step(me, c, 50 + AiClearingBase.AGAIN));
        assertEquals(List.of(), log);
        // lost elsewhere: read again only from nextPlan on
        c.lostX = 21.5;
        assertEquals(AiClearingBase.NONE, step(me, c, 50 + AiClearingBase.AGAIN - 1));
        assertEquals(List.of(), log);
        assertEquals(AiClearingBase.NONE, step(me, c, 50 + AiClearingBase.AGAIN));
        assertEquals(List.of("place 21 20"), log);
        assertNotSame(s, sweep(me));
    }

    @Test
    void movingItIsLookedForUpToThreeCellsOnTheWayItWent() {
        Bot me = bot(1, 7.5, 16.5, 0, -1);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 14, 10);
        c.vz = -ExitSpots.MOVING;
        // 14 out in the open, and 13, 12, 11 on its way: three steps at most, none
        assertEquals(AiClearingBase.NONE, step(me, c, 50));
        assertEquals(List.of("place 7 14", "place 7 13", "place 7 12", "place 7 11"), log);
        assertNull(sweep(me).plan);
        // a step further in: the third (7, 10, the doorway under the roof) finds it
        AiClearingBase.forget(LEVEL);
        log.clear();
        c = lost(7, 13, 10);
        c.vz = -ExitSpots.MOVING;
        step(me, c, 50);
        assertEquals(List.of("place 7 13", "place 7 12", "place 7 11", "place 7 10"), log.subList(0, 4));
        assertNotNull(sweep(me).plan);
        // slower than MOVING: only where it was lost
        AiClearingBase.forget(LEVEL);
        log.clear();
        c.vz = -ExitSpots.MOVING * 0.99;
        step(me, c, 50);
        assertEquals(List.of("place 7 13"), log);
        assertNull(sweep(me).plan);
        // lost inside: there, no step on
        AiClearingBase.forget(LEVEL);
        log.clear();
        c = lost(7, 8, 10);
        c.vz = -1;
        assertNotEquals(AiClearingBase.NONE, step(me, c, 50));
        assertEquals("place 7 8", log.get(0));
        assertEquals(1, log.stream().filter(l -> l.startsWith("place")).count());
        assertEquals(sweeps0 + 2, AiClearingBase.sweeps);
    }

    @Test
    void madeAgainWhenSeenSinceOrTooOld() {
        Bot me = bot(1, 7.5, 14.5, 0, 1);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        assertNotNull(s.plan);
        step(me, c, 50 + AiClearingBase.SWEEP_MAX);
        assertSame(s, sweep(me));
        step(me, c, 51 + AiClearingBase.SWEEP_MAX);
        assertNotSame(s, sweep(me));
        s = sweep(me);
        // seen again, lost after the sweep was made
        c.lostTick = s.made;
        step(me, c, s.made + 1);
        assertSame(s, sweep(me));
        c.lostTick = s.made + 1;
        step(me, c, s.made + 2);
        assertNotSame(s, sweep(me));
        assertFalse(AiClearingBase.over(me, LEVEL, lost(7, 7, sweep(me).made + 1)));
    }

    @Test
    void moreThanSixtyFourSweepsLetTheOldGo() {
        Bot me = bot(1, 7.5, 14.5, 0, 1);
        entryOn = false;
        Map<Long, AiClearingBase.Sweep<Bot, Vec3d>> all = AiClearingBase.sweepsMade(LEVEL);
        long tick = 10 + AiClearingBase.SWEEP_MAX + 1;
        for (int i = 0; i < 64; i++) {
            AiClearingBase.Sweep<Bot, Vec3d> o = new AiClearingBase.Sweep<>();
            o.made = i == 0 ? 11 : 10;
            all.put(1000L + i, o);
        }
        // 64: none let go
        step(me, lost(7, 7, 0), tick);
        assertEquals(65, all.size());
        // more than 64: those made more than SWEEP_MAX ago (all but the one made at 11) go
        TargetMemory.Contact other = lost(7, 7, 0);
        Bot two = bot(2, 7.5, 14.5, 0, 1);
        two.memory.focusId = 8;
        TargetMemory.Contact c8 = new TargetMemory.Contact(8);
        c8.lostX = other.lostX;
        c8.lostZ = other.lostZ;
        step(two, c8, tick);
        assertEquals(Set.of(1000L, AiClearingBase.key(me, 9), AiClearingBase.key(two, 8)), all.keySet());
    }

    @Test
    void aFaultPutsTheSweepAsideAndTheSoldierSearchesAsBefore() {
        Bot me = bot(1, 7.5, 7.5, 0, 1);
        voxelFault = new IllegalStateException("test");
        TargetMemory.Contact c = lost(7, 7, 10);
        assertEquals(AiClearingBase.NONE, step(me, c, 50));
        assertEquals(faults0 + 1, AiRooms.faults);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        assertNull(s.plan);
        assertEquals(50, s.made);
        assertEquals(50 + AiClearingBase.AGAIN, s.nextPlan);
        assertEquals(at(7, 7), s.lost);
        // put aside: not read again, no fault again
        voxelFault = null;
        log.clear();
        assertEquals(AiClearingBase.NONE, step(me, c, 60));
        assertEquals(List.of(), log);
        assertEquals(faults0 + 1, AiRooms.faults);
    }

    @Test
    void itGoesForTheNearestCellNoOneHasSeenAndKeepsIt() {
        // in the doorway's mouth outside, looking away: nothing seen
        Bot me = bot(1, 7.5, 12.5, 0, 1);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        long goal = step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int west = s.plan.room(at(7, 7));
        assertEquals(west, (int) s.rooms.get(me));
        assertEquals(at(7, 9), goal);
        assertEquals(goal, (long) s.goals.get(me));
        // nearer to another now: the one it goes to kept while no one has seen it
        put(me, 5.5, 12.5, 0, 1);
        assertEquals(goal, step(me, c, 51));
        // reached: seen; the next nearest
        me.mover.goal = goal;
        me.mover.arrived = true;
        long next = step(me, c, 52);
        assertFalse(unseen(s, west).contains(goal));
        assertEquals(at(5, 9), next);
        // failed to reach it: seen as well
        me.mover.goal = next;
        me.mover.arrived = false;
        me.mover.failed = true;
        long third = step(me, c, 53);
        assertFalse(unseen(s, west).contains(next));
        assertNotEquals(next, third);
        // at its goal, but the goal is not its own: nothing
        me.mover.goal = at(1, 1);
        int left = s.left[west];
        step(me, c, 54);
        assertEquals(left, s.left[west]);
    }

    @Test
    void upOrDownCountsFourTimesOver() {
        Bot me = bot(1, 7.5, 7.5, 0, 1);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int west = s.plan.room(at(7, 7));
        // two cells left: one a block up right there (1 x 4), one a block aside on its floor (1); its eyes under the
        // ground, so it sees neither
        long up = PosLong.block(7, 1, 7), aside = PosLong.block(8, 0, 7);
        s.cells[west] = new long[] {up, aside};
        s.left[west] = 2;
        s.goals.remove(me);
        me.who.eye = new double[] {7.5, -50, 7.5};
        assertEquals(aside, step(me, c, 51));
        // level with it: a tie, the first wins
        s.goals.remove(me);
        s.cells[west] = new long[] {PosLong.block(6, 0, 7), aside};
        assertEquals(PosLong.block(6, 0, 7), step(me, c, 52));
    }

    @Test
    void itLooksAtSixteenCellsAThoughtInItsFieldOfViewInPlainSight() {
        Bot me = bot(1, 7.5, 7.5, 1, 0);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int west = s.plan.room(at(7, 7)), east = s.plan.room(at(13, 7));
        assertEquals(25, s.cells[west].length);
        assertTrue(s.entered[west]);
        assertFalse(s.entered[east]);
        assertEquals(AiClearingBase.RAYS, s.at[west]);
        Set<Long> seen = new HashSet<>();
        for (long cell : s.cells[west]) seen.add(cell);
        seen.removeAll(unseen(s, west));
        assertFalse(seen.isEmpty());
        double cone = Math.cos(Math.toRadians(SensesTest.P.fov() / 2));
        for (long cell : seen) {
            double dx = PosLong.blockX(cell) + 0.5 - 7.5, dy = 1.0 - 1.6, dz = PosLong.blockZ(cell) + 0.5 - 7.5, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            assertTrue(d <= AiClearingBase.NEXT || dx / d >= cone, "seen " + PosLong.blockX(cell) + " " + PosLong.blockZ(cell));
        }
        // the cells behind it beyond NEXT are never seen looking east
        for (int t = 51; t < 70; t++) step(me, c, t);
        for (long cell : unseen(s, west)) {
            double dx = PosLong.blockX(cell) + 0.5 - 7.5, dy = 1.0 - 1.6, dz = PosLong.blockZ(cell) + 0.5 - 7.5, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            assertTrue(d > AiClearingBase.NEXT && dx / d < cone, "unseen " + PosLong.blockX(cell) + " " + PosLong.blockZ(cell));
        }
        assertFalse(unseen(s, west).isEmpty());
        assertFalse(s.checked[west]);
        // turned round, then north and south: the room checked, once
        put(me, 7.5, 7.5, -1, 0);
        for (int t = 70; t < 80; t++) step(me, c, t);
        assertFalse(s.checked[west]);
        put(me, 7.5, 7.5, 0, -1);
        for (int t = 80; t < 85; t++) step(me, c, t);
        put(me, 7.5, 7.5, 0, 1);
        for (int t = 85; t < 90; t++) step(me, c, t);
        assertTrue(s.checked[west]);
        assertEquals(1, s.done);
        assertEquals(checks0 + 1, AiClearingBase.checks);
    }

    @Test
    void aWallHidesARoomButTheDoorwayShowsSome() {
        Bot me = bot(1, 7.5, 7.5, 1, 0);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int east = s.plan.room(at(13, 7));
        for (int i = 0; i < 10; i++)
            AiClearingBase.look(s, east, 7.5, 1.6, 7.5, 1, 0, 0, Math.cos(Math.toRadians(SensesTest.P.fov() / 2)), grid::voxel);
        Set<Long> left = unseen(s, east);
        assertFalse(left.contains(at(11, 7)));
        assertFalse(left.contains(at(15, 7)));
        assertTrue(left.contains(at(15, 5)));
        assertTrue(left.contains(at(11, 9)));
        assertFalse(s.checked[east]);
    }

    @Test
    void aCellSeenGoesBehindThoseNotAndTheLastChecksTheRoomOnce() {
        AiClearingBase.Sweep<Bot, Vec3d> s = new AiClearingBase.Sweep<>();
        s.cells = new long[][] {{1, 2, 3}};
        s.left = new int[] {3};
        s.checked = new boolean[1];
        AiClearingBase.drop(s, 0, 0);
        assertArrayEquals(new long[] {3, 2, 1}, s.cells[0]);
        assertEquals(2, s.left[0]);
        AiClearingBase.seen(s, 0, 1);
        assertEquals(2, s.left[0]);
        AiClearingBase.seen(s, 0, 2);
        assertArrayEquals(new long[] {3, 2, 1}, s.cells[0]);
        assertEquals(1, s.left[0]);
        assertFalse(s.checked[0]);
        AiClearingBase.seen(s, 0, 3);
        assertTrue(s.checked[0]);
        assertEquals(1, s.done);
        assertEquals(checks0 + 1, AiClearingBase.checks);
    }

    @Test
    void itTakesTheRoomItIsInThenTheNextTwoToARoom() {
        Bot me = bot(1, 7.5, 7.5, 0, 1);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int west = s.plan.room(at(7, 7)), east = s.plan.room(at(13, 7));
        assertEquals(west, (int) s.rooms.get(me));
        clear(s, west);
        step(me, c, 51);
        assertEquals(east, (int) s.rooms.get(me));
        // two others of its side in the east: no room for it
        Bot a = bot(2, 13.5, 7.5, 0, 1), b = bot(3, 13.5, 7.5, 0, 1);
        s.rooms.remove(me);
        s.rooms.put(a, east);
        s.rooms.put(b, east);
        LongOpenHashSet cleared = new LongOpenHashSet();
        assertEquals(AiClearingBase.NONE, step(me, c, cleared, 52));
        assertNull(s.rooms.get(me));
        // the rooms checked to the search as before, once for so many checked
        assertEquals(25, cleared.size());
        for (long cell : s.cells[west]) assertTrue(cleared.contains(cell));
        assertEquals(1, (int) s.told.get(me));
        cleared.clear();
        assertEquals(AiClearingBase.NONE, step(me, c, cleared, 53));
        assertTrue(cleared.isEmpty());
        // one of them out of SEARCH: let go, its room free
        inSearch.remove(a);
        log.clear();
        assertNotEquals(AiClearingBase.NONE, step(me, c, cleared, 54));
        assertEquals(east, (int) s.rooms.get(me));
        assertFalse(s.rooms.containsKey(a));
        assertTrue(s.rooms.containsKey(b));
    }

    @Test
    void whoSweepsAliveThenAfterItThenInSearchAsked() {
        Bot me = bot(1, 7.5, 7.5, 0, 1);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int east = s.plan.room(at(13, 7));
        Bot dead = bot(2, 13.5, 7.5, 0, 1), other = bot(3, 13.5, 7.5, 0, 1), fallen = bot(4, 13.5, 7.5, 0, 1);
        dead.who.alive = false;
        other.memory.focusId = 5;
        fallen.memory.focusId = 5;
        fallen.fallen = 9;
        s.rooms.put(dead, east);
        s.goals.put(dead, at(13, 7));
        s.rooms.put(other, east);
        s.rooms.put(fallen, east);
        log.clear();
        step(me, c, 51);
        // the dead one not asked; the one after another target not asked; the one that fought it, asked
        assertEquals(List.of("inSearch 4"), log);
        assertEquals(Set.of(me, fallen), s.rooms.keySet());
        assertFalse(s.goals.containsKey(dead));
    }

    @Test
    void oneOfItsSideThereBeforeAnEmptyRoom() {
        grid = both().build();
        entryOn = false;
        // outside between the two ways out: the west nearer by its middle
        Bot me = bot(1, 9.5, 12.5, 0, 1);
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int west = s.plan.room(at(7, 7)), east = s.plan.room(at(13, 7));
        assertEquals(west, (int) s.rooms.get(me));
        // one of its side in the east: there, JOIN nearer
        s.rooms.remove(me);
        Bot mate = bot(2, 13.5, 7.5, 0, 1);
        s.rooms.put(mate, east);
        step(me, c, 51);
        assertEquals(east, (int) s.rooms.get(me));
    }

    @Test
    void aRoomNoWayLeadsToIsNotTaken() {
        // a plan made by hand: two rooms of a cell each, no way between, none out
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap of = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        of.defaultReturnValue(AiRooms.OUTSIDE);
        of.put(at(0, 0), 0);
        of.put(at(5, 0), 1);
        AiRooms.Plan plan = new AiRooms.Plan(new int[] {1, 1}, new long[] {at(0, 0), at(5, 0)}, new AiRooms.Way[0], false, of, new byte[2], new long[0], new long[0],
                new AiRooms.Window[0]);
        AiClearingBase.Sweep<Bot, Vec3d> s = new AiClearingBase.Sweep<>();
        s.checked = new boolean[2];
        Bot me = bot(1, 0.5, 0.5, 0, 1);
        assertEquals(0, AiClearingBase.pick(staff, s, plan, me, 0, 9));
        s.checked[0] = true;
        assertNull(AiClearingBase.pick(staff, s, plan, me, 0, 9));
        // from outside: no way out, none taken
        s.checked[0] = false;
        assertNull(AiClearingBase.pick(staff, s, plan, me, AiRooms.OUTSIDE, 9));
    }

    @Test
    void overWithNoSweepLostSinceUncheckedAllChecked() {
        Bot me = bot(1, 7.5, 7.5, 0, 1);
        entryOn = false;
        TargetMemory.Contact c = lost(7, 7, 10);
        assertFalse(AiClearingBase.over(me, LEVEL, c));
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        assertFalse(AiClearingBase.over(me, LEVEL, c));
        for (int r = 0; r < s.cells.length; r++) clear(s, r);
        assertTrue(AiClearingBase.over(me, LEVEL, c));
        assertFalse(AiClearingBase.over(me, LEVEL, lost(7, 7, 51)));
        assertTrue(AiClearingBase.over(me, LEVEL, lost(7, 7, 50)));
    }

    /** two soldiers in the west, checked; the east beyond the doorway at (10, 7) */
    private Bot[] stackedUp(long tick) {
        Bot me = bot(1, 7.5, 7.5, 0, 1), mate = bot(2, 6.5, 7.5, 0, 1);
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, tick);
        clear(sweep(me), sweep(me).plan.room(at(7, 7)));
        return new Bot[] {me, mate};
    }

    @Test
    void intoARoomThroughADoorwayTheyStackThenGoInTogether() {
        long t = 50;
        Bot[] two = stackedUp(t);
        Bot me = two[0], mate = two[1];
        TargetMemory.Contact c = lost(7, 7, 10);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int west = s.plan.room(at(7, 7)), east = s.plan.room(at(13, 7));
        AiRooms.Way way = null;
        for (AiRooms.Way w : s.plan.waysOf(east)) if (w.other(east) == west) way = w;
        assertNotNull(way);
        log.clear();
        long first = step(me, c, ++t);
        AiClearingBase.Entry<Bot, Vec3d> e = s.entries[east];
        assertNotNull(e);
        assertArrayEquals(way.beside(west), e.slots);
        assertArrayEquals(way.beside(east), e.inner);
        long far = east == way.b ? way.cells[0] : way.cells[way.cells.length - 1];
        assertEquals(new Vec3d(PosLong.blockX(far) + 0.5, 1.1, PosLong.blockZ(far) + 0.5), e.door);
        assertEquals(e.slots[0], first);
        assertEquals(List.of("go 1 " + PosLong.blockX(first) + " " + PosLong.blockZ(first) + " 0.35"), doings());
        assertSame(e.door, AiClearingBase.<Bot, Vec3d>door(me, LEVEL, c));
        assertFalse(s.goals.containsKey(me));
        // the second its own place beside it
        long second = step(mate, c, ++t);
        assertEquals(e.slots[1], second);
        assertEquals(List.of(me, mate), e.members);
        // the first on its way, not there yet: its gun not up
        log.clear();
        assertEquals(first, step(me, c, ++t));
        assertEquals(List.of(), doings());
        // the first there: its gun held up close; still waiting for the other
        me.mover.arrived = true;
        log.clear();
        assertEquals(first, step(me, c, ++t));
        assertEquals(List.of("stack 1 " + (t + 5)), doings());
        assertEquals(AiClearingBase.STACK, e.phase);
        // both there: in, each to its own side, a run; the stack counted
        mate.mover.arrived = true;
        log.clear();
        long in = step(me, c, ++t);
        assertEquals(AiClearingBase.GO, e.phase);
        assertEquals(stacks0 + 1, AiClearingBase.stacks);
        assertEquals(e.inner[0], in);
        assertEquals(List.of("go 1 " + PosLong.blockX(in) + " " + PosLong.blockZ(in) + " 0.5"), doings());
        assertNull(AiClearingBase.door(me, LEVEL, c));
        assertEquals(e.inner[1 % e.inner.length], step(mate, c, ++t));
        // in: done; both done: over
        me.mover.arrived = true;
        assertNotEquals(in, step(me, c, ++t));
        assertEquals(List.of(me), e.done);
        // done, on its way to the cells of the room: not sent back to its side while the other goes in
        me.mover.goal = step(me, c, ++t);
        me.mover.arrived = false;
        assertNotEquals(in, step(me, c, ++t));
        assertFalse(me.mover.goalIs(in));
        assertEquals(AiClearingBase.GO, e.phase);
        mate.mover.arrived = true;
        step(mate, c, ++t);
        step(me, c, ++t);
        assertEquals(AiClearingBase.OVER, e.phase);
    }

    @Test
    void noStackWithItOffTheEntryOffOrTheRoomBeenIn() {
        for (int k = 0; k < 3; k++) {
            AiClearingBase.forget(LEVEL);
            AiClearingBase.stack = k != 0;
            entryOn = k != 1;
            Bot[] two = stackedUp(50);
            AiClearingBase.Sweep<Bot, Vec3d> s = sweep(two[0]);
            int east = s.plan.room(at(13, 7));
            if (k == 2) s.entered[east] = true;
            step(two[0], lost(7, 7, 10), 51);
            assertNull(s.entries[east], "case " + k);
            assertEquals(east, (int) s.rooms.get(two[0]));
        }
    }

    @Test
    void oneAloneGoesInAfterAWaitOrAtTheLongest() {
        long t = 50;
        Bot[] two = stackedUp(t);
        Bot me = two[0];
        TargetMemory.Contact c = lost(7, 7, 10);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int east = s.plan.room(at(13, 7));
        step(me, c, 51);
        AiClearingBase.Entry<Bot, Vec3d> e = s.entries[east];
        me.mover.arrived = true;
        // there alone: it waits WAIT_SECOND for another
        step(me, c, 51 + AiEntryBase.WAIT_SECOND - 1);
        assertEquals(AiClearingBase.STACK, e.phase);
        step(me, c, 51 + AiEntryBase.WAIT_SECOND);
        assertEquals(AiClearingBase.GO, e.phase);
        assertEquals(51 + AiEntryBase.WAIT_SECOND, e.phaseAt);
        // in: GO_MAX at most
        me.mover.arrived = false;
        step(me, c, e.phaseAt + AiEntryBase.GO_MAX);
        assertEquals(AiClearingBase.GO, e.phase);
        step(me, c, e.phaseAt + AiEntryBase.GO_MAX + 1);
        assertEquals(AiClearingBase.OVER, e.phase);
    }

    @Test
    void neverThereItGoesInAtStackMax() {
        Bot[] two = stackedUp(50);
        Bot me = two[0];
        TargetMemory.Contact c = lost(7, 7, 10);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int east = s.plan.room(at(13, 7));
        step(me, c, 51);
        AiClearingBase.Entry<Bot, Vec3d> e = s.entries[east];
        step(me, c, 51 + AiEntryBase.STACK_MAX - 1);
        assertEquals(AiClearingBase.STACK, e.phase);
        step(me, c, 51 + AiEntryBase.STACK_MAX);
        assertEquals(AiClearingBase.GO, e.phase);
    }

    @Test
    void inSomeOtherWayTheStackIsOver() {
        Bot[] two = stackedUp(50);
        Bot me = two[0], mate = two[1];
        TargetMemory.Contact c = lost(7, 7, 10);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int east = s.plan.room(at(13, 7));
        step(me, c, 51);
        AiClearingBase.Entry<Bot, Vec3d> e = s.entries[east];
        s.entered[east] = true;
        step(mate, c, 52);
        assertEquals(AiClearingBase.OVER, e.phase);
        assertNull(AiClearingBase.door(me, LEVEL, c));
    }

    @Test
    void aBuildingOfNoRoomsIsNoSweep() {
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap of = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        of.defaultReturnValue(AiRooms.OUTSIDE);
        placed = new AiRooms.Plan(new int[0], new long[0], new AiRooms.Way[0], false, of, new byte[0], new long[0], new long[0], new AiRooms.Window[0]);
        Bot me = bot(1, 7.5, 7.5, 0, 1);
        assertEquals(AiClearingBase.NONE, step(me, lost(7, 7, 10), 50));
        assertNull(sweep(me).plan);
        assertEquals(sweeps0, AiClearingBase.sweeps);
    }

    @Test
    void fromOutsideARoomBehindAnotherCountsItsHop() {
        // room 0 at x 0, its way out; room 1 at x 10, only through room 0 (the way written from room 1's side)
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap of = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        of.defaultReturnValue(AiRooms.OUTSIDE);
        of.put(at(0, 0), 0);
        of.put(at(10, 0), 1);
        AiRooms.Way out = new AiRooms.Way(new long[] {at(0, 1)}, Dirs.S, 0, AiRooms.OUTSIDE, 1, false, new long[0], new long[0]);
        AiRooms.Way through = new AiRooms.Way(new long[] {at(5, 0)}, Dirs.W, 1, 0, 1, false, new long[0], new long[0]);
        AiRooms.Plan plan = new AiRooms.Plan(new int[] {1, 1}, new long[] {at(0, 0), at(10, 0)}, new AiRooms.Way[] {out, through}, false, of, new byte[2],
                new long[0], new long[0], new AiRooms.Window[0]);
        AiClearingBase.Sweep<Bot, Vec3d> s = new AiClearingBase.Sweep<>();
        s.checked = new boolean[2];
        // outside, 8 from room 0's middle, 2 from room 1's: room 1 is a room further (HOP), room 0 first
        Bot me = bot(1, 8.5, 0.5, 0, 1);
        assertEquals(0, AiClearingBase.pick(staff, s, plan, me, AiRooms.OUTSIDE, 9));
        s.checked[0] = true;
        assertEquals(1, AiClearingBase.pick(staff, s, plan, me, AiRooms.OUTSIDE, 9));
    }

    @Test
    void itLooksIntoItsRoomFromTheOneItIsIn() {
        entryOn = false;
        Bot me = bot(1, 9.5, 7.5, 1, 0);
        TargetMemory.Contact c = lost(7, 7, 10);
        step(me, c, 50);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int west = s.plan.room(at(7, 7)), east = s.plan.room(at(13, 7));
        clear(s, west);
        step(me, c, 51);
        assertEquals(east, (int) s.rooms.get(me));
        assertEquals(s.cells[east].length, s.left[east]);
        // in the west, its room the east: through the doorway
        for (int k = 0; k < 3; k++) step(me, c, 52 + k);
        assertTrue(s.left[east] < s.cells[east].length);
    }

    @Test
    void anEntryLetsGoOfTheCellItWentFor() {
        Bot[] two = stackedUp(50);
        Bot me = two[0];
        TargetMemory.Contact c = lost(7, 7, 10);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int east = s.plan.room(at(13, 7));
        // its room the east, a cell of it its goal, no stack then
        AiClearingBase.stack = false;
        step(me, c, 51);
        assertEquals(east, (int) s.rooms.get(me));
        assertTrue(s.goals.containsKey(me));
        AiClearingBase.stack = true;
        long place = step(me, c, 52);
        assertEquals(s.entries[east].slots[0], place);
        assertFalse(s.goals.containsKey(me));
    }

    @Test
    void noPlaceLeftBesideTheDoorwayTheOtherSweepsOnItsOwn() {
        Bot[] two = stackedUp(50);
        Bot me = two[0], mate = two[1];
        TargetMemory.Contact c = lost(7, 7, 10);
        AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
        int east = s.plan.room(at(13, 7));
        step(me, c, 51);
        AiClearingBase.Entry<Bot, Vec3d> e = s.entries[east];
        e.slots = new long[] {e.slots[0]};
        long to = step(mate, c, 52);
        assertEquals(List.of(me), e.members);
        assertEquals(east, (int) s.rooms.get(mate));
        assertNotEquals(AiClearingBase.NONE, to);
        assertNotEquals(e.slots[0], to);
        assertEquals(faults0, AiRooms.faults);
    }

    /** two rooms with a wall two thick between, the doorway through it two long: west x 5..8, east x 11..15 */
    static Grid thick() {
        Grid g = new Grid(2);
        AiEntryBaseTest.box(g, 4, 4, 16, 10);
        for (int x = 9; x <= 10; x++) for (int z = 4; z <= 10; z++) for (int y = 0; y < 3; y++) g.set(x, y, z, AiEntryBaseTest.STONE);
        AiEntryBaseTest.hole(g, 9, 7);
        AiEntryBaseTest.hole(g, 10, 7);
        AiEntryBaseTest.hole(g, 7, 10);
        return g;
    }

    @Test
    void theDoorIsTheDoorwaysEndOnTheStacksSideEitherWay() {
        grid = thick().build();
        double[] doorX = new double[2];
        for (int k = 0; k < 2; k++) {
            AiClearingBase.forget(LEVEL);
            // from the west into the east, then from the east into the west
            Bot me = bot(1, k == 0 ? 7.5 : 13.5, 7.5, 0, 1);
            TargetMemory.Contact c = lost(7, 7, 10);
            step(me, c, 50);
            AiClearingBase.Sweep<Bot, Vec3d> s = sweep(me);
            int west = s.plan.room(at(7, 7)), east = s.plan.room(at(13, 7));
            int from = k == 0 ? west : east, into = k == 0 ? east : west;
            clear(s, from);
            s.rooms.remove(me);
            s.entered[into] = false;
            step(me, c, 51);
            AiClearingBase.Entry<Bot, Vec3d> e = s.entries[into];
            assertNotNull(e, "case " + k);
            AiRooms.Way way = null;
            for (AiRooms.Way w : s.plan.waysOf(into)) if (w.other(into) == from) way = w;
            assertNotNull(way);
            assertEquals(2, way.cells.length);
            long far = into == way.b ? way.cells[0] : way.cells[way.cells.length - 1];
            assertEquals(PosLong.blockX(far) + 0.5, e.door.x());
            doorX[k] = e.door.x();
        }
        // the end by the room they stack in: x 9 into the east, x 10 into the west
        assertEquals(9.5, doorX[0]);
        assertEquals(10.5, doorX[1]);
    }
}
