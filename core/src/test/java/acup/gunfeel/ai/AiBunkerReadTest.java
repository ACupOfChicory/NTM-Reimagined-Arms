package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Body;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

// What a side knows of the slits (AiBunkerBase, N09a): the building read at a foe's cell (kept a while, the same one
// for another cell of it), the slits of the foe's room near it (kept AGAIN ticks), the cost of a step into their wedges,
// the nearest cell out of them, whether it stands in one, the slit a burst at a lost foe goes at.
class AiBunkerReadTest {
    private static final byte WALL = (byte) (Voxel.SOLID | Voxel.SIGHT);
    private static final Object LEVEL = new Object();
    // the ground: solid up to 63, open from 64; a wall along x = 10 from z 0 to 20, 64 to 66 high; room 0 west of it
    // from z 0 to 11, room 1 from 12 to 20; a slit of room 0 at z 5, of room 1 at z 15
    private final Map<Long, Byte> set = new HashMap<>();
    private final Long2IntOpenHashMap roomOf = new Long2IntOpenHashMap();
    private final List<AiRooms.Window> windows = new ArrayList<>();
    private final double[] at = {14.5, 64, 5.5};
    private int maps;

    private final CellSource src = new CellSource() {
        @Override
        public byte voxel(int x, int y, int z) {
            Byte v = set.get(PosLong.block(x, y, z));
            return v != null ? v : y <= 63 ? WALL : Voxel.AIR;
        }

        @Override
        public SectionCells cells(long key) {
            return null;
        }
    };

    private final AiBunkerBase.Staff staff = level -> {
        assertSame(LEVEL, level);
        maps++;
        return src;
    };

    private final AiBunkerBase.PerLevelBase l = new AiBunkerBase.PerLevelBase();
    private final AiRooms.Plan plan;
    private final Bot bot = new Bot(body(7));

    private static final class Bot extends AiBotBase {
        Bot(Body body) {
            super(body, SensesTest.P);
        }

        @Override public @Nullable Object serverLevel() { return LEVEL; }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiRole role() { throw new AssertionError(); }
        @Override public boolean soldier() { throw new AssertionError(); }
        @Override public boolean onTheMove() { throw new AssertionError(); }
        @Override public boolean inCover() { throw new AssertionError(); }
        @Override public boolean searching() { throw new AssertionError(); }
        @Override public boolean fightsFallen(int target) { throw new AssertionError(); }
        @Override public boolean fallingBack() { throw new AssertionError(); }
        @Override public boolean marksman() { throw new AssertionError(); }
        @Override public boolean perched() { throw new AssertionError(); }
        @Override public boolean atPerch() { throw new AssertionError(); }
        @Override public boolean grenadier() { throw new AssertionError(); }
        @Override public acup.gunfeel.host.WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private Body body(int id) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "id" -> id;
            case "x" -> at[0];
            case "y" -> at[1];
            case "z" -> at[2];
            case "level" -> LEVEL;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> "body " + id;
            default -> throw new AssertionError(m.getName());
        });
    }

    AiBunkerReadTest() {
        roomOf.defaultReturnValue(AiRooms.OUTSIDE);
        for (int z = 0; z <= 20; z++) {
            for (int y = 64; y <= 66; y++) set.put(PosLong.block(10, y, z), WALL);
            for (int x = 4; x < 10; x++) roomOf.put(PosLong.block(x, 64, z), z < 12 ? 0 : 1);
        }
        window(5, 0);
        window(15, 1);
        plan = new AiRooms.Plan(new int[] {1}, new long[] {0}, new AiRooms.Way[0], false, roomOf, new byte[1], new long[0], new long[0],
                windows.toArray(new AiRooms.Window[0]));
    }

    private void window(int z, int room) {
        set.put(PosLong.block(10, 65, z), Voxel.AIR);
        windows.add(new AiRooms.Window(PosLong.block(10, 65, z), 2, room, false));
    }

    /** a foe of id seen at x y z (its feet), VISIBLE */
    private TargetMemory.Contact foe(int id, double x, double y, double z) {
        TargetMemory.Contact c = new TargetMemory.Contact(id);
        c.state = TargetMemory.State.VISIBLE;
        c.x = x;
        c.y = y;
        c.z = z;
        bot.memory.contacts().add(c);
        return c;
    }

    /** the building known at the cell since tick */
    private void known(long cell, long tick) {
        l.plans.put(cell, new Object[] {tick, plan});
    }

    private List<Object[]> near(long tick) {
        return AiBunkerBase.near(staff, l, LEVEL, bot, tick);
    }

    private AiBunkerBase.Slit slit(int z) {
        for (AiBunkerBase.Slit s : AiBunkerBase.slitsOf(l, src, plan)) if (s.fz() == z + 0.5) return s;
        throw new AssertionError("no slit at " + z);
    }

    @Test
    void theSlitsOfTheFoesRoomWithItsPlanLostTickAndState() {
        known(PosLong.block(6, 64, 5), 100);
        TargetMemory.Contact c = foe(1, 6.5, 64, 5.5);
        c.lostTick = 33;
        List<Object[]> n = near(100);
        assertEquals(1, n.size());
        assertSame(slit(5), n.get(0)[0]);
        assertSame(plan, n.get(0)[1]);
        assertEquals(33L, n.get(0)[2]);
        assertEquals(TargetMemory.State.VISIBLE, n.get(0)[3]);
        // the slits of a plan worked out once, kept by it
        assertSame(AiBunkerBase.slitsOf(l, src, plan), AiBunkerBase.slitsOf(l, src, plan));
        assertEquals(1, maps);
        // a second foe in the same room: the slit once; one in room 1: its slit after
        foe(2, 7.5, 64, 3.5);
        foe(3, 6.5, 64, 15.5);
        n = near(100 + AiBunkerBase.AGAIN);
        assertEquals(2, n.size());
        assertSame(slit(5), n.get(0)[0]);
        assertSame(slit(15), n.get(1)[0]);
    }

    @Test
    void keptForAgainTicksThenWorkedOutAnew() {
        known(PosLong.block(6, 64, 5), 100);
        foe(1, 6.5, 64, 5.5);
        List<Object[]> n = near(100);
        // the foe gone: the slits kept till AGAIN has passed
        bot.memory.contacts().clear();
        assertSame(n, near(100 + AiBunkerBase.AGAIN - 1));
        assertEquals(1, maps);
        assertEquals(List.of(), near(100 + AiBunkerBase.AGAIN));
        assertEquals(2, maps);
        // by the soldier's id: another its own
        assertEquals(1, l.near.size());
        assertEquals(100L + AiBunkerBase.AGAIN, (long) l.near.get(7)[0]);
    }

    @Test
    void aFoeLostLongAgoFarOrOutsideNone() {
        known(PosLong.block(6, 64, 5), 100);
        TargetMemory.Contact c = foe(1, 0, 0, 0);
        c.state = TargetMemory.State.LOST;
        c.lostX = 6.5;
        c.lostY = 64;
        c.lostZ = 5.5;
        c.lostTick = 100 - AiBunkerBase.KNOWN;
        // lost KNOWN ago: still where it was lost
        assertEquals(1, near(100).size());
        c.lostTick = 100 - AiBunkerBase.KNOWN - 1;
        assertEquals(0, near(200).size());
        // in sight: where it is, however long ago it was lost
        c.state = TargetMemory.State.GLIMPSED;
        c.x = 6.5;
        c.y = 64;
        c.z = 5.5;
        // (the building read lately: given again, as read at that tick)
        known(PosLong.block(6, 64, 5), 300);
        assertEquals(1, near(300).size());
        // further than NEAR from it: none (its cell's corner, 6 64 5, exactly NEAR off: still near)
        at[0] = 6 + AiBunkerBase.NEAR;
        at[1] = 64;
        at[2] = 5;
        known(PosLong.block(6, 64, 5), 400);
        assertEquals(1, near(400).size());
        at[0] = 6 + AiBunkerBase.NEAR + 1e-9;
        assertEquals(0, near(500).size());
        // outside the building: its slits not even worked out
        at[0] = 14.5;
        c.x = 12.5;
        known(PosLong.block(12, 64, 5), 600);
        l.slits.clear();
        assertEquals(0, near(600).size());
        assertTrue(l.slits.isEmpty());
    }

    @Test
    void whereByItsFeetAFifthUp() {
        TargetMemory.Contact c = new TargetMemory.Contact(1);
        c.state = TargetMemory.State.VISIBLE;
        c.x = -0.5;
        c.y = 63.8;
        c.z = 5.99;
        assertEquals(PosLong.block(-1, 64, 5), AiBunkerBase.where(c, 0));
        c.y = 63.79;
        assertEquals(PosLong.block(-1, 63, 5), AiBunkerBase.where(c, 0));
        c.state = TargetMemory.State.SEARCH;
        c.lostX = 3.2;
        c.lostY = -0.2;
        c.lostZ = -7.5;
        c.lostTick = 0;
        assertEquals(PosLong.block(3, 0, -8), AiBunkerBase.where(c, AiBunkerBase.KNOWN));
        assertEquals(Long.MIN_VALUE, AiBunkerBase.where(c, AiBunkerBase.KNOWN + 1));
    }

    @Test
    void theBuildingKeptAWhileTheSameForAnotherCellOfIt() {
        known(PosLong.block(6, 64, 5), 100);
        long other = PosLong.block(5, 64, 15);
        // another cell of a building read lately: the same, at the time it was read
        assertSame(plan, AiBunkerBase.plan(l, src, other, 100 + AiBunkerBase.AGAIN * 5 - 1));
        assertEquals(100L, (long) l.plans.get(other)[0]);
        // a cell out of it: read (no building here: none, kept)
        long out = PosLong.block(30, 64, 30);
        assertNull(AiBunkerBase.plan(l, src, out, 150));
        assertTrue(l.plans.containsKey(out));
        assertNull(l.plans.get(out)[1]);
        // read too long ago: not the same
        assertNotSame(plan, AiBunkerBase.plan(l, src, PosLong.block(5, 64, 16), 100 + AiBunkerBase.AGAIN * 5));
        // the cell's own, till AGAIN * 5 (then read again: none here)
        assertSame(plan, AiBunkerBase.plan(l, src, PosLong.block(6, 64, 5), 100 + AiBunkerBase.AGAIN * 5 - 1));
        assertNull(AiBunkerBase.plan(l, src, PosLong.block(6, 64, 5), 100 + AiBunkerBase.AGAIN * 5));
        // a cell's own kept even when out of the building's rooms (a door's): not by another cell of it
        long door = PosLong.block(10, 64, 8);
        known(door, 500);
        assertSame(plan, AiBunkerBase.plan(l, src, door, 501));
    }

    @Test
    void manyBuildingsOrSoldiersTheOldForgotten() {
        // read exactly AGAIN * 5 ago: forgotten; a tick later: kept
        long t = 1000;
        for (int i = 0; i <= 256; i++) l.plans.put((long) i, new Object[] {i < 100 ? t - AiBunkerBase.AGAIN * 5 : t - AiBunkerBase.AGAIN * 5 + 1, null});
        AiBunkerBase.plan(l, src, PosLong.block(30, 64, 30), t);
        assertEquals(158, l.plans.size());
        // 256 and fewer: kept
        l.plans.clear();
        for (int i = 0; i < 256; i++) l.plans.put((long) i, new Object[] {0L, null});
        AiBunkerBase.plan(l, src, PosLong.block(30, 64, 30), 10_000);
        assertEquals(257, l.plans.size());
        for (int i = 0; i <= 512; i++) l.near.put(1000 + i, new Object[] {i < 13 ? t - AiBunkerBase.AGAIN : t - AiBunkerBase.AGAIN + 1, List.of()});
        near(t);
        assertEquals(501, l.near.size());
        l.near.clear();
        for (int i = 0; i < 512; i++) l.near.put(1000 + i, new Object[] {0L, List.of()});
        near(10_000);
        assertEquals(513, l.near.size());
    }

    @Test
    void aStepIntoAWedgeCostsAvoid() {
        assertSame(PathSearch.Cost.NONE, AiBunkerBase.avoid(staff, l, LEVEL, bot, 0));
        known(PosLong.block(6, 64, 5), 100);
        foe(1, 6.5, 64, 5.5);
        PathSearch.Cost cost = AiBunkerBase.avoid(staff, l, LEVEL, bot, 100);
        AiBunkerBase.Slit s = slit(5);
        int in = 0;
        for (int x = 0; x <= 40; x++)
            for (int z = -20; z <= 30; z++)
                for (int y = 62; y <= 68; y++) {
                    boolean sees = s.sees(x + 0.5, y, z + 0.5);
                    if (sees) in++;
                    assertEquals(sees ? AiBunkerBase.AVOID : 0F, cost.extra(x, y, z), x + " " + y + " " + z);
                }
        assertTrue(in > 100, "cells in the wedge " + in);
        assertEquals(AiBunkerBase.AVOID, cost.extra(14, 64, 5));
        assertEquals(0F, cost.extra(12, 64, 12));
    }

    @Test
    void asideTheNearestCellItStandsOnOutOfTheWedges() {
        known(PosLong.block(6, 64, 5), 100);
        foe(1, 6.5, 64, 5.5);
        AiBunkerBase.Slit s = slit(5);
        assertTrue(s.sees(at[0], at[1], at[2]));
        assertTrue(AiBunkerBase.inWedge(staff, l, LEVEL, bot, 100));
        long got = AiBunkerBase.aside(staff, l, LEVEL, bot, 100);
        // beside the slit, by the wall (dx -3, dz -2)
        assertEquals(PosLong.block(11, 64, 3), got);
        assertEquals(got, nearestOut(s));
        // a block there: the next nearest
        set.put(PosLong.block(11, 64, 3), WALL);
        set.put(PosLong.block(11, 65, 3), WALL);
        long next = AiBunkerBase.aside(staff, l, LEVEL, bot, 100);
        assertEquals(nearestOut(s), next);
        assertNotEquals(got, next);
        // out of the wedge: none
        at[2] = -2.5;
        assertFalse(s.sees(at[0], at[1], at[2]));
        assertFalse(AiBunkerBase.inWedge(staff, l, LEVEL, bot, 100));
        assertEquals(Long.MIN_VALUE, AiBunkerBase.aside(staff, l, LEVEL, bot, 100));
        // no foe's slits: none
        assertEquals(Long.MIN_VALUE, AiBunkerBase.aside(staff, new AiBunkerBase.PerLevelBase(), LEVEL, bot, 100));
    }

    @Test
    void asideOnlyWithinTheCircleAStepUpOrDown() {
        known(PosLong.block(6, 64, 5), 100);
        foe(1, 6.5, 64, 5.5);
        // the slits read first (they want ground before them), then no cell to stand on about it
        assertTrue(AiBunkerBase.inWedge(staff, l, LEVEL, bot, 100));
        for (int x = -10; x <= 40; x++)
            for (int z = -20; z <= 30; z++) {
                set.put(PosLong.block(x, 62, z), Voxel.AIR);
                set.put(PosLong.block(x, 63, z), Voxel.AIR);
            }
        assertEquals(Long.MIN_VALUE, AiBunkerBase.aside(staff, l, LEVEL, bot, 100));
        // one behind the wall at the square's corner (dx -12, dz -12): out of the circle, none
        set.put(PosLong.block(2, 62, -7), WALL);
        assertEquals(Long.MIN_VALUE, AiBunkerBase.aside(staff, l, LEVEL, bot, 100));
        // one on its edge (dx -12), a step down: that one
        set.put(PosLong.block(2, 62, 5), WALL);
        assertEquals(PosLong.block(2, 63, 5), AiBunkerBase.aside(staff, l, LEVEL, bot, 100));
    }

    /** the first cell by (dx, dz, dy) of the least dx² + dz² within ASIDE it stands on out of the wedge */
    private long nearestOut(AiBunkerBase.Slit s) {
        int bx = (int) Math.floor(at[0]), by = (int) Math.floor(at[1]), bz = (int) Math.floor(at[2]);
        long best = Long.MIN_VALUE;
        int bd = Integer.MAX_VALUE;
        for (int dx = -AiBunkerBase.ASIDE; dx <= AiBunkerBase.ASIDE; dx++)
            for (int dz = -AiBunkerBase.ASIDE; dz <= AiBunkerBase.ASIDE; dz++)
                for (int dy = -1; dy <= 1; dy++) {
                    int d = dx * dx + dz * dz, x = bx + dx, y = by + dy, z = bz + dz;
                    if (d > AiBunkerBase.ASIDE * AiBunkerBase.ASIDE || d >= bd) continue;
                    if (!AiBunkerBase.stands(src, x, y, z) || s.sees(x + 0.5, y, z + 0.5)) continue;
                    bd = d;
                    best = PosLong.block(x, y, z);
                }
        return best;
    }

    @Test
    void aBurstAtALostFoeGoesAtTheNearestSlitsFaceItSees() {
        known(PosLong.block(6, 64, 5), 100);
        TargetMemory.Contact c = foe(1, 6.5, 64, 5.5);
        foe(2, 6.5, 64, 15.5);
        Vec3d f = AiBunkerBase.slitFor(staff, l, LEVEL, bot, c, 100, Vec3d::new);
        assertEquals(new Vec3d(11, 65.5, 5.5), f);
        // in both wedges far off: the nearer face; halfway, the first of near (room 0's)
        at[0] = 40;
        at[2] = 10.5;
        assertTrue(slit(5).sees(at[0], at[1], at[2]) && slit(15).sees(at[0], at[1], at[2]));
        assertEquals(new Vec3d(11, 65.5, 5.5), AiBunkerBase.slitFor(staff, l, LEVEL, bot, c, 100, Vec3d::new));
        at[2] = 10.75;
        assertEquals(new Vec3d(11, 65.5, 15.5), AiBunkerBase.slitFor(staff, l, LEVEL, bot, c, 100, Vec3d::new));
        at[2] = 10.25;
        assertEquals(new Vec3d(11, 65.5, 5.5), AiBunkerBase.slitFor(staff, l, LEVEL, bot, c, 100, Vec3d::new));
        // in no wedge: none
        at[0] = 14.5;
        at[2] = 10.5;
        assertNull(AiBunkerBase.slitFor(staff, l, LEVEL, bot, c, 100, Vec3d::new));
        // the foe out of the building, or lost too long ago: none
        at[2] = 5.5;
        c.x = 30;
        assertNull(AiBunkerBase.slitFor(staff, l, LEVEL, bot, c, 100, Vec3d::new));
        c.x = 6.5;
        c.state = TargetMemory.State.LOST;
        c.lostTick = 100 - AiBunkerBase.KNOWN - 1;
        // (even were the cell MIN_VALUE stands for one of its rooms)
        roomOf.put(Long.MIN_VALUE, 0);
        assertNull(AiBunkerBase.slitFor(staff, l, LEVEL, bot, c, 100, Vec3d::new));
    }

    @Test
    void theDistanceAsTheGames() {
        at[0] = 1.25;
        at[1] = -3;
        at[2] = 7.5;
        double dx = 1.25 - 4, dy = -3 - 0.1, dz = 7.5 - -2;
        assertEquals(dx * dx + dy * dy + dz * dz, AiBunkerBase.distanceToSqr(bot.body, 4, 0.1, -2));
    }
}
