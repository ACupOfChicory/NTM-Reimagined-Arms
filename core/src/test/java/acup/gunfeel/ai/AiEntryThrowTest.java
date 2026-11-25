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
        @Override public void fate(String s) { throw new AssertionError(s); }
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

    private final class Bot extends AiBotBase {
        final Gunner gunner;
        final Prone prone;

        Bot(Body body) {
            super(body, SensesTest.P);
            gunner = new Gunner(body);
            prone = new Prone(body);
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
        @Override public AiMoverBase mover() { throw new AssertionError(); }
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

    @BeforeEach
    void entry() {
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
}
