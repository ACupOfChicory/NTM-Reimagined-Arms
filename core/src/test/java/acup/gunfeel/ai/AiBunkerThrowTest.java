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
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.EntityView;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

// A side's throw at a slit (AiBunkerBase.step, N09b): begun by the one nearest a place beside the slit, it goes there,
// works the throw out, steps out before the slit, throws, goes back, waits for the burst; and how it ends otherwise (a
// fault, its way failed, reloading, its way out failed). The version's doings are journaled by the staff below.
class AiBunkerThrowTest {
    private static final byte WALL = (byte) (Voxel.SOLID | Voxel.SIGHT);
    // a level of its own each test: the side's throws, the plans and mayPlan's tick are the level's
    private final Object level = new Object();
    // the ground: solid up to 63; a wall two thick (x 10, 11) from z 0 to 12, 64 to 66 high, a slit at 65 z 5; room 0 west of it
    private final Map<Long, Byte> set = new HashMap<>();
    private final Long2IntOpenHashMap roomOf = new Long2IntOpenHashMap();
    private final AiRooms.Plan plan;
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

    // the gunner's draws: none here
    private static final acup.gunfeel.GameRandom RANDOM = (acup.gunfeel.GameRandom) Proxy.newProxyInstance(acup.gunfeel.GameRandom.class.getClassLoader(),
            new Class<?>[] {acup.gunfeel.GameRandom.class}, (p, m, a) -> {
                throw new AssertionError(m.getName());
            });
    private final List<String> did = new ArrayList<>();
    private final double[] at = {16.5, 64, 5.5};
    private boolean arrived, failed, reloading, grenadeGone, alive = true;
    private long goal = Long.MIN_VALUE;
    private @Nullable RuntimeException fails;
    private AiGrenadesBase.@Nullable Throw<Vec3d> ready;

    private final Body grenade = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
        case "id" -> 99;
        case "y" -> 65.25;
        case "x" -> 12.0;
        case "z" -> 5.0;
        case "removed" -> grenadeGone;
        case "hashCode" -> 99;
        case "equals" -> p == a[0];
        default -> throw new AssertionError(m.getName());
    });

    private final Body body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
        case "id" -> 7;
        case "x" -> at[0];
        case "y" -> at[1];
        case "z" -> at[2];
        case "level" -> level;
        case "team" -> "a";
        case "alive" -> alive;
        case "removed" -> false;
        case "inWater" -> false;
        case "eyeHeight" -> 1.62F;
        case "height" -> 1.8F;
        case "hashCode" -> 7;
        case "equals" -> p == a[0];
        case "toString" -> "body 7";
        case "random" -> RANDOM;
        default -> throw new AssertionError(m.getName());
    });

    // one other of its side (or of another): holds and keeps
    private final double[] mateAt = {12.5, 64, 7.5};
    private String mateTeam = "a";
    private final Body mateBody = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
        case "id" -> 8;
        case "x" -> mateAt[0];
        case "y" -> mateAt[1];
        case "z" -> mateAt[2];
        case "level" -> level;
        case "team" -> mateTeam;
        case "bbHeight" -> 1.8F;
        case "random" -> RANDOM;
        case "hashCode" -> 8;
        case "equals" -> p == a[0];
        case "toString" -> "body 8";
        default -> throw new AssertionError(m.getName());
    });
    private boolean entry, hatch;

    private final AiMoverBase mover = new AiMoverBase(body) {
        @Override public boolean arrived() { return arrived; }
        @Override public boolean failed() { return failed; }
        @Override public boolean goalIs(long cell) { return goal == cell; }
    };

    private final AiGunnerBase gun = new AiGunnerBase(body, new AiAmmo(16)) {
        @Override public boolean reloading() { return reloading; }
        @Override boolean swims() { throw new AssertionError(); }
        @Override boolean lobsOnly() { throw new AssertionError(); }
        @Override boolean friendInLine() { throw new AssertionError(); }
        @Override void traceLine(boolean shoot, boolean friend) { throw new AssertionError(); }
        @Override void countSuppressHold() { throw new AssertionError(); }
        @Override boolean ownCover() { throw new AssertionError(); }
        @Override boolean recoilLying() { throw new AssertionError(); }
        @Override void leanEye(double[] out) { throw new AssertionError(); }
        @Override float[] rubberDrift() { throw new AssertionError(); }
        @Override boolean proneBlocks() { throw new AssertionError(); }
    };

    private final class Bot extends AiBotBase {
        Bot(Body b) {
            super(b, SensesTest.P);
        }

        @Override public @Nullable Object serverLevel() { return level; }
        @Override public AiGunnerBase gunner() { return gun; }
        @Override public AiMoverBase mover() { return mover; }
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
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private final Bot bot = new Bot(body), mate = new Bot(mateBody);
    private final List<String> soldier = new ArrayList<>();

    private final EntityView view = (EntityView) Proxy.newProxyInstance(EntityView.class.getClassLoader(), new Class<?>[] {EntityView.class}, (p, m, a) -> switch (m.getName()) {
        case "byId" -> (Integer) a[0] == 99 ? grenade : null;
        case "players" -> 0;
        default -> throw new AssertionError(m.getName());
    });

    private final AiBunkerBase.Throws<Bot, List<String>, Vec3d> staff = new AiBunkerBase.Throws<>() {
        @Override public CellSource map(Object l) { assertSame(level, l); return src; }
        @Override public VoxelRay.Source voxels(Object l) { assertSame(level, l); return src::voxel; }
        @Override public EntityView entities(Object l) { assertSame(level, l); return view; }
        @Override public boolean grenadesOn() { return true; }
        @Override public boolean entryGoing(Bot b, Object l) { assertSame(level, l); return entry; }
        @Override public boolean hatchGoing(Bot b) { return hatch; }
        @Override public boolean waits(Bot b) { return false; }
        @Override public boolean crossing(Bot b) { return false; }
        @Override public @Nullable List<String> soldier(Bot b) { return soldier; }
        @Override public double run() { return 1.7; }

        @Override
        public void moveFiring(List<String> s, Bot b, long cell, double speed, Vec3d look, long tick, String what, double near) {
            assertSame(soldier, s);
            if (fails != null) throw fails;
            did.add("move " + PosLong.blockX(cell) + " " + PosLong.blockY(cell) + " " + PosLong.blockZ(cell) + " " + speed + " " + look + " " + tick + " " + what + " " + near);
        }

        @Override
        public Body threwInto(List<String> s, Bot b, Object l, AiGrenadesBase.Throw<Vec3d> t, boolean powder, long tick) {
            did.add("threw " + t.yaw() + " " + t.pitch() + " " + t.burst() + " " + t.share() + " " + tick);
            return grenade;
        }

        @Override public void note(List<String> s, Bot b, long tick, String what) { did.add("note " + tick + " " + what); }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3d> planStick(Object l, double x, double eye, double z, Vec3d aim, java.util.function.Predicate<Vec3d> safe) {
            did.add("plan " + x + " " + eye + " " + z + " " + aim + " " + (ready != null && safe.test(ready.burst())));
            return ready;
        }

        @Override public Vec3d position(Body b) { return new Vec3d(b.x(), b.y(), b.z()); }
        @Override public AiGrenadesBase.Vectors<Vec3d> vectors() { return AiGrenadesBaseTest.VECTORS; }
    };

    private final BodyControl control = (BodyControl) Proxy.newProxyInstance(BodyControl.class.getClassLoader(), new Class<?>[] {BodyControl.class}, (p, m, a) -> {
        assertSame(grenade, a[0]);
        did.add(m.getName() + (a.length > 1 ? " " + a[1] + " " + a[2] + " " + a[3] : ""));
        return null;
    });

    AiBunkerThrowTest() {
        roomOf.defaultReturnValue(AiRooms.OUTSIDE);
        for (int z = 0; z <= 12; z++) {
            for (int y = 64; y <= 66; y++)
                for (int x = 10; x <= 11; x++) set.put(PosLong.block(x, y, z), WALL);
            for (int x = 2; x < 10; x++) roomOf.put(PosLong.block(x, 64, z), 0);
        }
        set.put(PosLong.block(10, 65, 5), Voxel.AIR);
        set.put(PosLong.block(11, 65, 5), Voxel.AIR);
        plan = new AiRooms.Plan(new int[] {1}, new long[] {0}, new AiRooms.Way[0], false, roomOf, new byte[1], new long[0], new long[0],
                new AiRooms.Window[] {new AiRooms.Window(PosLong.block(10, 65, 5), 2, 0, false)});
        bot.grenades = 3;
        TargetMemory.Contact c = new TargetMemory.Contact(1);
        c.state = TargetMemory.State.VISIBLE;
        c.x = 6.5;
        c.y = 64;
        c.z = 5.5;
        bot.memory.contacts().add(c);
    }

    @AfterEach
    void forget() {
        AiBunkerBase.LEVELS.remove(level);
        AiGrenadesBase.LEVELS.remove(level);
    }

    /** the building known at the foe's cell since tick */
    private void known(long tick) {
        AiBunkerBase.of(level).plans.put(PosLong.block(6, 64, 5), new Object[] {tick, plan});
    }

    private boolean step(long tick) {
        return AiBunkerBase.step(staff, control, soldier, bot, level, tick);
    }

    private AiBunkerBase.@Nullable Op op() {
        return AiBunkerBase.of(level).ops.get("a");
    }

    /** begun at tick (its id 7: (tick + 7) % 10 == 0) */
    private AiBunkerBase.Op begun(long tick) {
        known(tick);
        assertTrue(step(tick));
        AiBunkerBase.Op op = op();
        assertNotNull(op);
        return op;
    }

    private void stand(long cell) {
        at[0] = PosLong.blockX(cell) + 0.5;
        at[1] = PosLong.blockY(cell);
        at[2] = PosLong.blockZ(cell) + 0.5;
    }

    @Test
    void aWholeThrowFromBeginToTheBurst() {
        int begun = AiBunkerBase.begun, frags = AiBunkerBase.frags;
        // not on its tick (each tenth, by its id): nothing
        known(98);
        assertFalse(step(98));
        assertFalse(step(100));
        assertNull(op());
        AiBunkerBase.Op op = begun(103);
        assertEquals(begun + 1, AiBunkerBase.begun);
        assertSame(bot, op.thrower);
        assertEquals(PosLong.block(12, 64, 5), op.slit.front());
        // the place beside the slit nearest it: two past its end along the wall
        assertEquals(PosLong.block(12, 64, 3), op.side);
        Vec3d face = new Vec3d(op.slit.fx(), op.slit.y() + 1.5, op.slit.fz());
        assertEquals(List.of("note 103 to the wall beside a slit, out of its fire, to throw a grenade in",
                "move 12 64 3 1.7 " + face + " 103 to the wall beside a slit, out of its fire 0.6"), did);
        // arrived at another goal: on its way, nothing worked out
        arrived = true;
        did.clear();
        assertTrue(step(108));
        assertEquals(1, did.size());
        // at the wall: worked out on OUT_EVERY's tick only, mayPlan's
        goal = op.side;
        arrived = true;
        stand(op.side);
        did.clear();
        assertTrue(step(104));
        assertTrue(AiGrenadesBase.mayPlan(level, 113));
        assertTrue(step(113));
        assertEquals(List.of("move 12 64 3 1.7 " + face + " 104 to the wall beside a slit, out of its fire 0.6",
                "move 12 64 3 1.7 " + face + " 113 to the wall beside a slit, out of its fire 0.6"), did);
        assertEquals(AiBunkerBase.GO, op.phase);
        // its tick: the throw from before the slit, at its aim; the burst in the room, behind the wall from the side
        ready = new AiGrenadesBase.Throw<>(0F, -10F, new Vec3d(7.5, 64.5, 5.5), 0.5);
        did.clear();
        assertTrue(step(118));
        assertEquals(List.of("move 12 64 3 1.7 " + face + " 118 to the wall beside a slit, out of its fire 0.6",
                "plan 12.5 65.62000000476837 5.5 " + op.slit.aim() + " true"), did);
        assertEquals(AiBunkerBase.OUT, op.phase);
        assertEquals(118, op.phaseAt);
        // out: thrown once near enough the front's middle, from the hand on the slit's middle line
        did.clear();
        assertTrue(step(119));
        assertEquals(1, did.size());
        at[0] = 12.5 + 0.2;
        at[2] = 5.5 + 0.2;
        did.clear();
        assertTrue(step(120));
        double ax = op.slit.aim().x() - face.x(), az = op.slit.aim().z() - face.z(), al = Math.sqrt(ax * ax + az * az);
        ax /= al;
        az /= al;
        double along = 0.2 * ax + 0.2 * az, hx = 12.5 + ax * along, hz = 5.5 + az * along;
        float yaw = (float) Math.toDegrees(Math.atan2(5.5 - hz, 7.5 - hx)) - 90F;
        assertEquals(List.of("move 12 64 5 1.7 " + face + " 120 steps out before the slit to throw a grenade in " + AiBunkerBase.OUT_NEAR * 0.5,
                "threw " + yaw + " -10.0 " + new Vec3d(7.5, 64.5, 5.5) + " 0.5 120", "place " + hx + " 65.25 " + hz, "oldPosAndRot"), did);
        assertEquals(99, op.fragId);
        assertEquals(frags + 1, AiBunkerBase.frags);
        assertEquals(AiBunkerBase.WAIT, op.phase);
        // waits back beside it, the grenade seen; it bursts (gone): ended, the next a while later
        did.clear();
        assertTrue(step(121));
        assertEquals(List.of("move 12 64 3 1.7 " + face + " 121 back beside the slit, its grenade in 0.6"), did);
        assertEquals(new Vec3d(12.0, 65.25, 5.0), op.at);
        grenadeGone = true;
        assertFalse(step(122));
        assertEquals("planned 7.5 64.5 5.5, last seen 12.0 65.3 5.0", AiBunkerBase.lastBurst);
        assertEquals(AiBunkerBase.OVER, op.phase);
        assertNull(op());
        assertEquals(122 + AiBunkerBase.NEXT, AiBunkerBase.of(level).next.get("a"));
        // the next too soon: none begun
        assertFalse(step(128));
        assertNull(op());
    }

    @Test
    void theThrowerDeadItsThrowLost() {
        begun(103);
        int lost = AiBunkerBase.lost[0];
        alive = false;
        assertFalse(step(104));
        assertEquals(lost + 1, AiBunkerBase.lost[0]);
        assertEquals("side 12 64 3, the thrower at 16.5 64.0 5.5", AiBunkerBase.lastSide);
        assertNull(op());
    }

    @Test
    void aPlaceBesideTheSlitThrowFarAwayAtMost() {
        // its feet THROW_FAR from the nearer place's floor middle (12.5 64 3.5): begun; a little farther: none
        at[0] = 12.5 + AiBunkerBase.THROW_FAR;
        at[2] = 3.5;
        known(103);
        assertTrue(step(103));
        AiBunkerBase.of(level).ops.clear();
        at[0] += 1e-9;
        assertFalse(step(113));
        assertNull(op());
    }

    @Test
    void aFaultEndsTheThrow() {
        AiBunkerBase.Op op = begun(103);
        int faults = AiRooms.faults;
        fails = new IllegalStateException("the version's");
        assertFalse(step(104));
        assertEquals(faults + 1, AiRooms.faults);
        assertEquals(AiBunkerBase.OVER, op.phase);
        assertNull(op());
        assertEquals(104 + AiBunkerBase.NEXT, AiBunkerBase.of(level).next.get("a"));
    }

    @Test
    void itsWayToTheWallFailedOnlyAtThatGoal() {
        AiBunkerBase.Op op = begun(103);
        int lost = AiBunkerBase.lost[2];
        failed = true;
        // another goal failed: on its way
        goal = PosLong.block(0, 64, 0);
        assertTrue(step(104));
        goal = op.side;
        assertFalse(step(105));
        assertEquals(lost + 1, AiBunkerBase.lost[2]);
        assertEquals("side 12 64 3, the thrower at 16.5 64.0 5.5", AiBunkerBase.lastSide);
        assertNull(op());
    }

    private AiBunkerBase.Op out() {
        AiBunkerBase.Op op = begun(103);
        goal = op.side;
        arrived = true;
        stand(op.side);
        ready = new AiGrenadesBase.Throw<>(0F, -10F, new Vec3d(7.5, 64.5, 5.5), 0.5);
        assertTrue(step(108));
        assertEquals(AiBunkerBase.OUT, op.phase);
        return op;
    }

    @Test
    void reloadingWhenOutNoThrow() {
        out();
        int no = AiBunkerBase.noThrow;
        reloading = true;
        assertFalse(step(109));
        assertEquals(no + 1, AiBunkerBase.noThrow);
        assertNull(op());
    }

    @Test
    void itsWayOutFailedOnlyAtTheFront() {
        AiBunkerBase.Op op = out();
        int no = AiBunkerBase.noThrow;
        failed = true;
        // still the side's goal: out on its way
        assertTrue(step(109));
        goal = op.slit.front();
        assertFalse(step(110));
        assertEquals(no + 1, AiBunkerBase.noThrow);
        assertNull(op());
    }

    /** the side's grenade in through the slit: thrown at 109, waiting (its burst 7.5 64.5 5.5) */
    private AiBunkerBase.Op waiting() {
        AiBunkerBase.Op op = out();
        stand(op.slit.front());
        assertTrue(step(109));
        assertEquals(AiBunkerBase.WAIT, op.phase);
        return op;
    }

    private boolean holds() {
        return AiBunkerBase.holds(staff, mate, level, 110);
    }

    private void mateAt(double x, double y, double z) {
        mateAt[0] = x;
        mateAt[1] = y;
        mateAt[2] = z;
    }

    @Test
    void anotherOfItsSideBehindTheWallFromTheBurstHolds() {
        // nothing under way in the level: none
        assertFalse(holds());
        AiBunkerBase.Op op = out();
        // not waiting yet: none
        assertFalse(holds());
        stand(op.slit.front());
        assertTrue(step(109));
        // at the slit's other place beside it, behind the wall: holds
        assertTrue(holds());
        // the thrower itself, one of another side, one of an entry or a way down a shaft going on: not
        assertFalse(AiBunkerBase.holds(staff, bot, level, 110));
        mateTeam = "b";
        assertFalse(holds());
        mateTeam = "a";
        entry = true;
        assertFalse(holds());
        entry = false;
        hatch = true;
        assertFalse(holds());
        hatch = false;
        // the grenade gone: not
        grenadeGone = true;
        assertFalse(holds());
        grenadeGone = false;
        assertTrue(holds());
        // not its throw's wait (its phase set by hand: the grenade is known only then): not
        op.phase = AiBunkerBase.OUT;
        assertFalse(holds());
    }

    @Test
    void outOfTheBlastsReachOrInTheOpenItDoesNotHold() {
        waiting();
        // HE_HURTS from the burst at most
        mateAt(7.5 + AiBunkerBase.HE_HURTS + 0.5, 64, 5.5 + 2);
        assertFalse(holds());
        // in the room near the burst: nothing between
        mateAt(7.5, 64, 9.5);
        assertFalse(holds());
    }

    @Test
    void theBurstFlightPredictedBeforeTheOneWorkedOut() {
        waiting();
        assertTrue(holds());
        // the grenade's flight predicted to burst far from it: that one
        AiGrenadesBase.Live live = new AiGrenadesBase.Live(grenade);
        live.burstRef = new Vec3d(-20, 64.5, 5.5);
        AiGrenadesBase.LEVELS.computeIfAbsent(level, k -> new ArrayList<>()).add(live);
        assertFalse(holds());
        // near it, behind the wall: holds again
        live.burstRef = new Vec3d(5.5, 64.5, 11.5);
        mateAt(16.5, 64, 7.5);
        assertTrue(holds());
    }

    @Test
    void inASlitsWedgeItDoesNotHoldItStepsAside() {
        waiting();
        AiGrenadesBase.Live live = new AiGrenadesBase.Live(grenade);
        live.burstRef = new Vec3d(5.5, 64.5, 11.5);
        AiGrenadesBase.LEVELS.computeIfAbsent(level, k -> new ArrayList<>()).add(live);
        // before the slit, out in its wedge, behind the wall from that burst: it holds knowing of no foe in there
        mateAt(16.5, 64, 7.5);
        assertTrue(holds());
        TargetMemory.Contact c = new TargetMemory.Contact(1);
        c.state = TargetMemory.State.VISIBLE;
        c.x = 6.5;
        c.y = 64;
        c.z = 5.5;
        mate.memory.contacts().add(c);
        // (its wedges worked out again AGAIN ticks on)
        assertFalse(AiBunkerBase.holds(staff, mate, level, 110 + AiBunkerBase.AGAIN));
    }

    @Test
    void theThrowerKeepsAtItsPlaceBehindTheWall() {
        AiBunkerBase.Op op = waiting();
        Vec3d burst = new Vec3d(7.5, 64.5, 5.5);
        // another grenade, or none under way: not its side's
        assertFalse(AiBunkerBase.keeps(new Object(), bot, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        assertFalse(AiBunkerBase.keeps(level, bot, 98, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        // out before the slit still: runs
        assertFalse(AiBunkerBase.keeps(level, bot, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        // back at its place: keeps; half a block off it: runs
        stand(op.side);
        assertTrue(AiBunkerBase.keeps(level, bot, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        assertFalse(AiBunkerBase.keeps(level, bot, 98, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        at[0] += 0.71;
        assertFalse(AiBunkerBase.keeps(level, bot, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        at[0] -= 0.71;
        // a burst on its side of the wall: runs
        assertFalse(AiBunkerBase.keeps(level, bot, 99, new Vec3d(14.5, 64.5, 3.5), src::voxel, AiGrenadesBaseTest.VECTORS));
    }

    @Test
    void anotherKeepsOutOfItsReachOrBehindBlocks() {
        waiting();
        Vec3d burst = new Vec3d(7.5, 64.5, 5.5);
        mateAt(7.5, 64, 9.5);
        assertFalse(AiBunkerBase.keeps(level, mate, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        mateAt(12.5, 64, 7.5);
        assertTrue(AiBunkerBase.keeps(level, mate, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        // in the open, HE_HURTS off: keeps
        mateAt(7.5 - AiBunkerBase.HE_HURTS, 64.5, 5.5);
        assertTrue(AiBunkerBase.keeps(level, mate, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
        mateAt[0] += 1e-9;
        assertFalse(AiBunkerBase.keeps(level, mate, 99, burst, src::voxel, AiGrenadesBaseTest.VECTORS));
    }

    @Test
    void throwingTheThrowerTillItsThrowEnds() {
        assertFalse(AiBunkerBase.throwing(level, bot));
        waiting();
        assertTrue(AiBunkerBase.throwing(level, bot));
        assertFalse(AiBunkerBase.throwing(level, mate));
        // over (set by hand: an ended throw leaves the map at once): not
        AiBunkerBase.Op op = AiBunkerBase.of(level).ops.get("a");
        op.phase = AiBunkerBase.OVER;
        assertFalse(AiBunkerBase.throwing(level, bot));
        op.phase = AiBunkerBase.WAIT;
        assertTrue(AiBunkerBase.throwing(level, bot));
        grenadeGone = true;
        assertFalse(step(111));
        assertFalse(AiBunkerBase.throwing(level, bot));
    }
}
