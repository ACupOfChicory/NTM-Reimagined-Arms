package acup.ntmarms.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.PosLong;
import acup.ntmarms.Vec3d;
import acup.ntmarms.host.Body;
import acup.ntmarms.host.EntityView;

// An entry into a room after a target lost in it (AiEntryBase, N10), on hand-made ground: the way in and its places
// (make), the places moved out of the room's sight and kept for the plan (hide), whether a grenade goes into a room
// fought in (fragFought), the level's entries by side and target (find), who is spared, the room one going in waits
// for a foe in (primed).
class AiEntryBaseTest {
    static final byte STONE = Voxel.of(Voxel.SOLID, true, 2, false, false, false);
    private static final Object LEVEL = new Object();

    /** sections 0..w-1 across x and z at sy 0, stone below (sy -1), air above; blocks set by the test */
    static final class Grid implements CellSource {
        final int w;
        final Map<Long, byte[]> blocks = new HashMap<>();
        final Map<Long, SectionCells> cells = new HashMap<>();

        Grid(int w) {
            this.w = w;
            for (int sx = 0; sx < w; sx++)
                for (int sz = 0; sz < w; sz++) {
                    blocks.put(PosLong.section(sx, 0, sz), new byte[SectionSnapshot.SIZE]);
                    byte[] stone = new byte[SectionSnapshot.SIZE];
                    Arrays.fill(stone, STONE);
                    blocks.put(PosLong.section(sx, -1, sz), stone);
                }
        }

        void set(int x, int y, int z, byte v) {
            blocks.get(PosLong.section(x >> 4, y >> 4, z >> 4))[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)] = v;
        }

        Grid build() {
            cells.clear();
            for (int sx = 0; sx < w; sx++)
                for (int sz = 0; sz < w; sz++)
                    for (int sy = -1; sy <= 0; sy++) {
                        SectionSnapshot[] around = new SectionSnapshot[27];
                        for (int dx = -1; dx <= 1; dx++)
                            for (int dy = -1; dy <= 1; dy++)
                                for (int dz = -1; dz <= 1; dz++) {
                                    byte[] b = blocks.get(PosLong.section(sx + dx, sy + dy, sz + dz));
                                    around[CellBuilder.index(dx, dy, dz)] = b != null ? SectionSnapshot.of(0, 0, b.clone()) : sy + dy > 0 ? SectionSnapshot.air(0, 0) : null;
                                }
                        long key = PosLong.section(sx, sy, sz);
                        cells.put(key, CellBuilder.build(around, key, 1));
                    }
            return this;
        }

        @Override
        public SectionCells cells(long key) {
            return cells.get(key);
        }

        @Override
        public byte voxel(int x, int y, int z) {
            byte[] b = blocks.get(PosLong.section(x >> 4, y >> 4, z >> 4));
            if (b == null) return y >= 16 ? Voxel.AIR : Voxel.UNKNOWN;
            return b[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)];
        }
    }

    /** walls three high round x0..x1, z0..z1 and a roof over it all */
    static void box(Grid g, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean wall = x == x0 || x == x1 || z == z0 || z == z1;
                if (wall) for (int y = 0; y < 3; y++) g.set(x, y, z, STONE);
                g.set(x, 3, z, STONE);
            }
    }

    static void hole(Grid g, int x, int z) {
        g.set(x, 0, z, Voxel.AIR);
        g.set(x, 1, z, Voxel.AIR);
    }

    static long at(int x, int z) {
        return PosLong.block(x, 0, z);
    }

    /** a house: inside x 5..9, z 5..9; a doorway south at (7, 10) */
    static Grid house() {
        Grid g = new Grid(2);
        box(g, 4, 4, 10, 10);
        hole(g, 7, 10);
        return g;
    }

    // the version: its map and voxels the test's ground; its living a list; its vectors Vec3d
    private Grid grid = house().build();
    private boolean hidden;
    /** core's fates (the stands' words), from none for each test */
    private final List<String> fates = AiEntryBase.fates;

    {
        fates.clear();
    }
    private final List<Body> living = new ArrayList<>();
    private int views;

    private final EntityView view = (EntityView) Proxy.newProxyInstance(EntityView.class.getClassLoader(), new Class<?>[] {EntityView.class}, (p, m, a) -> {
        if (!m.getName().equals("near")) throw new AssertionError(m.getName());
        views++;
        assertEquals(EntityView.LIVING, a[0]);
        double x0 = (Double) a[1], y0 = (Double) a[2], z0 = (Double) a[3], x1 = (Double) a[4], y1 = (Double) a[5], z1 = (Double) a[6];
        Body[] out = (Body[]) a[7];
        List<Body> in = new ArrayList<>();
        for (Body b : living) if (b.x() >= x0 && b.x() <= x1 && b.y() >= y0 && b.y() <= y1 && b.z() >= z0 && b.z() <= z1) in.add(b);
        if (in.size() > out.length) return -in.size();
        for (int i = 0; i < in.size(); i++) out[i] = in.get(i);
        return in.size();
    });

    private final AiEntryBase.Staff<Vec3d> staff = new AiEntryBase.Staff<>() {
        @Override
        public CellSource map(Object level) {
            assertSame(LEVEL, level);
            return grid;
        }

        @Override
        public VoxelRay.Source voxels(Object level) {
            assertSame(LEVEL, level);
            return grid::voxel;
        }

        @Override
        public EntityView entities(Object level) {
            assertSame(LEVEL, level);
            return view;
        }

        @Override public AiGrenadesBase.Vectors<Vec3d> vectors() { return AiGrenadesBaseTest.VECTORS; }
        @Override public Vec3d zero() { return Vec3d.ZERO; }
        @Override public boolean hidden() { return hidden; }
        @Override public boolean sliceOn() { return false; }
        @Override public boolean fragOn() { throw new AssertionError(); }
        @Override public boolean powder() { throw new AssertionError(); }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3d> planStick(Object level, double x, double eye, double z, Vec3d at, java.util.function.Predicate<Vec3d> safe) {
            throw new AssertionError();
        }
        @Override public void go(AiBotBase bot, long cell, double radius, PathSearch.Cost costs) { throw new AssertionError("go"); }
        @Override public void goOut(AiBotBase bot, long front, double ox, double oz) { throw new AssertionError("goOut"); }
        @Override public void halt(AiBotBase bot) { throw new AssertionError("halt"); }
        @Override public void open(Object level, AiBotBase bot, long cell) { throw new AssertionError("open"); }
        @Override public Body threwInto(Object s, AiBotBase bot, Object level, AiGrenadesBase.Throw<Vec3d> t, boolean powder, long tick) { throw new AssertionError("threwInto"); }
        @Override public void stack(AiBotBase bot, long until) { throw new AssertionError("stack"); }
        @Override public void creep(AiBotBase bot, long cell) { throw new AssertionError("creep"); }
    };

    /** a body: its id, place, team; alive, a villager, an owner's, named; a stand's target */
    private static final class Who {
        double x, y, z;
        @Nullable String team;
        boolean alive = true, villager, owned, named, target;
    }

    private final Map<Body, Who> who = new HashMap<>();

    private Body body(int id, double x, double y, double z, @Nullable String team) {
        Who w = new Who();
        w.x = x;
        w.y = y;
        w.z = z;
        w.team = team;
        Body b = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "id" -> id;
            case "x" -> w.x;
            case "y" -> w.y;
            case "z" -> w.z;
            case "level" -> LEVEL;
            case "team" -> w.team;
            case "alive" -> w.alive;
            case "player" -> false;
            case "tagged" -> w.target && AiTeamsBase.TARGET_TAG.equals(a[0]);
            case "villager" -> w.villager;
            case "ownerReferenced" -> w.owned;
            case "customNamed" -> w.named;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> "body " + id;
            default -> throw new AssertionError(m.getName());
        });
        who.put(b, w);
        return b;
    }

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
        @Override public acup.ntmarms.host.WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private final AiBotsBase.PerLevelBase<Bot> bots = new AiBotsBase.PerLevelBase<>();

    /** an AI mob of the level (a fighter, of its team's side) */
    private Bot bot(int id, double x, double z, String team) {
        Bot b = new Bot(body(id, x, 0, z, team));
        bots.bots.put(id, b);
        AiBotsBase.LEVELS.put(LEVEL, bots);
        return b;
    }

    private final Bot me = bot(1, 7.5, 14.5, "red");

    @AfterEach
    void forget() {
        AiEntryBase.forget(LEVEL);
        AiBotsBase.LEVELS.remove(LEVEL);
    }

    private static TargetMemory.Contact lost(int id, int x, int z, boolean place) {
        TargetMemory.Contact c = new TargetMemory.Contact(id);
        c.x = c.lostX = x + 0.5;
        c.y = c.lostY = 0;
        c.z = c.lostZ = z + 0.5;
        c.place = place;
        return c;
    }

    private AiEntryBase.Op<Bot, Vec3d> make(int x, int z) {
        return AiEntryBase.make(staff, LEVEL, me, at(x, z), 50);
    }

    private static Vec3d mid(long cell, double up) {
        return new Vec3d(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + up, PosLong.blockZ(cell) + 0.5);
    }

    @Test
    void theWayInItsPlacesTheAimAndTheDoor() {
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        assertNotNull(op.plan);
        AiRooms.Way w = op.way;
        assertNotNull(w);
        assertEquals(1, w.width);
        assertEquals(op.plan.room(at(7, 6)), op.room);
        assertEquals(50, op.made);
        assertEquals(50, op.phaseAt);
        assertEquals(50 + AiEntryBase.AGAIN, op.nextPlan);
        assertEquals(at(7, 6), op.lost);
        assertArrayEquals(w.beside(w.other(op.room)), op.slots);
        assertArrayEquals(w.beside(op.room), op.inner);
        // the door: the opening's cell, 1.1 up; the aim DEEP cells straight in from it, on the floor
        assertEquals(new Vec3d(7.5, 1.1, 10.5), op.door);
        assertEquals(new Vec3d(7.5, 0.0, 6.5), op.aim);
        assertEquals(w.front(op.room), op.front);
        // the hand a quarter to the right of the middle, facing north into the room: west; the other a negative zero
        assertEquals(-0.25, op.offX);
        assertEquals(Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits(op.offZ));
        // a place by each side of the way, and one more behind each where the wall goes on
        assertEquals(2 * op.slots.length, op.places.size());
        for (int i = 0; i < op.slots.length; i++) assertEquals(op.slots[i], op.places.get(i)[0]);
        assertEquals(List.of(), fates);
        assertSame(PathSearch.Cost.NONE, op.exposed);
    }

    @Test
    void aRoomShallowerThanTheAimGoesTheAimAtItsBackWall() {
        grid = new Grid(2);
        box(grid, 4, 4, 10, 7);
        hole(grid, 7, 7);
        grid.build();
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 5);
        // two deep: the aim at the second, then out of the room
        assertEquals(new Vec3d(7.5, 0.0, 5.5), op.aim);
    }

    @Test
    void noPlanOutsideOrNoWayAWayTooWide() {
        // in the open: no plan, the op as made
        AiEntryBase.Op<Bot, Vec3d> op = make(20, 20);
        assertNull(op.plan);
        assertNull(op.way);
        assertEquals(AiRooms.OUTSIDE, op.room);
        assertSame(Vec3d.ZERO, op.aim);
        assertSame(Vec3d.ZERO, op.door);
        // an opening three wide: no way in
        grid = new Grid(2);
        box(grid, 4, 4, 10, 10);
        for (int x = 6; x <= 8; x++) hole(grid, x, 10);
        grid.build();
        op = make(7, 6);
        assertNull(op.way);
        assertNull(op.plan);
        assertEquals(AiRooms.OUTSIDE, op.room);
        assertEquals(-1L, op.slots.length - 1L);
    }

    @Test
    void theNearestWayInToIt() {
        grid = new Grid(2);
        box(grid, 4, 4, 10, 10);
        hole(grid, 7, 10);
        hole(grid, 7, 4);
        grid.build();
        AiEntryBase.Op<Bot, Vec3d> south = make(7, 7);
        who.get(me.body).z = 0.5;
        AiEntryBase.Op<Bot, Vec3d> north = make(7, 7);
        assertNotSame(south.way, north.way);
        assertEquals(new Vec3d(7.5, 1.1, 10.5), south.door);
        assertEquals(new Vec3d(7.5, 1.1, 4.5), north.door);
    }

    @Test
    void roundATrenchesTurnTheHandAtTheMiddleTheAimStraightOnFromTheTurn() {
        // ground two high; a trench two wide: x 5..13 at z 5..6, the turn x 12..13 at z 5..6, then z 7..15 at x 12..13
        grid = new Grid(2);
        for (int x = 2; x <= 29; x++) for (int z = 2; z <= 29; z++) for (int y = 0; y < 2; y++) grid.set(x, y, z, STONE);
        for (int x = 5; x <= 13; x++) for (int z = 5; z <= 6; z++) hole(grid, x, z);
        for (int z = 7; z <= 15; z++) for (int x = 12; x <= 13; x++) hole(grid, x, z);
        grid.build();
        // into the stretch south, from the other: thrown from the turn's cell (12, 6), DEEP cells on south
        who.get(me.body).x = 7.5;
        who.get(me.body).z = 5.5;
        AiEntryBase.Op<Bot, Vec3d> op = make(13, 12);
        assertTrue(op.way.turn >= 0);
        assertEquals(at(12, 6), op.front);
        assertEquals(Dirs.S, op.way.in(op.room));
        assertEquals(new Vec3d(12.5, 0.0, 10.5), op.aim);
        assertEquals(0.0, op.offX);
        assertEquals(0.0, op.offZ);
        // into the stretch west, from the south one: the same cell, DEEP cells on west
        who.get(me.body).x = 13.5;
        who.get(me.body).z = 12.5;
        op = make(7, 5);
        assertEquals(at(12, 6), op.front);
        assertEquals(Dirs.W, op.way.in(op.room));
        assertEquals(new Vec3d(8.5, 0.0, 6.5), op.aim);
    }

    /** the house with its doorway two wide, (7, 10) and (8, 10): the cells flush with the wall beside it seen from the room */
    private void wideDoor() {
        grid = new Grid(2);
        box(grid, 4, 4, 10, 10);
        hole(grid, 7, 10);
        hole(grid, 8, 10);
        grid.build();
    }

    @Test
    void besideADoorwayTwoWideThePlacesGoOnAlongTheWallOutOfSight() {
        wideDoor();
        hidden = true;
        int moved = AiEntryBase.stackMoved, seen = AiEntryBase.stackSeen;
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        assertEquals(2, op.way.width);
        assertEquals(List.of("stack: 5 11 seen by 0; 10 11 seen by 0; 4 11 seen by 0; before the opening dear 37"), fates);
        assertEquals(3, AiEntryBase.stackMoved - moved);
        assertEquals(0, AiEntryBase.stackSeen - seen);
        // each with a cell of its own behind it to step back to for the grenade
        assertArrayEquals(new long[] {at(5, 11), at(4, 11)}, op.places.get(0));
        assertArrayEquals(new long[] {at(10, 11), at(11, 11)}, op.places.get(1));
        assertArrayEquals(new long[] {at(4, 11), at(3, 11)}, op.places.get(2));
        // the cells before the opening the room sees: dear, those of the room or where none stands not
        assertNotSame(PathSearch.Cost.NONE, op.exposed);
        assertEquals(AiEntryBase.EXPOSED_COST, op.exposed.extra(7, 0, 12));
        assertEquals(0F, op.exposed.extra(7, 1, 12));
        assertEquals(0F, op.exposed.extra(7, 0, 8));
    }

    @Test
    void aPlaceTakenAlreadyWithNoCellOnStaysAndOneBehindAnothersStepsBackToItsOwn() {
        wideDoor();
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        // one seen beside the opening, on to the next out of sight; the cell behind that another's: it steps back to its own
        AiEntryBase.Op<Bot, Vec3d> two = new AiEntryBase.Op<>(Vec3d.ZERO);
        two.front = 1;
        two.places.add(new long[] {at(6, 11), at(5, 11)});
        two.places.add(new long[] {at(4, 11), at(4, 11)});
        AiEntryBase.hide(staff, two, LEVEL, op.plan, op.way, op.room);
        assertArrayEquals(new long[] {at(5, 11), at(5, 11)}, two.places.get(0));
        assertArrayEquals(new long[] {at(4, 11), at(4, 11)}, two.places.get(1));
        // one out of sight, twice: the first keeps it, the second finds it taken, the next cell on a wall: it stays
        grid.set(3, 0, 11, STONE);
        grid.build();
        AiEntryBase.Op<Bot, Vec3d> same = new AiEntryBase.Op<>(Vec3d.ZERO);
        same.front = 2;
        same.places.add(new long[] {at(4, 11), at(4, 11)});
        same.places.add(new long[] {at(4, 11), at(4, 11)});
        AiEntryBase.hide(staff, same, LEVEL, op.plan, op.way, op.room);
        assertArrayEquals(new long[] {at(4, 11), at(4, 11)}, same.places.get(0));
        assertArrayEquals(new long[] {at(4, 11), at(4, 11)}, same.places.get(1));
    }

    @Test
    void hiddenPlacesWeighedOnceKeptForThePlanAndRoom() {
        hidden = true;
        int moved = AiEntryBase.stackMoved;
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        assertEquals(1, fates.size());
        assertTrue(fates.get(0).startsWith("stack:"), fates.get(0));
        assertEquals(moved, AiEntryBase.stackMoved);
        // the same plan, way and room again: the places as kept, not weighed again (no fate)
        AiEntryBase.Op<Bot, Vec3d> again = new AiEntryBase.Op<>(Vec3d.ZERO);
        for (long[] pl : make7places(op)) again.places.add(pl);
        // (make weighs them before it sets its front: kept by the room, under the front's MIN_VALUE)
        AiEntryBase.hide(staff, again, LEVEL, op.plan, op.way, op.room);
        assertEquals(1, fates.size());
        assertEquals(op.places.size(), again.places.size());
        for (int i = 0; i < op.places.size(); i++) {
            assertArrayEquals(op.places.get(i), again.places.get(i));
            assertNotSame(op.places.get(i), again.places.get(i));
        }
        assertSame(op.exposed, again.exposed);
        // what one does to its places is its own: the kept ones as they were
        again.places.get(0)[0] = 0;
        AiEntryBase.Op<Bot, Vec3d> third = new AiEntryBase.Op<>(Vec3d.ZERO);
        for (long[] pl : make7places(op)) third.places.add(pl);
        AiEntryBase.hide(staff, third, LEVEL, op.plan, op.way, op.room);
        for (int i = 0; i < op.places.size(); i++) assertArrayEquals(op.places.get(i), third.places.get(i));
        // another count of places: weighed anew
        AiEntryBase.Op<Bot, Vec3d> fewer = new AiEntryBase.Op<>(Vec3d.ZERO);
        fewer.places.add(new long[] {op.slots[0], op.slots[0]});
        AiEntryBase.hide(staff, fewer, LEVEL, op.plan, op.way, op.room);
        assertEquals(2, fates.size());
    }

    /** the places as make lays them before hide (slots and the ones behind) */
    private static List<long[]> make7places(AiEntryBase.Op<?, ?> op) {
        AiRooms.Way w = op.way;
        long[] far = w.far(w.other(op.room)), far2 = w.far2(w.other(op.room));
        List<long[]> out = new ArrayList<>();
        for (int i = 0; i < op.slots.length; i++) out.add(new long[] {op.slots[i], far[i]});
        for (int i = 0; i < op.slots.length; i++)
            if (far[i] != op.slots[i] && far2[i] != far[i]) out.add(new long[] {far[i], far2[i]});
        return out;
    }

    @Test
    void outBeforeTheOpeningOnUpToStackOutCellsNoneInAnothersLineToIt() {
        wideDoor();
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        long[] cells = op.plan.cells()[op.room];
        // the room sees (7, 12) 17 times, (6, 12) 9, (5, 12) once, (4, 12) none: on three cells west to it
        assertEquals(17, AiEntryBase.seen(grid::voxel, cells, at(7, 12)));
        assertEquals(1, AiEntryBase.seen(grid::voxel, cells, at(5, 12)));
        assertEquals(0, AiEntryBase.seen(grid::voxel, cells, at(4, 12)));
        AiEntryBase.Op<Bot, Vec3d> one = new AiEntryBase.Op<>(Vec3d.ZERO);
        one.front = 10;
        one.places.add(new long[] {at(7, 12), at(6, 12)});
        AiEntryBase.hide(staff, one, LEVEL, op.plan, op.way, op.room);
        assertArrayEquals(new long[] {at(4, 12), at(3, 12)}, one.places.get(0));
        // one gone on from (5, 13) to (2, 13) first: (5, 12), (4, 12) and (3, 12) stand in its line to the opening, the
        // other stops at (6, 12)
        AiEntryBase.Op<Bot, Vec3d> two = new AiEntryBase.Op<>(Vec3d.ZERO);
        two.front = 11;
        two.places.add(new long[] {at(5, 13), at(5, 13)});
        two.places.add(new long[] {at(7, 12), at(6, 12)});
        AiEntryBase.hide(staff, two, LEVEL, op.plan, op.way, op.room);
        assertArrayEquals(new long[] {at(2, 13), at(1, 13)}, two.places.get(0));
        assertArrayEquals(new long[] {at(6, 12), at(5, 12)}, two.places.get(1));
    }

    @Test
    void sparedAreVillagersPetsAndTheNamedNoFighters() {
        Body cow = body(10, 0, 0, 0, null);
        assertFalse(AiEntryBase.spared(cow));
        who.get(cow).villager = true;
        assertTrue(AiEntryBase.spared(cow));
        who.get(cow).villager = false;
        who.get(cow).owned = true;
        assertTrue(AiEntryBase.spared(cow));
        who.get(cow).owned = false;
        who.get(cow).named = true;
        assertTrue(AiEntryBase.spared(cow));
        // a fighter is none: an AI mob, a stand's target
        who.get(cow).target = true;
        assertFalse(AiEntryBase.spared(cow));
        Bot named = bot(11, 0, 0, "blue");
        who.get(named.body).named = true;
        assertFalse(AiEntryBase.spared(named.body));
    }

    @Test
    void aGrenadeIntoARoomFoughtInNoneWithItsSideOrTheSparedInOrByIt() {
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        long lost = at(7, 6);
        assertTrue(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        // a foe in there, a cow by it: as before
        Bot foe = bot(20, 7.5, 7.5, "blue");
        living.add(foe.body);
        living.add(body(21, 7.5, 0, 5.5, null));
        assertTrue(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        // one of its side in the room: none
        Bot mate = bot(22, 8.5, 8.5, "red");
        living.add(mate.body);
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        // dead: as none
        who.get(mate.body).alive = false;
        assertTrue(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        // a named one out of the room behind its wall, within FOUGHT_OWN of where the foe fell: none
        Body named = body(23, 7.5, 0, 3.5, null);
        who.get(named).named = true;
        living.add(named);
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        // just past FOUGHT_OWN (the distance with its height): as before
        who.get(named).z = 6.5 - Math.sqrt(16.0 - 0.25 * 0.25) - 1e-9;
        who.get(named).y = 0.25;
        who.get(named).x = 7.5;
        assertTrue(Math.sqrt(0.25 * 0.25 + (6.5 - who.get(named).z) * (6.5 - who.get(named).z)) > 4);
        assertTrue(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        who.get(named).z += 2e-9;
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        // exactly FOUGHT_OWN off where it fell (on its floor): none
        who.get(named).x = 7.5;
        who.get(named).y = 0;
        who.get(named).z = 2.5;
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        // under it, out of the room, within reach: none (the box asked for goes r down too)
        who.get(named).y = -3;
        who.get(named).z = 6.5;
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        living.remove(named);
        // one of its side in the room more than FOUGHT_OWN from where the foe fell: none, being in it
        Bot corner = bot(25, 5.5, 9.5, "red");
        living.add(corner.body);
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, at(7, 5)));
        living.remove(corner.body);
        // one of the entry there: as before
        Bot member = bot(24, 7.5, 3.5, "red");
        living.add(member.body);
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
        op.members.add(member);
        assertTrue(AiEntryBase.fragFought(staff, op, LEVEL, me, lost));
    }

    @Test
    void aRoomTooBigOrTooWideForTheBurstNoGrenade() {
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        AiEntryBase.Op<Bot, Vec3d> none = new AiEntryBase.Op<>(Vec3d.ZERO);
        assertFalse(AiEntryBase.fragFought(staff, none, LEVEL, me, at(7, 6)));
        // its far cell more than FOUGHT_REACH from the aim, flat (hypot of x and z)
        op.aim = new Vec3d(7.5, 50, 0.0);
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, at(7, 6)));
        assertEquals(0, views);
        // a room past FOUGHT_CELLS
        grid = new Grid(2);
        box(grid, 2, 2, 12, 12);
        hole(grid, 7, 12);
        grid.build();
        AiEntryBase.Op<Bot, Vec3d> big = make(7, 7);
        assertEquals(81, big.plan.size[big.room]);
        // (its every cell within FOUGHT_REACH of its middle: too big all the same)
        big.aim = new Vec3d(7.5, 0, 7.5);
        assertFalse(AiEntryBase.fragFought(staff, big, LEVEL, me, at(7, 7)));
        assertEquals(0, views);
    }

    @Test
    void aRoomTooBigToWeighWhatItSeesItsPlacesAsMade() {
        grid = new Grid(2);
        box(grid, 2, 2, 14, 14);
        hole(grid, 8, 14);
        grid.build();
        hidden = true;
        AiEntryBase.Op<Bot, Vec3d> op = make(8, 8);
        assertEquals(List.of("stack: the room too big to weigh what it sees (121 cells)"), fates);
        assertSame(PathSearch.Cost.NONE, op.exposed);
        assertEquals(make7places(op).size(), op.places.size());
        for (int i = 0; i < op.places.size(); i++) assertArrayEquals(make7places(op).get(i), op.places.get(i));
    }

    @Test
    void manyNearTheBufferGrowsAndIsEmptiedAfter() {
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 6);
        for (int i = 0; i < 40; i++) living.add(body(100 + i, 7.5, 0, 0.5, null));
        assertTrue(AiEntryBase.fragFought(staff, op, LEVEL, me, at(7, 6)));
        assertEquals(2, views);
        assertTrue(near().length >= 41);
        Bot mate = bot(30, 7.5, 7.5, "red");
        living.add(mate.body);
        assertFalse(AiEntryBase.fragFought(staff, op, LEVEL, me, at(7, 6)));
        for (Body b : near()) assertNull(b);
    }

    private static Body[] near() {
        try {
            java.lang.reflect.Field f = AiEntryBase.class.getDeclaredField("NEAR");
            f.setAccessible(true);
            return (Body[]) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void findMakesSharesKeepsAndMakesAnew() {
        Map<Long, AiEntryBase.Op<Bot, Vec3d>> ops;
        TargetMemory.Contact a = lost(5, 7, 6, false);
        AiEntryBase.Op<Bot, Vec3d> op = AiEntryBase.find(staff, me, LEVEL, a, 100);
        assertEquals(100, op.made);
        assertEquals("red".hashCode(), op.team);
        assertEquals(100, op.liveAt);
        assertEquals(Long.MIN_VALUE, op.funnelAt);
        // the same target: the same entry
        a.mateDown = 7;
        assertSame(op, AiEntryBase.find(staff, me, LEVEL, a, 101));
        assertEquals(101, op.liveAt);
        assertEquals(101, op.funnelAt);
        // another target in the same room: the same entry, by its own key too
        TargetMemory.Contact b = lost(6, 8, 8, false);
        assertSame(op, AiEntryBase.find(staff, me, LEVEL, b, 102));
        ops = AiEntryBase.ops(LEVEL);
        assertEquals(2, ops.size());
        assertSame(op, ops.get(AiEntryBase.key(me, b)));
        // another side: its own
        Bot blue = bot(40, 7.5, 14.5, "blue");
        AiEntryBase.Op<Bot, Vec3d> theirs = AiEntryBase.find(staff, blue, LEVEL, lost(5, 7, 6, false), 103);
        assertNotSame(op, theirs);
        // gone in: a new one for a new target there
        op.phase = AiEntryBase.GO;
        AiEntryBase.Op<Bot, Vec3d> anew = AiEntryBase.find(staff, me, LEVEL, lost(7, 7, 7, false), 104);
        assertNotSame(op, anew);
        // the target moved to another room... none here: out of the room, kept till nextPlan, then made anew (stack or over)
        a.lostZ = 20.5;
        a.placedTick = 105;
        assertSame(op, AiEntryBase.find(staff, me, LEVEL, a, op.nextPlan - 1));
        op.phase = AiEntryBase.OVER;
        AiEntryBase.Op<Bot, Vec3d> moved = AiEntryBase.find(staff, me, LEVEL, a, op.nextPlan);
        assertNotSame(op, moved);
        assertNull(moved.plan);
        // ENTRY_MAX on: made anew
        AiEntryBase.Op<Bot, Vec3d> old = AiEntryBase.find(staff, me, LEVEL, b, 102 + AiEntryBase.ENTRY_MAX + 1);
        assertNotSame(op, old);
        assertEquals(List.of(), fates);
    }

    /** a foe of this bot's in sight at x z, then out of it at the tick */
    private static TargetMemory.Contact sawAndLost(Bot by, int id, double x, double z, long tick) {
        by.memory.look();
        TargetMemory.Contact c = by.memory.seen(id, x + 0.5, 0, z + 0.5, tick - 2, 0);
        c.state = TargetMemory.State.VISIBLE;
        by.memory.look();
        by.memory.endLook(tick);
        assertEquals(TargetMemory.State.LOST, c.state);
        return c;
    }

    @Test
    void twoWhoLostItInTwoPlacesKeepOneEntry() {
        Bot mate = bot(30, 7.5, 16.5, "red");
        // one lost it in the room, the other in the yard
        TargetMemory.Contact mine = sawAndLost(me, 5, 7, 6, 99), theirs = sawAndLost(mate, 5, 7, 20, 99);
        AiEntryBase.Op<Bot, Vec3d> op = AiEntryBase.find(staff, me, LEVEL, mine, 100);
        assertNotNull(op.way);
        for (long t = 101; t < 100 + 4 * AiEntryBase.AGAIN; t++) {
            assertSame(op, AiEntryBase.find(staff, mate, LEVEL, theirs, t), "the mate's at " + t);
            assertSame(op, AiEntryBase.find(staff, me, LEVEL, mine, t), "at " + t);
        }
        // a search kept going (a long way round) is no new loss
        mate.memory.keep(theirs, 3000);
        assertSame(op, AiEntryBase.find(staff, mate, LEVEL, theirs, 500));
        // seen again and lost elsewhere: that is news, the entry made anew, once
        theirs = sawAndLost(mate, 5, 7, 22, 510);
        AiEntryBase.Op<Bot, Vec3d> anew = AiEntryBase.find(staff, mate, LEVEL, theirs, 511);
        assertNotSame(op, anew);
        for (long t = 512; t < 512 + 4 * AiEntryBase.AGAIN; t++) {
            assertSame(anew, AiEntryBase.find(staff, me, LEVEL, mine, t), "anew at " + t);
            assertSame(anew, AiEntryBase.find(staff, mate, LEVEL, theirs, t), "anew, the mate's at " + t);
        }
    }

    /** the test's staff, with its grenade setting and its map's fault as given */
    @SuppressWarnings("unchecked")
    private AiEntryBase.Staff<Vec3d> staff(boolean frag, boolean mapFails) {
        return (AiEntryBase.Staff<Vec3d>) Proxy.newProxyInstance(AiEntryBase.Staff.class.getClassLoader(), new Class<?>[] {AiEntryBase.Staff.class},
                (p, m, a) -> switch (m.getName()) {
                    case "fragOn" -> frag;
                    case "map" -> {
                        if (mapFails) throw new IllegalStateException("a map that fails");
                        yield staff.map(a[0]);
                    }
                    default -> {
                        try {
                            yield m.invoke(staff, a);
                        } catch (java.lang.reflect.InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }
                });
    }

    @Test
    void theVersionsAsksAWayInARoomWithAGrenadeAndAFault() {
        TargetMemory.Contact a = lost(5, 7, 6, false);
        assertEquals("-", AiEntryBase.describe(LEVEL, me));
        assertTrue(AiEntryBase.wayIn(staff, me, LEVEL, a, 100));
        AiEntryBase.Op<Bot, Vec3d> op = AiEntryBase.find(staff, me, LEVEL, a, 100);
        assertFalse(AiEntryBase.roomed(staff(false, false), me, LEVEL, a, 100), "no grenades by the settings");
        me.grenades = 0;
        assertFalse(AiEntryBase.roomed(staff(true, false), me, LEVEL, a, 100), "none to throw");
        Bot other = bot(41, 7.5, 13.5, "red");
        other.grenades = 1;
        op.members.add(other);
        assertTrue(AiEntryBase.roomed(staff(true, false), me, LEVEL, a, 100), "another of it has one");
        op.members.remove(other);
        me.grenades = 1;
        assertTrue(AiEntryBase.roomed(staff(true, false), me, LEVEL, a, 100));
        op.members.add(me);
        assertTrue(AiEntryBase.describe(LEVEL, me).startsWith("entry[phase " + op.phase + " at " + op.phaseAt + ", #0 of 1, grenade -1"), AiEntryBase.describe(LEVEL, me));
        op.phase = AiEntryBase.GO;
        assertFalse(AiEntryBase.roomed(staff(true, false), me, LEVEL, a, 100), "gone in already");
        assertTrue(AiEntryBase.wayIn(staff, me, LEVEL, a, 100));
        op.phase = AiEntryBase.OVER;
        assertFalse(AiEntryBase.wayIn(staff, me, LEVEL, a, 100), "over");
        // a fault: the entry put aside, the soldier searches as before
        TargetMemory.Contact b = lost(9, 7, 7, false);
        AiEntryBase.forget(LEVEL);
        assertNull(AiEntryBase.search(staff(true, true), new Object(), me, LEVEL, b, 200));
        AiEntryBase.Op<Bot, Vec3d> none = AiEntryBase.<Bot, Vec3d>ops(LEVEL).get(AiEntryBase.key(me, b));
        assertNotNull(none);
        assertNull(none.plan);
        assertEquals(200 + AiEntryBase.AGAIN, none.nextPlan);
        assertFalse(AiEntryBase.wayIn(staff, me, LEVEL, b, 201), "put aside: no way in for a while");
    }

    @Test
    void theSettingsFlagsAndTheRoomGoneIntoOnlyOnAServersLevel() {
        try {
            assertTrue(AiEntryBase.entryOn());
            assertTrue(AiEntryBase.fragOn(true));
            assertFalse(AiEntryBase.fragOn(false), "the AI's grenades off");
            assertTrue(AiEntryBase.sliceOn());
            assertTrue(AiEntryBase.hidden());
            assertFalse(AiEntryBase.powder(), "he by default");
            AiEntryBase.slice = false;
            assertFalse(AiEntryBase.sliceOn());
            AiEntryBase.frag = false;
            assertFalse(AiEntryBase.fragOn(true));
            assertNull(AiEntryBase.primedNow(null, me, 100), "no server's level");
            AiEntryBase.primedOn = false;
            assertNull(AiEntryBase.primedNow(LEVEL, me, 100));
            AiEntryBase.primedOn = true;
            AiEntryBase.on = false;
            assertFalse(AiEntryBase.entryOn());
            assertNull(AiEntryBase.primedNow(LEVEL, me, 100), "the entry off");
            AiEntryBase.on = true;
            // on, and no entry under way: none (core's primed)
            assertNull(AiEntryBase.primedNow(LEVEL, me, 100));
        } finally {
            AiEntryBase.on = AiEntryBase.frag = AiEntryBase.slice = AiEntryBase.primedOn = true;
        }
    }

    @Test
    void anEntryLastsEntryMaxTicksAndIsSharedOnlyThatLong() {
        TargetMemory.Contact a = lost(5, 7, 6, false);
        AiEntryBase.Op<Bot, Vec3d> op = AiEntryBase.find(staff, me, LEVEL, a, 100);
        assertSame(op, AiEntryBase.find(staff, me, LEVEL, a, 100 + AiEntryBase.ENTRY_MAX));
        AiEntryBase.Op<Bot, Vec3d> anew = AiEntryBase.find(staff, me, LEVEL, a, 101 + AiEntryBase.ENTRY_MAX);
        assertNotSame(op, anew);
        // another target there, past ENTRY_MAX of the old one (still stacking under another key): not shared with it
        AiEntryBase.<Bot, Vec3d>opsMade(LEVEL).put(-1L, op);
        AiEntryBase.opsMade(LEVEL).remove(AiEntryBase.key(me, a));
        AiEntryBase.Op<Bot, Vec3d> b = AiEntryBase.find(staff, me, LEVEL, lost(6, 8, 8, false), 101 + AiEntryBase.ENTRY_MAX);
        assertNotSame(op, b);
    }

    @Test
    void anotherWayInIsAnotherEntry() {
        grid = new Grid(2);
        box(grid, 4, 4, 10, 10);
        hole(grid, 7, 10);
        hole(grid, 7, 4);
        grid.build();
        AiEntryBase.Op<Bot, Vec3d> south = AiEntryBase.find(staff, me, LEVEL, lost(5, 7, 7, false), 100);
        who.get(me.body).z = 0.5;
        AiEntryBase.Op<Bot, Vec3d> north = AiEntryBase.find(staff, me, LEVEL, lost(6, 7, 7, false), 100);
        assertNotSame(south, north);
        assertNotEquals(south.front, north.front);
    }

    @Test
    void twoWaysInAsNearTheFirstOfTheRooms() {
        grid = new Grid(2);
        box(grid, 4, 4, 10, 10);
        hole(grid, 7, 10);
        hole(grid, 7, 4);
        grid.build();
        who.get(me.body).z = 7.5;
        AiEntryBase.Op<Bot, Vec3d> op = make(7, 7);
        List<AiRooms.Way> ways = op.plan.waysOf(op.room);
        assertEquals(2, ways.size());
        double[] d = new double[2];
        for (int i = 0; i < 2; i++) {
            long o = ways.get(i).beside(ways.get(i).other(op.room))[0];
            d[i] = AiEntryBase.distanceSqr(PosLong.blockX(o) + 0.5, 0, PosLong.blockZ(o) + 0.5, 7.5, 0, 7.5);
        }
        assertEquals(d[0], d[1]);
        assertEquals(ways.get(0).cells[0], op.way.cells[0]);
    }

    @Test
    void pastSixtyFourTheOldOnesGo() {
        Map<Long, AiEntryBase.Op<Bot, Vec3d>> ops = AiEntryBase.opsMade(LEVEL);
        for (long k = 0; k < 65; k++) {
            AiEntryBase.Op<Bot, Vec3d> o = new AiEntryBase.Op<>(Vec3d.ZERO);
            o.made = k < 30 ? 0 : 900;
            ops.put(1000 + k, o);
        }
        AiEntryBase.find(staff, me, LEVEL, lost(5, 7, 6, false), 900 + AiEntryBase.ENTRY_MAX);
        // those made at 0 are past ENTRY_MAX; those at 900 are not; the new one
        assertEquals(35 + 1, ops.size());
        // 64 or fewer: none let go
        for (long k = 0; k < 28; k++) {
            AiEntryBase.Op<Bot, Vec3d> o = new AiEntryBase.Op<>(Vec3d.ZERO);
            ops.put(5000 + k, o);
        }
        assertEquals(64, ops.size());
        AiEntryBase.find(staff, me, LEVEL, lost(6, 7, 6, false), 900 + AiEntryBase.ENTRY_MAX);
        assertEquals(65, ops.size());
    }

    @Test
    void aRoomFoughtInWeighedEveryFragAgainWhileTheyStackTheFateWhenItChanges() {
        TargetMemory.Contact c = lost(5, 7, 6, true);
        AiEntryBase.Op<Bot, Vec3d> op = AiEntryBase.find(staff, me, LEVEL, c, 100);
        assertEquals(100, op.fragSeen);
        assertFalse(op.noFrag);
        assertEquals(Long.MIN_VALUE, op.liveAt);
        assertEquals(List.of("a room fought in: a grenade may go in, room cells 25"), fates);
        Bot mate = bot(22, 8.5, 8.5, "red");
        living.add(mate.body);
        AiEntryBase.find(staff, me, LEVEL, c, 100 + AiEntryBase.FRAG_AGAIN - 1);
        assertFalse(op.noFrag);
        AiEntryBase.find(staff, me, LEVEL, c, 100 + AiEntryBase.FRAG_AGAIN);
        assertTrue(op.noFrag);
        assertEquals(100 + AiEntryBase.FRAG_AGAIN, op.fragSeen);
        assertEquals("a room fought in: no grenade, room cells 25", fates.get(1));
        // the same: no fate
        AiEntryBase.find(staff, me, LEVEL, c, 100 + 2 * AiEntryBase.FRAG_AGAIN);
        assertEquals(2, fates.size());
        // past stacking: not weighed
        op.phase = AiEntryBase.SLICE;
        living.clear();
        AiEntryBase.find(staff, me, LEVEL, c, 100 + 3 * AiEntryBase.FRAG_AGAIN);
        assertTrue(op.noFrag);
        assertEquals(100 + 2 * AiEntryBase.FRAG_AGAIN, op.fragSeen);
    }

    @Test
    void primedTheRoomGoneIntoItsFirstTicksByItsOnes() {
        assertNull(AiEntryBase.primed(LEVEL, me, 10));
        AiEntryBase.Op<Bot, Vec3d> op = AiEntryBase.find(staff, me, LEVEL, lost(5, 7, 6, false), 100);
        assertNull(AiEntryBase.primed(LEVEL, me, 100));
        // one of it, not gone in yet: none
        op.members.add(me);
        op.phaseAt = 100;
        assertNull(AiEntryBase.primed(LEVEL, me, 100));
        op.members.clear();
        op.phase = AiEntryBase.GO;
        op.phaseAt = 200;
        assertNull(AiEntryBase.primed(LEVEL, me, 200));
        op.members.add(me);
        AiEntryBase.Primed p = AiEntryBase.primed(LEVEL, me, 200 + AiEntryBase.PRIMED);
        assertNotNull(p);
        assertSame(op.plan, p.plan());
        assertEquals(op.room, p.room());
        assertNull(AiEntryBase.primed(LEVEL, me, 201 + AiEntryBase.PRIMED));
        // in: its cell (y up 0.2) in the room
        Body in = body(50, 6.5, -0.2, 6.5, null), out = body(51, 7.5, 0, 11.5, null);
        assertTrue(p.in(in));
        assertFalse(p.in(out));
        who.get(in).y = -0.21;
        assertFalse(p.in(in));
    }
}
