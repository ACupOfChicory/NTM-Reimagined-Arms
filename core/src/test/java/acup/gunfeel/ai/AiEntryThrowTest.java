package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.GrenadeWorlds;

// An entry's grenade (AiEntryBase, N11) in AiEntryBaseTest's house (inside x 5..9, z 5..9, a doorway south at 7, 10):
// whether a burst harms none of the thrower's own (safe: those of the entry at their places, standing; the rest of the
// side, players of it, those to be spared where they are and as tall as they are now), keeps, holds, going, and the
// one of the entry that throws (thrower).
class AiEntryThrowTest {
    private final Object level = new Object();
    private final long[] time = {100};
    private final AiEntryBaseTest.Grid grid = AiEntryBaseTest.house().build();
    private final List<Body> living = new ArrayList<>(), players = new ArrayList<>();
    private final Map<Integer, Body> byId = new HashMap<>();
    private int nears, playerReads;

    private final EntityView view = (EntityView) Proxy.newProxyInstance(EntityView.class.getClassLoader(), new Class<?>[] {EntityView.class}, (p, m, a) -> {
        switch (m.getName()) {
            case "near" -> {
                nears++;
                assertEquals(EntityView.LIVING, a[0]);
                double x0 = (Double) a[1], y0 = (Double) a[2], z0 = (Double) a[3], x1 = (Double) a[4], y1 = (Double) a[5], z1 = (Double) a[6];
                Body[] out = (Body[]) a[7];
                List<Body> in = new ArrayList<>();
                for (Body b : living) if (b.x() >= x0 && b.x() <= x1 && b.y() >= y0 && b.y() <= y1 && b.z() >= z0 && b.z() <= z1) in.add(b);
                if (in.size() > out.length) return -in.size();
                for (int i = 0; i < in.size(); i++) out[i] = in.get(i);
                return in.size();
            }
            case "players" -> {
                playerReads++;
                Body[] out = (Body[]) a[0];
                if (players.size() > out.length) return -players.size();
                for (int i = 0; i < players.size(); i++) out[i] = players.get(i);
                return players.size();
            }
            case "byId" -> {
                return byId.get((Integer) a[0]);
            }
            default -> throw new AssertionError(m.getName());
        }
    });

    private boolean fragOn = true, powder;
    /** the slicing (N13's, the staff's): found or not, asked how often; watchIn called how often */
    private boolean sliceFound;
    private int slicesAsked, watches;
    private final List<String> plans = new ArrayList<>();
    /** the staff's plan: the points it asks safe about, and its answer (a throw at the first safe one, or none) */
    private final List<Vec3d> ask = new ArrayList<>();
    private final List<Boolean> answers = new ArrayList<>();

    private final AiEntryBase.Staff<Vec3d> staff = new AiEntryBase.Staff<>() {
        @Override public CellSource map(Object l) { return grid; }
        @Override public VoxelRay.Source voxels(Object l) { return grid::voxel; }
        @Override public EntityView entities(Object l) { return view; }
        @Override public AiGrenadesBase.Vectors<Vec3d> vectors() { return AiGrenadesBaseTest.VECTORS; }
        @Override public Vec3d zero() { return Vec3d.ZERO; }
        @Override public boolean hidden() { return false; }
        @Override public boolean slice(AiEntryBase.Op<?, Vec3d> op, Object level) { slicesAsked++; return sliceFound; }
        @Override public void watchIn(AiEntryBase.Op<?, Vec3d> op, long tick) { watches++; }
        @Override public boolean fragOn() { return fragOn; }
        @Override public boolean powder() { return powder; }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3d> planStick(Object l, double x, double eye, double z, Vec3d at, Predicate<Vec3d> safe) {
            assertSame(level, l);
            plans.add(x + " " + eye + " " + z + " " + at);
            AiGrenadesBase.Throw<Vec3d> t = null;
            for (Vec3d v : ask) {
                boolean ok = safe.test(v);
                answers.add(ok);
                if (ok && t == null) t = new AiGrenadesBase.Throw<>(0, 0, v, 1);
            }
            return t;
        }
    };

    /** a body: its place, team, height now; a player, watching only, alive, removed, spared */
    private static final class Who {
        double x, y, z;
        @Nullable String team;
        float bb = 1.8F;
        boolean player, spectator, alive = true, removed, villager;
    }

    private final Map<Body, Who> who = new HashMap<>();

    private Body body(int id, double x, double z, @Nullable String team) {
        Who w = new Who();
        w.x = x;
        w.z = z;
        w.team = team;
        Body b = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "id" -> id;
            case "x" -> w.x;
            case "y" -> w.y;
            case "z" -> w.z;
            case "level" -> level;
            case "team" -> w.team;
            case "alive" -> w.alive;
            case "player" -> w.player;
            case "spectator" -> w.spectator;
            case "removed" -> w.removed;
            case "tagged" -> false;
            case "villager" -> w.villager;
            case "ownerReferenced", "customNamed" -> false;
            case "bbHeight" -> w.bb;
            case "eyeHeight" -> 1.62F;
            case "height" -> {
                assertEquals(Stance.STAND, (byte) a[0]);
                yield 1.8F;
            }
            case "random" -> Proxy.newProxyInstance(acup.gunfeel.GameRandom.class.getClassLoader(), new Class<?>[] {acup.gunfeel.GameRandom.class},
                    (q, n, c) -> { throw new AssertionError(n.getName()); });
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> "body " + id;
            default -> throw new AssertionError(m.getName());
        });
        who.put(b, w);
        byId.put(id, b);
        return b;
    }

    private static final class Gunner extends AiGunnerBase {
        boolean reloading;

        Gunner(Body body) {
            super(body, new AiAmmo(0));
        }

        @Override public boolean reloading() { return reloading; }
        @Override boolean swims() { throw new AssertionError(); }
        @Override boolean lobsOnly() { throw new AssertionError(); }
        @Override boolean friendInLine() { throw new AssertionError(); }
        @Override void traceLine(boolean shoot, boolean friend) { throw new AssertionError(); }
        @Override void countSuppressHold() { throw new AssertionError(); }
        @Override boolean ownCover() { throw new AssertionError(); }
        @Override boolean recoilLying() { throw new AssertionError(); }
        @Override void leanEye(double[] out) { throw new AssertionError(); }
        @Override float @Nullable [] rubberDrift() { throw new AssertionError(); }
        @Override boolean proneBlocks() { throw new AssertionError(); }
    }

    private static final class Prone extends AiProneBase {
        boolean lying;

        Prone(Body body) {
            super(body, () -> true);
        }

        @Override public boolean lying() { return lying; }
    }

    /** a mover with its goal, whether there and whether failed set by the test (the drill's clock reads them only) */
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

    private final class Bot extends AiBotBase {
        final Gunner gunner;
        final Prone prone;
        final Move mover;

        Bot(Body body) {
            super(body, SensesTest.P);
            gunner = new Gunner(body);
            prone = new Prone(body);
            mover = new Move(body);
        }

        @Override public @Nullable Object serverLevel() { return level; }
        @Override public AiGunnerBase gunner() { return gunner; }
        @Override public AiProneBase prone() { return prone; }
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
        @Override public AiMoverBase mover() { return mover; }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private final AiBotsBase.PerLevelBase<Bot> bots = new AiBotsBase.PerLevelBase<>();

    private Bot bot(int id, double x, double z, String team) {
        Bot b = new Bot(body(id, x, z, team));
        bots.bots.put(id, b);
        AiBotsBase.LEVELS.put(level, bots);
        return b;
    }

    private Bot me;
    private AiEntryBase.Op<Bot, Vec3d> op;
    private final int[] why0 = new int[5];

    /** none of the throw's tests writes a fate (the stands' words); the drill's (N12a) do */
    private boolean fates;

    @AfterEach
    void noFates() {
        if (!fates) assertEquals(List.of(), AiEntryBase.fates);
    }

    @BeforeEach
    void entry() {
        AiEntryBase.fates.clear();
        GrenadeWorlds.put(level, -1000, time);
        me = bot(1, 7.5, 14.5, "red");
        op = AiEntryBase.make(staff, level, me, PosLong.block(7, 0, 6), 50);
        assertNotNull(op.plan);
        op.members.add(me);
        op.hurts = AiEntryBase.HE_HURTS;
        AiEntryBase.<Bot, Vec3d>opsMade(level).put(1L, op);
        System.arraycopy(AiEntryBase.why, 0, why0, 0, 5);
    }

    @AfterEach
    void forget() {
        AiEntryBase.forget(level);
        AiBotsBase.LEVELS.remove(level);
    }

    private int[] why() {
        int[] d = new int[5];
        for (int i = 0; i < 5; i++) d[i] = AiEntryBase.why[i] - why0[i];
        return d;
    }

    private boolean safe(Vec3d b) {
        return AiEntryBase.safe(staff, op, level, grid::voxel, me.body, b);
    }

    private boolean shielded(double x, double z, double height, Vec3d b, boolean lying) {
        return AiGrenadesBase.shielded(grid::voxel, x, 0, z, height, AiGrenadesBaseTest.VECTORS.x(b), AiGrenadesBaseTest.VECTORS.y(b), AiGrenadesBaseTest.VECTORS.z(b), lying);
    }

    /** the room's points (a grid a quarter of a block apart, 0.1 to 2.7 up) where test holds; none: the test's ground is wrong */
    private Vec3d where(Predicate<Vec3d> test) {
        for (int x = 0; x <= 20; x++)
            for (int z = 0; z <= 20; z++)
                for (int y = 0; y <= 13; y++) {
                    Vec3d b = new Vec3d(5.1 + x * 0.24, 0.1 + y * 0.2, 5.1 + z * 0.24);
                    if (test.test(b)) return b;
                }
        throw new AssertionError("no such point in the room");
    }

    private long place() {
        return op.places.get(0)[1];
    }

    @Test
    void outOfTheRoomNoneElse() {
        assertFalse(safe(new Vec3d(7.5, 0.3, 12.5)));
        assertArrayEquals(new int[] {1, 0, 0, 0, 0}, why());
        assertEquals(0, nears);
    }

    @Test
    void anotherRoomOfTheHouseNotOnlyOutside() {
        // a room east of it, through a doorway in the wall between
        AiEntryBaseTest.box(grid, 10, 4, 16, 10);
        AiEntryBaseTest.hole(grid, 10, 7);
        grid.build();
        op = AiEntryBase.make(staff, level, me, PosLong.block(7, 0, 6), 50);
        assertNotNull(op.plan);
        assertNotEquals(AiRooms.OUTSIDE, op.plan.room(PosLong.block(13, 0, 7)));
        assertNotEquals(op.room, op.plan.room(PosLong.block(13, 0, 7)));
        op.hurts = AiEntryBase.HE_HURTS;
        assertFalse(safe(new Vec3d(13.5, 0.3, 7.5)));
        assertArrayEquals(new int[] {1, 0, 0, 0, 0}, why());
    }

    @Test
    void oneOfTheEntryByItsPlaceStandingNotWhereItIsNorAsTallAsItIsNow() {
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        // it stands in the doorway's line, lying down: what counts is its place beside the way in, standing
        who.get(me.body).bb = 0.6F;
        Vec3d hidden = where(b -> shielded(px, pz, 1.8, b, false) && !shielded(7.5, 14.5, 1.8, b, true) && !shielded(7.5, 14.5, 0.6F, b, true));
        assertTrue(safe(hidden));
        assertArrayEquals(new int[] {0, 0, 0, 0, 0}, why());
        // standing at its place, the burst seen over the wall's end: not safe, though it lies there now
        Vec3d seen = where(b -> !shielded(px, pz, 1.8, b, false) && shielded(px, pz, 0.6F, b, false));
        who.get(me.body).x = px;
        who.get(me.body).z = pz;
        assertFalse(safe(seen));
        assertArrayEquals(new int[] {0, 1, 0, 0, 0}, why());
    }

    @Test
    void oneOfTheEntryItsBoxAloneNotDrawnLonger() {
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        Vec3d b = where(v -> shielded(px, pz, 1.8, v, false) && !shielded(px, pz, 1.8, v, true));
        assertTrue(safe(b));
    }

    @Test
    void anotherOfTheSideAsTallAsItIsNow() {
        // a block's low wall before the doorway: crouched behind it out of the blast, standing not
        for (int x = 5; x <= 9; x++) grid.set(x, 0, 12, AiEntryBaseTest.STONE);
        grid.build();
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        Bot mate = bot(2, 7.5, 13.5, "red");
        Vec3d b = where(v -> shielded(px, pz, 1.8, v, false) && shielded(7.5, 13.5, 0.9F, v, true) && !shielded(7.5, 13.5, 1.8, v, true));
        assertFalse(safe(b));
        assertArrayEquals(new int[] {0, 0, 1, 0, 0}, why());
        who.get(mate.body).bb = 0.9F;
        assertTrue(safe(b));
        // out of reach: whatever it sees
        who.get(mate.body).bb = 1.8F;
        op.hurts = 2;
        assertTrue(safe(b));
        // a foe there, or one dead: nothing
        op.hurts = AiEntryBase.HE_HURTS;
        who.get(mate.body).team = "blue";
        assertTrue(safe(b));
        who.get(mate.body).team = "red";
        who.get(mate.body).alive = false;
        assertTrue(safe(b));
    }

    @Test
    void aPlayerOfTheSideNotWatchingOnlyNorDead() {
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        Body pl = body(3, 7.5, 13.5, "red");
        who.get(pl).player = true;
        players.add(pl);
        Vec3d b = where(v -> shielded(px, pz, 1.8, v, false) && !shielded(7.5, 13.5, 1.8, v, true));
        assertFalse(safe(b));
        assertArrayEquals(new int[] {0, 0, 0, 1, 0}, why());
        who.get(pl).spectator = true;
        assertTrue(safe(b));
        who.get(pl).spectator = false;
        who.get(pl).alive = false;
        assertTrue(safe(b));
        who.get(pl).alive = true;
        who.get(pl).team = "blue";
        assertTrue(safe(b));
        // a long list of them: the buffer grows, none is lost
        who.get(pl).team = "red";
        for (int i = 0; i < 20; i++) players.add(0, body(100 + i, 30, 30, "blue"));
        assertFalse(safe(b));
    }

    @Test
    void oneToBeSparedInTheRoomOrInReachSeenReadOnceATick() {
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        Body v = body(4, 5.5, 5.5, null);
        who.get(v).villager = true;
        living.add(v);
        Vec3d b = where(x -> shielded(px, pz, 1.8, x, false));
        assertFalse(safe(b));
        assertArrayEquals(new int[] {0, 0, 0, 0, 1}, why());
        assertEquals(1, nears);
        assertEquals(List.of(v), op.spared);
        assertEquals(time[0], op.sparedAt);
        // the same tick: not read again; where those read are, now (it left, another came in: neither counts)
        who.get(v).x = 40;
        Body w = body(5, 6.5, 6.5, null);
        who.get(w).villager = true;
        living.add(w);
        assertTrue(safe(b));
        assertEquals(1, nears);
        // the next: read again, the other in the room
        time[0]++;
        assertFalse(safe(b));
        assertEquals(2, nears);
        assertEquals(List.of(w), op.spared);
        living.remove(w);
        time[0]++;
        assertTrue(safe(b));
        assertEquals(List.of(), op.spared);
        // out of the room in reach, seen: not safe; behind blocks: safe
        who.get(v).x = 7.5;
        who.get(v).z = 13.5;
        time[0]++;
        Vec3d seen = where(x -> shielded(px, pz, 1.8, x, false) && !shielded(7.5, 13.5, 1.8, x, true));
        assertFalse(safe(seen));
        who.get(v).x = 2.5;
        who.get(v).z = 7.5;
        time[0]++;
        Vec3d hidden = where(x -> shielded(px, pz, 1.8, x, false) && shielded(2.5, 7.5, 1.8, x, true));
        assertTrue(safe(hidden));
        // one not alive is not read
        who.get(v).x = 5.5;
        who.get(v).z = 5.5;
        who.get(v).alive = false;
        time[0]++;
        assertTrue(safe(hidden));
        assertEquals(List.of(), op.spared);
    }

    @Test
    void oneToBeSparedInTheRoomOutOfReachStill() {
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        Body v = body(4, 5.5, 5.5, null);
        who.get(v).villager = true;
        living.add(v);
        op.hurts = 0.5;
        Vec3d b = where(x -> shielded(px, pz, 1.8, x, false) && d2(x, 5.5, 5.5) > 1);
        assertFalse(safe(b));
        assertArrayEquals(new int[] {0, 0, 0, 0, 1}, why());
    }

    private static double d2(Vec3d b, double x, double z) {
        double dx = AiGrenadesBaseTest.VECTORS.x(b) - x, dy = AiGrenadesBaseTest.VECTORS.y(b), dz = AiGrenadesBaseTest.VECTORS.z(b) - z;
        return dx * dx + dy * dy + dz * dz;
    }

    @Test
    void keepsOneOfTheEntryByItsPlaceAnotherWhereItIs() {
        op.fragId = 9;
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        Vec3d b = where(v -> shielded(px, pz, 1.8, v, false) && !shielded(7.5, 14.5, 1.8, v, true));
        assertTrue(AiEntryBase.keeps(level, me, 9, b, grid::voxel, AiGrenadesBaseTest.VECTORS));
        assertFalse(AiEntryBase.keeps(level, me, 8, b, grid::voxel, AiGrenadesBaseTest.VECTORS));
        Bot mate = bot(2, 7.5, 14.5, "red");
        assertFalse(AiEntryBase.keeps(level, mate, 9, b, grid::voxel, AiGrenadesBaseTest.VECTORS));
        op.hurts = 2;
        assertTrue(AiEntryBase.keeps(level, mate, 9, b, grid::voxel, AiGrenadesBaseTest.VECTORS));
        // just out of it (its square at the reach's, not under twice it)
        op.hurts = Math.sqrt(d2(b, 7.5, 14.5)) / 1.5;
        assertTrue(AiEntryBase.keeps(level, mate, 9, b, grid::voxel, AiGrenadesBaseTest.VECTORS));
        op.hurts = Math.sqrt(d2(b, 7.5, 14.5));
        assertTrue(AiEntryBase.keeps(level, mate, 9, b, grid::voxel, AiGrenadesBaseTest.VECTORS));
        op.hurts = Math.sqrt(d2(b, 7.5, 14.5)) + 0.01;
        assertFalse(AiEntryBase.keeps(level, mate, 9, b, grid::voxel, AiGrenadesBaseTest.VECTORS));
        op.hurts = AiEntryBase.HE_HURTS;
        who.get(mate.body).x = 2.5;
        who.get(mate.body).z = 7.5;
        Vec3d hid = where(v -> shielded(2.5, 7.5, 1.8, v, true));
        assertTrue(AiEntryBase.keeps(level, mate, 9, hid, grid::voxel, AiGrenadesBaseTest.VECTORS));
    }

    @Test
    void holdsAnotherOfTheSideBehindBlocksInReachTillTheBurst() {
        Bot mate = bot(2, 2.5, 7.5, "red");
        op.team = AiSquadsBase.teamOf(me).hashCode();
        op.fragId = 9;
        op.phase = AiEntryBase.WAIT;
        op.aim = where(v -> shielded(2.5, 7.5, 1.8, v, true));
        // no grenade by that id: not held
        assertFalse(AiEntryBase.holds(staff, mate, level));
        Body g = body(9, 7.5, 7.5, null);
        assertTrue(AiEntryBase.holds(staff, mate, level));
        who.get(g).removed = true;
        assertFalse(AiEntryBase.holds(staff, mate, level));
        who.get(g).removed = false;
        // one of the entry, or its thrower, or another side's: not held (though where it would be)
        assertFalse(AiEntryBase.holds(staff, me, level));
        op.members.add(mate);
        assertFalse(AiEntryBase.holds(staff, mate, level));
        op.members.remove(mate);
        op.thrower = mate;
        assertFalse(AiEntryBase.holds(staff, mate, level));
        op.thrower = null;
        assertTrue(AiEntryBase.holds(staff, mate, level));
        who.get(mate.body).team = "blue";
        assertFalse(AiEntryBase.holds(staff, mate, level));
        who.get(mate.body).team = "red";
        // out of reach, or seen from it (it runs instead)
        op.hurts = 2;
        assertFalse(AiEntryBase.holds(staff, mate, level));
        op.hurts = AiEntryBase.HE_HURTS;
        op.aim = where(v -> !shielded(2.5, 7.5, 1.8, v, true));
        assertFalse(AiEntryBase.holds(staff, mate, level));
        // none waiting for its burst; only another side's waiting: that one going on holds none
        op.aim = where(v -> shielded(2.5, 7.5, 1.8, v, true));
        op.phase = AiEntryBase.GO;
        assertFalse(AiEntryBase.holds(staff, mate, level));
        AiEntryBase.Op<Bot, Vec3d> other = AiEntryBase.make(staff, level, me, PosLong.block(7, 0, 6), 50);
        other.team = op.team + 1;
        other.phase = AiEntryBase.WAIT;
        AiEntryBase.<Bot, Vec3d>opsMade(level).put(2L, other);
        assertFalse(AiEntryBase.holds(staff, mate, level));
        op.phase = AiEntryBase.WAIT;
        assertTrue(AiEntryBase.holds(staff, mate, level));
        op.phase = AiEntryBase.GO;
        AiEntryBase.<Bot, Vec3d>opsMade(level).remove(2L);
        assertTrue(AiEntryBase.going(me, level));
        assertFalse(AiEntryBase.going(mate, level));
        op.phase = AiEntryBase.OVER;
        assertFalse(AiEntryBase.going(me, level));
    }

    @Test
    void theThrowerHasAGrenadeIsNotReloadingNorLyingNorTriedAndAThrowIsFound() {
        Bot two = bot(2, 7.5, 15.5, "red");
        op.members.add(two);
        op.places.add(op.places.get(0));
        me.grenades = 0;
        two.grenades = 1;
        assertNotNull(op.way);
        assertFalse(op.way.door);
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        ask.add(new Vec3d(7.5, 0.3, 12.5));
        ask.add(where(v -> shielded(px, pz, 1.8, v, false)));
        powder = true;
        assertSame(two, AiEntryBase.thrower(staff, op, level, 100));
        assertEquals(AiEntryBase.POWDER_HURTS, op.hurts);
        assertEquals(List.of(false, true), answers);
        // from before the opening, the hand off its middle, at its eye
        Vec3d m = new Vec3d(PosLong.blockX(op.front) + 0.5, PosLong.blockY(op.front) + 0.0, PosLong.blockZ(op.front) + 0.5);
        assertEquals(List.of((AiGrenadesBaseTest.VECTORS.x(m) + op.offX) + " " + (AiGrenadesBaseTest.VECTORS.y(m) + 0.0 + 1.62F) + " " + (AiGrenadesBaseTest.VECTORS.z(m) + op.offZ) + " " + op.aim), plans);
        // one plan a tick: the next asks none
        assertNull(AiEntryBase.thrower(staff, op, level, 100));
        assertEquals(1, plans.size());
        // none safe: none
        ask.remove(1);
        assertNull(AiEntryBase.thrower(staff, op, level, 101));
        // reloading, lying, tried: passed over
        ask.add(where(v -> shielded(px, pz, 1.8, v, false)));
        two.gunner.reloading = true;
        assertNull(AiEntryBase.thrower(staff, op, level, 102));
        two.gunner.reloading = false;
        two.prone.lying = true;
        assertNull(AiEntryBase.thrower(staff, op, level, 103));
        two.prone.lying = false;
        op.tried.add(two);
        assertNull(AiEntryBase.thrower(staff, op, level, 104));
        assertEquals(2, plans.size());
    }

    @Test
    void theThrowersOwnSideNotTheFirstOfTheEntrys() {
        Bot two = bot(2, 7.5, 15.5, "red");
        op.members.add(two);
        op.places.add(op.places.get(0));
        me.grenades = 0;
        two.grenades = 1;
        who.get(me.body).team = "blue";
        long p = place();
        double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5;
        Body pl = body(3, 7.5, 13.5, "red");
        who.get(pl).player = true;
        players.add(pl);
        ask.add(where(v -> shielded(px, pz, 1.8, v, false) && !shielded(7.5, 13.5, 1.8, v, true)));
        assertNull(AiEntryBase.thrower(staff, op, level, 100));
        assertEquals(List.of(false), answers);
        assertArrayEquals(new int[] {0, 0, 0, 1, 0}, why());
    }

    @Test
    void noThrowerWithGrenadesOffOrNoAimOrWayHurtsSetEvenWithNone() {
        op.hurts = 0;
        fragOn = false;
        assertNull(AiEntryBase.thrower(staff, op, level, 100));
        assertEquals(0, op.hurts);
        fragOn = true;
        Vec3d aim = op.aim;
        op.aim = Vec3d.ZERO;
        assertNull(AiEntryBase.thrower(staff, op, level, 100));
        assertEquals(0, op.hurts);
        op.aim = aim;
        op.members.clear();
        assertNull(AiEntryBase.thrower(staff, op, level, 100));
        assertEquals(AiEntryBase.HE_HURTS, op.hurts);
        assertEquals(List.of(), plans);
    }

    @Test
    void aShutDoorItsThrowerOpensItFirstNoPlan() {
        AiRooms.Way w = op.way;
        assertNotNull(w);
        op.way = new AiRooms.Way(w.cells, w.dir, w.a, w.b, w.width, true, w.besideA, w.besideB);
        me.grenades = 1;
        // a plan already this tick: the door goes before it
        AiGrenadesBase.mayPlan(level, 100);
        assertSame(me, AiEntryBase.thrower(staff, op, level, 100));
        assertEquals(List.of(), plans);
        assertEquals(Arrays.toString(new int[5]), Arrays.toString(why()));
    }

    // ---- the drill's clock (N12a): AiEntryBase.advance ----

    private static final long T = 5000;

    /** the counts the clock keeps, now */
    private static long[] counts() {
        return new long[] {AiEntryBase.entries, AiEntryBase.noFragFought, AiEntryBase.unstacked, AiEntryBase.noPlan, AiEntryBase.throwerLost, AiEntryBase.handedOn,
                AiEntryBase.inBeforeBlast, AiEntryBase.offBeforeBlast, AiEntryBase.held, AiEntryBase.heldOut, AiEntryBase.goes, AiEntryBase.slices, AiEntryBase.sliceSeen,
                AiEntryBase.goTicks};
    }

    private long[] counts0 = {};

    /** the counts gone up since drill(): entries, noFragFought, unstacked, noPlan, throwerLost, handedOn, inBeforeBlast, offBeforeBlast, held, heldOut, goes, slices, sliceSeen, goTicks */
    private long[] counted() {
        long[] now = counts();
        for (int i = 0; i < now.length; i++) now[i] -= counts0[i];
        return now;
    }

    /** the entry at STACK since T, its places' first cells, fates kept */
    private void drill() {
        fates = true;
        AiEntryBase.fates.clear();
        counts0 = counts();
        op.phase = AiEntryBase.STACK;
        op.phaseAt = T;
        assertTrue(op.places.size() >= 2, "places " + op.places.size());
    }

    private void at(Bot b, int i) {
        b.mover.goal = op.places.get(i)[0];
        b.mover.arrived = true;
    }

    private void advance(long tick) {
        AiEntryBase.advance(staff, op, level, tick);
    }

    @Test
    void stackNoneOnItsWayRestartsTheWait() {
        drill();
        op.members.clear();
        advance(T + 7);
        assertEquals(AiEntryBase.STACK, op.phase);
        assertEquals(T + 7, op.phaseAt);
        assertArrayEquals(new long[14], counted());
    }

    @Test
    void stackTheDeadDroppedFirst() {
        drill();
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        who.get(two.body).alive = false;
        at(me, 0);
        advance(T + 1);
        assertEquals(List.of(me), op.members);
        // one there, one slot or more: it waits for a second
        assertEquals(AiEntryBase.STACK, op.phase);
    }

    @Test
    void stackOneThereWaitsForASecondThenNoThrowIn() {
        drill();
        fragOn = false;
        at(me, 0);
        op.slots = new long[] {1, 2};
        advance(T + AiEntryBase.WAIT_SECOND - 1);
        assertEquals(AiEntryBase.STACK, op.phase);
        assertEquals(0, slicesAsked);
        advance(T + AiEntryBase.WAIT_SECOND);
        // the slicing asked first (none found), then decided: no thrower (grenades off), in
        assertEquals(1, slicesAsked);
        assertTrue(op.decided);
        assertTrue(op.sliced);
        assertEquals(AiEntryBase.GO, op.phase);
        assertEquals(T + AiEntryBase.WAIT_SECOND, op.phaseAt);
        assertEquals(T + AiEntryBase.WAIT_SECOND, AiEntryBase.goLast);
        long[] c = counted();
        assertEquals(1, c[0]);
        assertEquals(1, c[3]);
        assertEquals(List.of("no throw found: none in the room 0, one of it not behind the wall 0, another of its side 0, a player 0, one to be spared 0; with a grenade 0 of 1"),
                AiEntryBase.fates);
    }

    @Test
    void stackTwoThereGoAtOnceOneSlotOneEnough() {
        drill();
        fragOn = false;
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        at(me, 0);
        at(two, 1);
        op.slots = new long[] {1, 2, 3};
        advance(T + 1);
        assertEquals(AiEntryBase.GO, op.phase);
        drill();
        op.members.remove(two);
        op.decided = op.sliced = false;
        op.slots = new long[] {1};
        advance(T + 1);
        assertEquals(AiEntryBase.GO, op.phase);
    }

    @Test
    void stackNotAllThereInAtStackMaxNoSlicingAfter() {
        drill();
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        at(me, 0);
        two.mover.goal = op.places.get(1)[0];
        me.grenades = 1;
        ask.add(new Vec3d(7.5, 1, 7.5));
        advance(T + AiEntryBase.STACK_MAX - 1);
        assertEquals(AiEntryBase.STACK, op.phase);
        advance(T + AiEntryBase.STACK_MAX);
        assertTrue(op.sliced);
        assertEquals(0, slicesAsked);
        assertNull(op.thrower);
        assertEquals(AiEntryBase.GO, op.phase);
        assertEquals(1, counted()[2]);
        assertEquals(List.of(), plans);
        assertEquals(List.of("in before all were beside it (2 there)"), AiEntryBase.fates);
    }

    @Test
    void stackAllThereTheSlicingFirstThenItsEnd() {
        drill();
        at(me, 0);
        op.slots = new long[] {1};
        sliceFound = true;
        advance(T + 1);
        assertEquals(AiEntryBase.SLICE, op.phase);
        assertEquals(1, counted()[11]);
        assertFalse(op.decided);
        // the slicing under way: one slicer, its arc not through
        op.slicers.add(me);
        op.arcs.add(new long[] {1, 2});
        op.arcAt = new int[] {1};
        advance(T + 2);
        assertEquals(AiEntryBase.SLICE, op.phase);
        // shot at since it began: over, decided (no thrower: grenades off), in (sliced already)
        fragOn = false;
        me.memory.shot(T + 2);
        advance(T + 3);
        assertTrue(op.decided);
        assertEquals(AiEntryBase.GO, op.phase);
        assertEquals(1, slicesAsked);
    }

    @Test
    void sliceAFoeSeenInTheRoomAfterTheDecisionHeldWithNoGrenade() {
        drill();
        op.phase = AiEntryBase.SLICE;
        op.decided = true;
        op.slicers.add(me);
        op.arcs.add(new long[] {1});
        op.arcAt = new int[] {0};
        TargetMemory.Contact c = me.memory.seen(9, 7.5, 0, 7.5, T, 0);
        c.state = TargetMemory.State.VISIBLE;
        advance(T + 1);
        assertTrue(op.sliceFoe);
        assertEquals(1, counted()[12]);
        assertEquals(AiEntryBase.HOLD, op.phase);
        assertEquals(T + 1, op.funnelAt);
        assertEquals(1, counted()[8]);
        assertEquals(List.of("the slicing showed a foe in there: held by the way in"), AiEntryBase.fates);
        // a foe seen out of the room: no foe of it
        drill();
        op.phase = AiEntryBase.SLICE;
        op.sliceFoe = false;
        c.x = 7.5;
        c.z = 14.5;
        advance(T + 1);
        assertFalse(op.sliceFoe);
        assertEquals(AiEntryBase.GO, op.phase);
    }

    @Test
    void fragTheThrowerDownNoneElseArmedIn() {
        drill();
        op.phase = AiEntryBase.FRAG;
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        op.thrower = two;
        who.get(two.body).alive = false;
        advance(T + 1);
        assertEquals(List.of(two), op.tried);
        assertNull(op.thrower);
        assertEquals(Long.MIN_VALUE, op.handing);
        assertEquals("down", op.lostHow);
        assertEquals(AiEntryBase.GO, op.phase);
        assertEquals(1, counted()[4]);
        assertEquals(List.of("thrower down, in without one: none else with a grenade"), AiEntryBase.fates);
    }

    @Test
    void fragStuckOrLateLostTooHeldWhenAFoeShotOneDown() {
        drill();
        op.phase = AiEntryBase.FRAG;
        op.thrower = me;
        me.mover.goal = op.front;
        me.mover.failed = true;
        me.grenades = 1;
        op.funnelAt = T + 1 - AiEntryBase.HOLD_STALE;
        advance(T + 1);
        assertEquals("with no way out", op.lostHow);
        assertEquals(AiEntryBase.HOLD, op.phase);
        assertEquals(List.of("thrower with no way out, in without one: none else with a grenade", "held by the way in: a foe in there shot one of them down, no grenade"),
                AiEntryBase.fates);
        drill();
        op.phase = AiEntryBase.FRAG;
        op.thrower = me;
        op.tried.clear();
        me.mover.goal = op.front + 1;
        advance(T + 1);
        assertSame(me, op.thrower);
        me.mover.failed = false;
        advance(T + AiEntryBase.FRAG_MAX);
        assertEquals(AiEntryBase.FRAG, op.phase);
        advance(T + AiEntryBase.FRAG_MAX + 1);
        assertEquals("out of time", op.lostHow);
    }

    @Test
    void handWaitsForAFreePlanThenForOneReadyHandsOnOrGoesIn() {
        drill();
        op.phase = AiEntryBase.FRAG;
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        two.grenades = 1;
        op.thrower = me;
        who.get(me.body).alive = false;
        // a throw worked out already this tick: it waits, the hand-over begun
        AiGrenadesBase.mayPlan(level, T + 1);
        op.hurts = 0;
        powder = true;
        advance(T + 1);
        assertEquals(0, op.hurts);
        powder = false;
        assertEquals(T + 1, op.handing);
        assertNull(op.thrower);
        assertEquals(AiEntryBase.FRAG, op.phase);
        // the next tick: reloading, none found, why as it was: waits on
        two.gunner.reloading = true;
        advance(T + 2);
        assertEquals(T + 1, op.handing);
        // ready: found (the doorway open, a throw found), handed on
        two.gunner.reloading = false;
        ask.add(new Vec3d(7.5, 1, 7.5));
        advance(T + 3);
        assertEquals(1, counted()[4]);
        if (op.thrower != null) {
            assertSame(two, op.thrower);
            assertEquals(1, counted()[5]);
            assertEquals(AiEntryBase.FRAG, op.phase);
            assertEquals(T + 3, op.phaseAt);
            assertEquals(T + 3, AiEntryBase.fragLast);
            assertEquals(List.of("thrower down, handed on"), AiEntryBase.fates);
        } else fail("no thrower found: " + AiEntryBase.fates + " plans " + plans);
    }

    @Test
    void handOutOfTimeGoesInSayingWhy() {
        drill();
        op.phase = AiEntryBase.FRAG;
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        two.grenades = 1;
        two.gunner.reloading = true;
        op.thrower = me;
        op.handing = T;
        op.why0 = AiEntryBase.why.clone();
        op.lostHow = "down";
        sliceFound = true;
        advance(T + AiEntryBase.HAND_MAX);
        assertEquals(Long.MIN_VALUE, op.handing);
        assertEquals(AiEntryBase.SLICE, op.phase);
        assertEquals(List.of("thrower down, in without one: no throw found: none in the room 0, one of it not behind the wall 0, another of its side 0, a player 0, one to be spared 0"),
                AiEntryBase.fates);
    }

    @Test
    void waitInTheRoomEarlyOffItsPlaceAfterTheGraceByAFraction() {
        drill();
        op.phase = AiEntryBase.WAIT;
        op.fragId = 77;
        Body g = body(77, 7.5, 7.5, null);
        long place = op.places.get(0)[1];
        Who w = who.get(me.body);
        // 2.5 off the place's middle along x (by a fraction, not .5): not off; a hair more: off
        w.x = PosLong.blockX(place) + 0.5 + 2.5;
        w.z = PosLong.blockZ(place) + 0.5;
        advance(T + AiEntryBase.WAIT_GRACE + 1);
        assertEquals(List.of(), op.offEarly);
        w.x = PosLong.blockX(place) + 0.5 + 2.5000001;
        advance(T + AiEntryBase.WAIT_GRACE);
        assertEquals(List.of(), op.offEarly);
        advance(T + AiEntryBase.WAIT_GRACE + 1);
        assertEquals(List.of(me), op.offEarly);
        w.x = PosLong.blockX(place) + 0.13;
        w.z = PosLong.blockZ(place) + 0.5 + 2.6;
        op.offEarly.clear();
        advance(T + AiEntryBase.WAIT_GRACE + 1);
        assertEquals(List.of(me), op.offEarly);
        assertEquals(2, counted()[7]);
        // in the room before the burst: once
        w.x = 7.5;
        w.z = 7.5;
        advance(T + 1);
        advance(T + 2);
        assertEquals(List.of(me), op.inEarly);
        assertEquals(1, counted()[6]);
        assertEquals(AiEntryBase.WAIT, op.phase);
        // the grenade out past its fuse and a little: in
        advance(T + AiGrenadesBase.FUSE + 10);
        assertEquals(AiEntryBase.WAIT, op.phase);
        advance(T + AiGrenadesBase.FUSE + 11);
        assertEquals(AiEntryBase.GO, op.phase);
        assertNotNull(g);
    }

    @Test
    void waitTheGrenadeGoneOrRemovedIn() {
        drill();
        op.phase = AiEntryBase.WAIT;
        op.fragId = 78;
        advance(T + 1);
        assertEquals(AiEntryBase.GO, op.phase);
        drill();
        op.phase = AiEntryBase.WAIT;
        op.sliced = false;
        Body g = body(78, 7.5, 7.5, null);
        advance(T + 1);
        assertEquals(AiEntryBase.WAIT, op.phase);
        who.get(g).removed = true;
        sliceFound = true;
        advance(T + 2);
        // in: through the slicing first, not done yet
        assertEquals(AiEntryBase.SLICE, op.phase);
    }

    @Test
    void holdStillHeldWhileAFoeInTheRoomIsSeenInWhenStaleOrLate() {
        drill();
        op.phase = AiEntryBase.HOLD;
        op.sliced = true;
        op.funnelAt = T;
        TargetMemory.Contact c = me.memory.seen(9, 7.5, 0, 7.5, T, 0);
        c.state = TargetMemory.State.VISIBLE;
        advance(T + AiEntryBase.HOLD_STALE + 5);
        assertEquals(T + AiEntryBase.HOLD_STALE + 5, op.funnelAt);
        assertEquals(AiEntryBase.HOLD, op.phase);
        c.state = TargetMemory.State.LOST;
        advance(T + 2 * AiEntryBase.HOLD_STALE + 5);
        assertEquals(AiEntryBase.HOLD, op.phase);
        advance(T + 2 * AiEntryBase.HOLD_STALE + 6);
        assertEquals(AiEntryBase.GO, op.phase);
        assertEquals(List.of("held by the way in " + (2 * AiEntryBase.HOLD_STALE + 6) + " ticks, in: the foe no more gone after"), AiEntryBase.fates);
        drill();
        op.phase = AiEntryBase.HOLD;
        c.state = TargetMemory.State.VISIBLE;
        advance(T + AiEntryBase.HOLD_MAX + 1);
        assertEquals(1, counted()[9]);
        assertEquals(AiEntryBase.GO, op.phase);
        assertEquals(List.of("held by the way in " + (AiEntryBase.HOLD_MAX + 1) + " ticks, in: out of time"), AiEntryBase.fates);
        drill();
        op.phase = AiEntryBase.HOLD;
        op.funnelAt = T;
        c.z = 14.5;
        advance(T + 3);
        assertEquals(T, op.funnelAt);
    }

    @Test
    void goAllThereOverCountedOrOutOfTimeNotWatchedPastIt() {
        drill();
        op.phase = AiEntryBase.GO;
        advance(T + 3);
        assertEquals(1, watches);
        assertEquals(AiEntryBase.GO, op.phase);
        op.done.add(me);
        advance(T + 7);
        assertEquals(AiEntryBase.OVER, op.phase);
        assertEquals(1, counted()[10]);
        assertEquals(7, counted()[13]);
        drill();
        op.phase = AiEntryBase.GO;
        op.done.clear();
        advance(T + AiEntryBase.GO_MAX + 1);
        assertEquals(AiEntryBase.OVER, op.phase);
        assertEquals(0, counted()[10]);
        // over: watched till GO_MAX + ENTER_AIM + HOLD_AFTER after it, no plan none
        int w = watches;
        advance(T + AiEntryBase.GO_MAX + 1 + AiEntryBase.GO_MAX + AiEntryBase.ENTER_AIM + AiEntryBase.HOLD_AFTER);
        assertEquals(w + 1, watches);
        advance(T + AiEntryBase.GO_MAX + 2 + AiEntryBase.GO_MAX + AiEntryBase.ENTER_AIM + AiEntryBase.HOLD_AFTER);
        assertEquals(w + 1, watches);
        op.plan = null;
        op.phaseAt = T;
        advance(T + 1);
        assertEquals(w + 1, watches);
        drill();
        op.phase = AiEntryBase.GO;
        op.members.clear();
        advance(T + 2);
        assertEquals(AiEntryBase.OVER, op.phase);
        assertEquals(0, counted()[10]);
    }

    @Test
    void theStandToldOfTheFirstThrowerOnly() {
        drill();
        List<AiBotBase> told = new ArrayList<>();
        AiEntryBase.firstThrower = told::add;
        try {
            at(me, 0);
            me.grenades = 1;
            op.slots = new long[] {1};
            op.sliced = true;
            ask.add(new Vec3d(7.5, 1, 7.5));
            advance(T + 1);
            assertSame(me, op.thrower, AiEntryBase.fates + " " + plans);
            assertEquals(AiEntryBase.FRAG, op.phase);
            assertEquals(List.of(me), told);
        } finally {
            AiEntryBase.firstThrower = null;
        }
    }

    @Test
    void aRoomFoughtInNoGrenadeUnlessALiveFoeThere() {
        drill();
        at(me, 0);
        me.grenades = 1;
        op.slots = new long[] {1};
        op.sliced = true;
        op.noFrag = true;
        op.fragSeen = T - 5;
        advance(T + 1);
        assertNull(op.thrower);
        assertTrue(op.fragPlace);
        assertEquals(1, counted()[1]);
        assertEquals(List.of("a room fought in, no grenade: too big, or one of its side or one to be spared there"), AiEntryBase.fates);
        // a foe gone after there since (FRAG_AGAIN): a grenade after all, not as one fought in
        drill();
        op.decided = false;
        op.liveAt = T - 2;
        ask.add(new Vec3d(7.5, 1, 7.5));
        advance(T + 1);
        assertFalse(op.fragPlace);
        assertSame(me, op.thrower);
    }

    @Test
    void stackAFoeGoneAfterThereAMomentAgoDecidedBeforeTheSlicing() {
        drill();
        fragOn = false;
        at(me, 0);
        op.slots = new long[] {1};
        sliceFound = true;
        op.liveAt = T;
        advance(T + 1);
        // decided first (no thrower: in, through the slicing)
        assertTrue(op.decided);
        assertEquals(AiEntryBase.SLICE, op.phase);
        // gone after before the room was last weighed as one fought in: not so
        drill();
        op.decided = op.sliced = false;
        op.liveAt = T - 5;
        op.fragSeen = T - 2;
        advance(T + 1);
        assertFalse(op.decided);
        assertEquals(AiEntryBase.SLICE, op.phase);
    }

    @Test
    void sliceOverAfterSliceMaxThoughItsArcGoesOn() {
        drill();
        fragOn = false;
        op.phase = AiEntryBase.SLICE;
        op.sliced = true;
        op.slicers.add(me);
        op.arcs.add(new long[] {1, 2});
        op.arcAt = new int[] {0};
        advance(T + AiEntryBase.SLICE_MAX);
        assertEquals(AiEntryBase.SLICE, op.phase);
        advance(T + AiEntryBase.SLICE_MAX + 1);
        assertTrue(op.decided);
        assertEquals(AiEntryBase.GO, op.phase);
    }

    @Test
    void sliceTwoFoesSeenInTheRoomCountedOnceAGrenadeAgainItsTriesFromNone() {
        drill();
        op.phase = AiEntryBase.SLICE;
        op.decided = op.sliced = true;
        op.slicers.add(me);
        op.arcs.add(new long[] {1});
        op.arcAt = new int[] {1};
        for (int id = 9; id <= 10; id++) me.memory.seen(id, 7.5, 0, 6.5 + id - 9, T, 0).state = TargetMemory.State.VISIBLE;
        me.grenades = 1;
        op.tries = 3;
        op.handing = T;
        ask.add(new Vec3d(7.5, 1, 7.5));
        advance(T + 1);
        assertEquals(1, counted()[12]);
        assertSame(me, op.thrower, AiEntryBase.fates + " " + plans);
        assertEquals(0, op.tries);
        assertEquals(Long.MIN_VALUE, op.handing);
        assertEquals(AiEntryBase.FRAG, op.phase);
        assertEquals(List.of("the slicing showed a foe in there: a grenade again"), AiEntryBase.fates);
    }

    @Test
    void fatesKept256AtMost() {
        fates = true;
        AiEntryBase.fates.clear();
        for (int i = 0; i < 300; i++) AiEntryBase.fate("f" + i);
        assertEquals(256, AiEntryBase.fates.size());
        assertEquals("f255", AiEntryBase.fates.get(255));
    }
}
