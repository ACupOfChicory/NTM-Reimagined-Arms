package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.WorldView;

// A shaft's geometry (AiHatchBase, N17) on hand-made ground: the shaft of AiHatchRunTest (a room under stone, a ladder
// at 10 _ 10 up to 7, a hatch at 8), its blocks read through a WorldView that journals each call (rung's order: the
// state, climbable, doorState, the state under only for an open trapdoor) and its cells through a map that journals
// each want.
class AiHatchBaseTest {
    static final int AIR = 0, LADDER = 1, HATCH_SHUT = 2, HATCH_OPEN = 3, IRON_SHUT = 4, STONE = 5, DOOR_OPEN = 6;
    private static final Object LEVEL = new Object();

    final List<String> calls = new ArrayList<>();
    final List<String> wants = new ArrayList<>();
    /** blocks set by a test; else stone up to 8, air over (the room's air not read: none of its blocks is a rung) */
    final Map<Long, Integer> blocks = new HashMap<>();
    AiEntryBaseTest.Grid grid = AiHatchRunTest.shaft(true, true);

    final WorldView view = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> switch (m.getName()) {
        case "state" -> {
            int x = (Integer) a[0], y = (Integer) a[1], z = (Integer) a[2];
            calls.add("state " + x + " " + y + " " + z);
            Integer s = blocks.get(PosLong.block(x, y, z));
            yield s != null ? s : y <= 8 ? STONE : AIR;
        }
        case "climbable" -> {
            calls.add("climbable " + a[0]);
            yield (Integer) a[0] == LADDER;
        }
        case "doorState" -> {
            calls.add("doorState " + a[0]);
            yield switch ((Integer) a[0]) {
                case HATCH_SHUT -> BlockTable.HATCH | BlockTable.BY_HAND;
                case HATCH_OPEN -> BlockTable.HATCH | BlockTable.BY_HAND | BlockTable.OPEN;
                case IRON_SHUT -> BlockTable.HATCH;
                case DOOR_OPEN -> BlockTable.DOOR | BlockTable.BY_HAND | BlockTable.OPEN;
                default -> 0;
            };
        }
        case "minY" -> -64;
        default -> throw new AssertionError(m.getName());
    });

    final TacticalMapBase map = new TacticalMapBase(-4, 8) {
        @Override
        public @Nullable SectionCells cells(long key) {
            return grid.cells(key);
        }

        @Override
        public @Nullable SectionCells cellsAt(int x, int y, int z) {
            return grid.cells(PosLong.section(x >> 4, y >> 4, z >> 4));
        }

        @Override
        public void want(int x, int y, int z, int radiusXZ, int radiusY) {
            wants.add(x + " " + y + " " + z + " " + radiusXZ + " " + radiusY);
        }

        @Override
        protected @Nullable SectionSnapshot copy(long key, int sx, int sy, int sz, int version) {
            throw new AssertionError();
        }
    };

    final AiHatchBase.Staff staff = new AiHatchBase.Staff() {
        @Override
        public WorldView view(Object level) {
            assertSame(LEVEL, level);
            return view;
        }

        @Override
        public TacticalMapBase map(Object level) {
            assertSame(LEVEL, level);
            return map;
        }
    };

    @AfterEach
    void doorsBack() {
        PathSearch.doors = true;
    }

    static long at(int x, int y, int z) {
        return PosLong.block(x, y, z);
    }

    /** the shaft's blocks: a ladder at 10 _ 10 from 0 up to 7, the hatch at 8 as given */
    void shaftBlocks(int hatch) {
        for (int y = 0; y <= 7; y++) blocks.put(at(10, y, 10), LADDER);
        blocks.put(at(10, 8, 10), hatch);
    }

    static Body body(int x, int y, int z) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "blockX" -> x;
            case "blockY" -> y;
            case "blockZ" -> z;
            case "y" -> (double) y;
            default -> throw new AssertionError(m.getName());
        });
    }

    static TargetMemory.Contact lost(double x, double y, double z) {
        TargetMemory.Contact k = new TargetMemory.Contact(1);
        k.state = TargetMemory.State.LOST;
        k.lostX = x;
        k.lostY = y;
        k.lostZ = z;
        return k;
    }

    // ------------------------------------------------------------------ rung

    @Test
    void aRungIsALadderOrATrapdoorOpenOverOneTheStateUnderReadOnlyForAnOpenOne() {
        blocks.put(at(1, 5, 1), LADDER);
        assertTrue(AiHatchBase.rung(view, 1, 5, 1));
        assertEquals(List.of("state 1 5 1", "climbable 1"), calls, "a ladder: no door asked");
        calls.clear();
        blocks.put(at(1, 6, 1), HATCH_SHUT);
        assertFalse(AiHatchBase.rung(view, 1, 6, 1));
        assertEquals(List.of("state 1 6 1", "climbable 2", "doorState 2"), calls, "shut: the state under not read");
        calls.clear();
        blocks.put(at(1, 6, 1), HATCH_OPEN);
        assertTrue(AiHatchBase.rung(view, 1, 6, 1));
        assertEquals(List.of("state 1 6 1", "climbable 3", "doorState 3", "state 1 5 1", "climbable 1"), calls, "open over a ladder");
        calls.clear();
        blocks.put(at(1, 5, 1), AIR);
        assertFalse(AiHatchBase.rung(view, 1, 6, 1));
        assertEquals(List.of("state 1 6 1", "climbable 3", "doorState 3", "state 1 5 1", "climbable 0"), calls, "open over air");
        calls.clear();
        assertFalse(AiHatchBase.rung(view, 1, 2, 1));
        assertEquals(List.of("state 1 2 1", "climbable 5", "doorState 5"), calls, "stone");
        calls.clear();
        blocks.put(at(1, 6, 1), IRON_SHUT);
        blocks.put(at(1, 5, 1), LADDER);
        assertFalse(AiHatchBase.rung(view, 1, 6, 1));
        assertEquals(List.of("state 1 6 1", "climbable 4", "doorState 4"), calls, "an iron one shut");
        calls.clear();
        blocks.put(at(1, 6, 1), DOOR_OPEN);
        assertFalse(AiHatchBase.rung(view, 1, 6, 1));
        assertEquals(List.of("state 1 6 1", "climbable 6", "doorState 6"), calls, "a door open over a ladder: no trapdoor");
    }

    // ------------------------------------------------------------------ offLadder

    @Test
    void offALadderDownAtItsFootBesideTheColumn() {
        shaftBlocks(HATCH_SHUT);
        long off = AiHatchBase.offLadder(staff, LEVEL, body(10, 5, 10), -1, AiHatchBase.LADDER_REACH);
        assertEquals(at(10, 0, 11), off, PosLong.shortString(off));
        assertEquals(List.of(), wants);
    }

    @Test
    void offALadderUpOutOfTheShaftWithNoHatch() {
        // its rungs up to the ground's level (8): out on to the ground beside the column
        grid = AiHatchRunTest.shaft(false, true);
        shaftBlocks(LADDER);
        long up = AiHatchBase.offLadder(staff, LEVEL, body(10, 5, 10), 1, AiHatchBase.LADDER_REACH);
        assertEquals(at(11, 9, 10), up, PosLong.shortString(up));
        assertEquals(List.of(), wants);
    }

    @Test
    void eitherWayTheTopFirstThenTheFoot() {
        // shut: no cell at its top, the foot
        shaftBlocks(HATCH_SHUT);
        assertEquals(at(10, 0, 11), AiHatchBase.offLadder(staff, LEVEL, body(10, 5, 10)));
        grid = AiHatchRunTest.shaft(false, true);
        shaftBlocks(LADDER);
        assertEquals(at(11, 9, 10), AiHatchBase.offLadder(staff, LEVEL, body(10, 5, 10)));
    }

    @Test
    void aRungAReachUpIsNoTopNorIsTheMapAskedThere() {
        for (int y = 0; y <= 40; y++) blocks.put(at(3, y, 3), LADDER);
        assertEquals(AiHatchBase.NONE, AiHatchBase.offLadder(staff, LEVEL, body(3, 2, 3), 1, AiHatchBase.LADDER_REACH));
        assertEquals(List.of(), wants);
    }

    @Test
    void aLongShaftsTopNotReadYetIsAskedOfTheMap() {
        for (int y = 0; y <= 29; y++) blocks.put(at(3, y, 3), LADDER);
        assertEquals(AiHatchBase.NONE, AiHatchBase.offLadder(staff, LEVEL, body(3, 2, 3), 1, AiHatchBase.UP_REACH));
        assertEquals(List.of("3 30 3 8 4"), wants);
        wants.clear();
        // within LADDER_REACH: not asked
        for (int y = 12; y <= 29; y++) blocks.remove(at(3, y, 3));
        assertEquals(AiHatchBase.NONE, AiHatchBase.offLadder(staff, LEVEL, body(3, 2, 3), 1, AiHatchBase.UP_REACH));
        assertEquals(List.of(), wants);
    }

    @Test
    void aLadderEndingJustPastTheReachIsNoTopNorAsked() {
        // rungs to 14, from 2 within 12: the rung at 14 is the reach's end, still a rung
        for (int y = 0; y <= 14; y++) blocks.put(at(3, y, 3), LADDER);
        assertEquals(AiHatchBase.NONE, AiHatchBase.offLadder(staff, LEVEL, body(3, 2, 3), 1, AiHatchBase.LADDER_REACH));
        assertEquals(List.of(), wants);
    }

    @Test
    void outOnTopOfItsColumnWhenThereIsACellThere() {
        // a ladder up a pillar's side, the cell on the pillar its own column's
        grid = new AiEntryBaseTest.Grid(1);
        for (int y = 0; y <= 2; y++) {
            grid.set(3, y, 3, AiEntryBaseTest.STONE);
            blocks.put(at(3, y, 3), LADDER);
        }
        grid.build();
        long up = AiHatchBase.offLadder(staff, LEVEL, body(3, 0, 3), 1, AiHatchBase.LADDER_REACH);
        assertEquals(at(3, 3, 3), up, PosLong.shortString(up));
    }

    @Test
    void offNoLadderNone() {
        for (int y = 0; y <= 40; y++) blocks.put(at(3, y, 3), AIR);
        assertEquals(AiHatchBase.NONE, AiHatchBase.offLadder(staff, LEVEL, body(3, 30, 3), -1, AiHatchBase.LADDER_REACH));
    }

    // ------------------------------------------------------------------ wayUp

    @Test
    void wayUpAtItsFootOverTheHatchTheMapAskedThere() {
        shaftBlocks(HATCH_SHUT);
        long w = AiHatchBase.wayUp(staff, LEVEL, body(10, 0, 10), lost(12, 9, 12));
        // no cell in the hatch's block nor over it (it is the floor's own): one beside, a step off it
        assertEquals(at(11, 9, 10), w, PosLong.shortString(w));
        assertEquals(List.of("10 8 10 8 4"), wants);
    }

    @Test
    void wayUpFromAcrossTheRoomItsFootFirst() {
        shaftBlocks(HATCH_SHUT);
        long w = AiHatchBase.wayUp(staff, LEVEL, body(13, 0, 13), lost(12, 9, 12));
        assertEquals(at(10, 0, 10), w, PosLong.shortString(w));
        assertEquals(List.of(), wants);
    }

    @Test
    void wayUpFromAStepBesideItsFootIsAtIt() {
        shaftBlocks(HATCH_SHUT);
        long w = AiHatchBase.wayUp(staff, LEVEL, body(11, 0, 11), lost(12, 9, 12));
        assertEquals(at(11, 9, 10), w, PosLong.shortString(w));
        assertEquals(List.of("10 8 10 8 4"), wants);
    }

    @Test
    void wayUpALadderBeginningARungOverItsFeet() {
        shaftBlocks(HATCH_SHUT);
        blocks.put(at(10, 0, 10), AIR);
        long w = AiHatchBase.wayUp(staff, LEVEL, body(10, 0, 10), lost(12, 9, 12));
        assertEquals(at(11, 9, 10), w, PosLong.shortString(w));
    }

    @Test
    void noWayUpAShortLadderNorToAFoeUnderItsTop() {
        // three rungs: shorter than DEEP
        for (int y = 0; y <= 2; y++) blocks.put(at(10, y, 10), LADDER);
        assertEquals(AiHatchBase.NONE, AiHatchBase.wayUp(staff, LEVEL, body(10, 0, 10), lost(12, 4, 12)));
        assertEquals(List.of(), wants);
        blocks.clear();
        shaftBlocks(HATCH_SHUT);
        assertEquals(AiHatchBase.NONE, AiHatchBase.wayUp(staff, LEVEL, body(10, 0, 10), lost(12, 5, 12)), "lost more than two under its top");
        assertEquals(List.of(), wants);
    }

    @Test
    void noWayUpTooShallowTooFarOrNoLadder() {
        shaftBlocks(HATCH_SHUT);
        assertEquals(AiHatchBase.NONE, AiHatchBase.wayUp(staff, LEVEL, body(10, 0, 10), lost(12, 3.9, 12)), "under DEEP: none");
        assertEquals(List.of(), calls, "not a block read");
        assertEquals(AiHatchBase.NONE, AiHatchBase.wayUp(staff, LEVEL, body(10, 0, 10), lost(12, 20, 12)), "far over its top");
        assertEquals(AiHatchBase.NONE, AiHatchBase.wayUp(staff, LEVEL, body(10, 0, 10), lost(10.5 + 33, 9, 10.5)), "past FOE_NEAR");
        assertEquals(AiHatchBase.NONE, AiHatchBase.wayUp(staff, LEVEL, body(25, 0, 25), lost(12, 9, 12)), "no ladder UP_NEAR about");
        assertEquals(List.of(), wants);
    }

    // ------------------------------------------------------------------ run

    @Test
    void aRunIsRungsOneUnderAnotherDropsOfMaxDropWithinIt() {
        assertNull(AiHatchBase.run(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 7, 5), at(5, 6, 5), at(6, 6, 5)}), "begun with a drop: no run");
        long[] r = AiHatchBase.run(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 8, 5), at(5, 5, 5), at(5, 4, 5), at(6, 4, 5)});
        assertNotNull(r, "a gap of MAX_DROP within it");
        assertArrayEquals(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 4, 5), at(6, 4, 5)}, r);
        r = AiHatchBase.run(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 8, 5), at(5, 7, 5), at(6, 7, 5)});
        assertArrayEquals(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 7, 5), at(6, 7, 5)}, r, "RUNGS rungs: a run, the way on after it");
        r = AiHatchBase.run(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 8, 5), at(5, 7, 5)});
        assertArrayEquals(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 7, 5), at(5, 7, 5)}, r, "ending at its foot: the foot its way on");
        assertNull(AiHatchBase.run(new long[] {at(4, 9, 5), at(5, 9, 5), at(5, 8, 5), at(6, 8, 5)}), "two rungs: none");
    }

    @Test
    void aFootOverTheLaddersTopIsNoRungAndStaysAsItWas() {
        // a ladder at 10 _ 10 from 3 to 8: the cell over its top, on no rung, is not taken down to its floor
        java.util.function.LongPredicate rung = c -> PosLong.blockX(c) == 10 && PosLong.blockZ(c) == 10 && PosLong.blockY(c) >= 3 && PosLong.blockY(c) <= 8;
        java.util.Set<Long> cells = java.util.Set.of(at(10, 3, 10), at(10, 9, 10));
        assertEquals(at(10, 9, 10), AiHatchBase.floor(at(10, 9, 10), rung, cells::contains));
    }

    @Test
    void besideTheFootTwoSidesAsNearTheFirstInTurn() {
        // east and west as near the foe: east, the first of the sides
        java.util.Set<Long> cells = java.util.Set.of(at(10, 3, 10), at(11, 3, 10), at(9, 3, 10));
        assertEquals(at(11, 3, 10), AiHatchBase.besideFoot(at(10, 3, 10), cells::contains, at(10, 3, 20)));
    }

    // ------------------------------------------------------------------ beside, back

    @Test
    void theRimBesideTheShaftAboutTheRimsHeightOnly() {
        // a pit east of the column, its cell two under the rim: not that side
        grid.set(11, 8, 10, Voxel.AIR);
        grid.set(11, 7, 10, Voxel.AIR);
        grid.build();
        long c = AiHatchBase.beside(map, at(10, 9, 10), at(10, 8, 10));
        assertEquals(at(9, 9, 10), c, PosLong.shortString(c));
    }

    @Test
    void theOthersWaitBackOffTheShaftOrAtTheRim() {
        assertEquals(at(14, 9, 10), AiHatchBase.back(staff, LEVEL, at(11, 9, 10), at(10, 8, 10)), "BACK off, out past the rim");
        assertEquals(at(10, 9, 10), AiHatchBase.back(staff, LEVEL, at(10, 9, 10), at(10, 8, 10)), "the rim over the shaft: there");
        assertEquals(at(1, 9, 2), AiHatchBase.back(staff, LEVEL, at(1, 9, 2), at(2, 8, 2)), "no cell BACK off (past the map): the rim");
    }

    @Test
    void aGrenadeDroppedDownFallsSoManyTicks() {
        assertEquals(5, AiHatchBase.fallTicks(3));
        assertEquals(14, AiHatchBase.fallTicks(10));
        assertEquals(54, AiHatchBase.fallTicks(60));
    }

    // ------------------------------------------------------------------ shaft

    long[] wayDown(long goal) {
        PathSearch.Result r = PathSearch.find(grid, at(20, 9, 20), goal, 0, 4000, PathSearch.Cost.NONE);
        assertTrue(r.reached);
        return r.cells;
    }

    @Test
    void aShaftWithItsHatch() {
        shaftBlocks(HATCH_SHUT);
        AiHatchBase.Shaft sh = AiHatchBase.shaft(staff, LEVEL, wayDown(at(13, 0, 13)), at(13, 0, 13));
        assertNotNull(sh);
        assertEquals(at(10, 8, 10), sh.hatch, PosLong.shortString(sh.hatch));
        assertEquals(10, PosLong.blockX(sh.top));
        assertEquals(10, PosLong.blockZ(sh.top));
        assertTrue(PosLong.blockX(sh.rim) != 10 || PosLong.blockZ(sh.rim) != 10, "its rim beside it: " + PosLong.shortString(sh.rim));
        assertEquals(PosLong.blockY(sh.top) - PosLong.blockY(sh.foot) + 1, sh.rungs);
        assertTrue(sh.rungs >= AiHatchBase.RUNGS);
    }

    @Test
    void aShaftWithNoHatch() {
        grid = AiHatchRunTest.shaft(false, true);
        shaftBlocks(AIR);
        AiHatchBase.Shaft sh = AiHatchBase.shaft(staff, LEVEL, wayDown(at(13, 0, 13)), at(13, 0, 13));
        assertNotNull(sh);
        assertEquals(AiHatchBase.NONE, sh.hatch);
    }

    @Test
    void aWayComeOntoTheShaftOverItsHatchHasItsRimBeside() {
        shaftBlocks(HATCH_SHUT);
        long[] way = new long[11];
        way[0] = at(10, 9, 10);
        for (int y = 8; y >= 0; y--) way[9 - y] = at(10, y, 10);
        way[10] = at(10, 0, 11);
        AiHatchBase.Shaft sh = AiHatchBase.shaft(staff, LEVEL, way, at(13, 0, 13));
        assertNotNull(sh);
        assertEquals(at(11, 9, 10), sh.rim, PosLong.shortString(sh.rim));
        assertEquals(at(10, 8, 10), sh.hatch);
        assertEquals(at(14, 9, 10), sh.back, PosLong.shortString(sh.back));
    }

    @Test
    void noneDownAnIronHatchNorWithTheDoorsOff() {
        shaftBlocks(IRON_SHUT);
        assertNull(AiHatchBase.shaft(staff, LEVEL, wayDown(at(13, 0, 13)), at(13, 0, 13)));
        shaftBlocks(HATCH_SHUT);
        long[] way = wayDown(at(13, 0, 13));
        PathSearch.doors = false;
        assertNull(AiHatchBase.shaft(staff, LEVEL, way, at(13, 0, 13)));
    }

    @Test
    void noShaftOnAWayAcross() {
        assertNull(AiHatchBase.shaft(staff, LEVEL, new long[] {at(1, 9, 1), at(2, 9, 1), at(3, 9, 1)}, at(3, 9, 1)));
        assertEquals(List.of(), calls);
    }

    @Test
    void aWayEndingInTheColumnHasItsFootOnTheFloorAndItsWayOutBeside() {
        shaftBlocks(HATCH_SHUT);
        // the way cut short two rungs up the column (a foe beside its foot)
        long[] full = wayDown(at(13, 0, 13));
        int end = 0;
        while (end < full.length && full[end] != at(10, 2, 10)) end++;
        assertTrue(end < full.length, "down the column");
        long[] way = java.util.Arrays.copyOf(full, end + 1);
        AiHatchBase.Shaft sh = AiHatchBase.shaft(staff, LEVEL, way, at(13, 0, 13));
        assertNotNull(sh);
        assertEquals(at(10, 0, 10), sh.foot, PosLong.shortString(sh.foot));
        assertEquals(at(10, 0, 11), sh.out, PosLong.shortString(sh.out));
    }

    // ------------------------------------------------------------------ down

    @Test
    void aFoeDownTheShaftUnderItsTopNearItsFoot() {
        shaftBlocks(HATCH_SHUT);
        AiHatchBase.Shaft sh = AiHatchBase.shaft(staff, LEVEL, wayDown(at(13, 0, 13)), at(13, 0, 13));
        assertNotNull(sh);
        int topY = PosLong.blockY(sh.top);
        assertTrue(AiHatchBase.down(sh, lost(12, topY - AiHatchBase.DEEP, 12)));
        assertFalse(AiHatchBase.down(sh, lost(12, topY - AiHatchBase.DEEP + 0.5, 12)), "not DEEP under");
        assertFalse(AiHatchBase.down(sh, lost(PosLong.blockX(sh.foot) + 0.5 + 33, 0, PosLong.blockZ(sh.foot) + 0.5)), "past FOE_NEAR");
        TargetMemory.Contact seen = lost(12, 0, 12);
        seen.state = TargetMemory.State.VISIBLE;
        assertFalse(AiHatchBase.down(sh, seen), "in sight: not lost down it");
    }
}
