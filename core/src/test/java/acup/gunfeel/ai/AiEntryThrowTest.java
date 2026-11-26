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

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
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
    /** the steps' doings through the staff (N12b), in order; a corner's and a slice's answer; the grenade thrown */
    private final List<String> doings = new ArrayList<>();
    private final Vec3d sliceAt = new Vec3d(1, 2, 3);
    private boolean outFails;
    private static final Object SOLDIER = new Object();
    private Body grenade;
    /** the slicing's settings: on, asked how often; watchIn called how often */
    private boolean slicing = true;
    private int slicesAsked;
    private final List<String> plans = new ArrayList<>();
    /** the staff's plan: the points it asks safe about, and its answer (a throw at the first safe one, or none) */
    private final List<Vec3d> ask = new ArrayList<>();
    private final List<Boolean> answers = new ArrayList<>();

    private final AiEntryBase.Staff<Vec3d> staff = new AiEntryBase.Staff<>() {
        @Override public CellSource map(Object l) { return grid; }
        @Override public VoxelRay.Source voxels(Object l) { return ground != null ? ground : grid::voxel; }
        @Override public EntityView entities(Object l) { return view; }
        @Override public AiGrenadesBase.Vectors<Vec3d> vectors() { return AiGrenadesBaseTest.VECTORS; }
        @Override public Vec3d zero() { return Vec3d.ZERO; }
        @Override public boolean hidden() { return false; }
        @Override public boolean sliceOn() { slicesAsked++; return slicing; }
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
        @Override public void go(AiBotBase bot, long cell, double radius, PathSearch.Cost costs) { doings.add("go " + PosLong.blockX(cell) + "," + PosLong.blockZ(cell) + " " + radius + (costs == PathSearch.Cost.NONE ? "" : " costs")); }
        @Override public void goOut(AiBotBase bot, long front, double ox, double oz) {
            if (outFails) throw new IllegalStateException("out");
            doings.add("out " + PosLong.blockX(front) + "," + PosLong.blockZ(front) + " " + ox + " " + oz);
        }
        @Override public void halt(AiBotBase bot) { doings.add("halt"); }
        @Override public void open(Object l, AiBotBase bot, long cell) { assertSame(level, l); doings.add("open " + PosLong.blockX(cell) + "," + PosLong.blockZ(cell)); }
        @Override public Body threwInto(Object s, AiBotBase bot, Object l, AiGrenadesBase.Throw<Vec3d> t, boolean powder, long tick) {
            assertSame(SOLDIER, s);
            doings.add("threw " + t.burst() + " " + (powder ? "powder" : "he") + " at " + tick);
            return grenade;
        }
        @Override public void stack(AiBotBase bot, long until) { doings.add("stack " + until); }
        @Override public void creep(AiBotBase bot, long cell) { doings.add("creep " + PosLong.blockX(cell) + "," + PosLong.blockZ(cell)); }
    };

    /** a body: its place, team, height now; a player, watching only, alive, removed, spared */
    private static final class Who {
        double x, y, z;
        @Nullable String team;
        float bb = 1.8F;
        boolean player, spectator, alive = true, removed, villager;
        /** the last that hurt it (N13b's fell) */
        @Nullable Body by;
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
            case "lastHurtBy" -> w.by;
            case "eye" -> {
                double[] o = (double[]) a[0];
                o[0] = w.x;
                o[1] = w.y + 1.62F;
                o[2] = w.z;
                yield null;
            }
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
        grenade = body(77, 7.5, 7.5, null);
        op = AiEntryBase.make(staff, level, me, PosLong.block(7, 0, 6), 50);
        assertNotNull(op.plan);
        op.members.add(me);
        op.hurts = AiEntryBase.HE_HURTS;
        AiEntryBase.<Bot, Vec3d>opsMade(level).put(1L, op);
        System.arraycopy(AiEntryBase.why, 0, why0, 0, 5);
    }

    @AfterEach
    void forget() {
        AiEntryBase.goLast = Long.MIN_VALUE;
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

    /**
     * a slicing found: me slicing already (core's slice answers whether any is slicing; the room's own places, if any,
     * come after), its arc two cells, its aims sliceAt
     */
    private void sliceFound() {
        op.slicers.add(me);
        op.arcs.add(new long[] {1, 2});
        op.arcAims.add(new Vec3d[] {sliceAt, sliceAt});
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
        // (two stands off the opening's line: the room's slicing would be found)
        slicing = false;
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
        sliceFound();
        advance(T + 1);
        assertEquals(AiEntryBase.SLICE, op.phase);
        assertEquals(1, counted()[11]);
        assertFalse(op.decided);
        // the slicing under way: one slicer (sliceFound's), its arc not through
        assertEquals(List.of(me), op.slicers);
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
        sliceFound();
        advance(T + AiEntryBase.HAND_MAX);
        assertEquals(Long.MIN_VALUE, op.handing);
        assertEquals(AiEntryBase.SLICE, op.phase);
        // (then the room's own slicing for two, off the opening's line, after sliceFound's)
        assertEquals("thrower down, in without one: no throw found: none in the room 0, one of it not behind the wall 0, another of its side 0, a player 0, one to be spared 0",
                AiEntryBase.fates.get(0));
        assertEquals(2, AiEntryBase.fates.size());
        assertTrue(AiEntryBase.fates.get(1).startsWith("slicing, side -1:"), AiEntryBase.fates.get(1));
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
        sliceFound();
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
        assertEquals(T + 3, op.deadSeen);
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
        long w = T + AiEntryBase.GO_MAX + 1 + AiEntryBase.GO_MAX + AiEntryBase.ENTER_AIM + AiEntryBase.HOLD_AFTER;
        advance(w);
        assertEquals(w, op.deadSeen);
        advance(w + 1);
        assertEquals(w, op.deadSeen);
        op.plan = null;
        op.phaseAt = T;
        advance(T + 1);
        assertEquals(w, op.deadSeen);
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
        sliceFound();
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

    // ---- the steps (N12b): AiEntryBase.step, frag, throwing, sheltered ----

    private @Nullable Vec3d step(Bot b, long tick) {
        return AiEntryBase.step(staff, op, op.plan, SOLDIER, b, level, tick);
    }

    private static String xz(long cell) {
        return PosLong.blockX(cell) + "," + PosLong.blockZ(cell);
    }

    /** the entry's door: a look of its own, so that an answer is told from another */
    private Vec3d door() {
        op.door = new Vec3d(7.5, 1, 10.5);
        return op.door;
    }

    @Test
    void stepNoneOverOrDone() {
        door();
        op.phase = AiEntryBase.OVER;
        assertNull(step(me, T));
        op.phase = AiEntryBase.STACK;
        op.done.add(me);
        assertNull(step(me, T));
        assertEquals(List.of(), doings);
    }

    @Test
    void stepNotOfItInTheRoomOrTheOthersInAlready() {
        door();
        op.members.clear();
        op.phase = AiEntryBase.GO;
        assertNull(step(me, T));
        op.phase = AiEntryBase.STACK;
        who.get(me.body).x = 7.5;
        who.get(me.body).z = 7.5;
        assertNull(step(me, T));
        assertEquals(List.of(), doings);
        assertEquals(List.of(), op.members);
    }

    @Test
    void stepNotOfItNoPlaceLeftStaysWhereItIsItsGunOnTheWayIn() {
        Vec3d d = door();
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.clear();
        op.phase = AiEntryBase.FRAG;
        assertSame(d, step(two, T));
        assertEquals(List.of("halt"), doings);
        assertEquals(List.of(), op.members);
        // stacking, every place taken
        doings.clear();
        op.phase = AiEntryBase.STACK;
        while (op.members.size() < op.places.size()) op.members.add(me);
        assertSame(d, step(two, T));
        assertEquals(List.of("halt"), doings);
        assertFalse(op.members.contains(two));
    }

    @Test
    void stepNotOfItStackingTakesTheNextPlace() {
        Vec3d d = door();
        op.exposed = (x, y, z) -> 1;
        Bot two = bot(2, 6.5, 14.5, "red");
        assertSame(d, step(two, T));
        assertEquals(List.of(me, two), op.members);
        assertEquals(List.of("go " + xz(op.places.get(1)[0]) + " 0.35 costs"), doings);
    }

    @Test
    void stepSlicingItsOwnArcElseItsPlace() {
        Vec3d d = door();
        op.phase = AiEntryBase.SLICE;
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        op.slicers.add(two);
        long cell = PosLong.block(3, 0, 17);
        op.arcs.add(new long[] {cell});
        op.arcAims.add(new Vec3d[] {sliceAt});
        op.arcAt = new int[] {0};
        op.arcSince = new long[] {Long.MIN_VALUE};
        assertSame(sliceAt, step(two, T));
        assertEquals(List.of("creep 3,17"), doings);
        doings.clear();
        assertSame(d, step(me, T));
        assertEquals(List.of("go " + xz(op.places.get(0)[0]) + " 0.35"), doings);
    }

    @Test
    void stepGoIntoTheMiddleOrItsInnerPlaceDoneThereOrFailedItsCorner() {
        Vec3d d = door();
        op.phase = AiEntryBase.GO;
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.add(two);
        op.inner = new long[0];
        assertSame(d, step(two, T));
        assertEquals(List.of("go " + xz(op.plan.mid[op.room]) + " 0.5"), doings);
        assertEquals(List.of(), op.done);
        doings.clear();
        op.inner = new long[] {AiEntryBaseTest.at(5, 5), AiEntryBaseTest.at(9, 9), AiEntryBaseTest.at(6, 6)};
        two.mover.arrived = true;
        // (its dead corner, core's (corner's own tests: the going in); this house's way none for it: the door)
        assertNull(AiEntryBase.corner(staff, op, op.plan, 1));
        assertSame(d, step(two, T));
        assertEquals(List.of("go 9,9 0.5"), doings);
        assertEquals(List.of(two), op.done);
        // the inner places taken round: the fourth of it to the first
        doings.clear();
        op.done.clear();
        two.mover.arrived = false;
        two.mover.failed = true;
        op.members.add(0, me);
        op.members.add(0, me);
        // (the fourth: no corner of its own)
        assertSame(d, step(two, T));
        assertEquals(List.of("go 5,5 0.5"), doings);
        assertEquals(List.of(two), op.done);
    }

    @Test
    void stepItsPlaceTheGunHeldUpThereOnlyAtItsGoal() {
        Vec3d d = door();
        me.mover.arrived = true;
        assertSame(d, step(me, T));
        assertEquals(List.of("go " + xz(op.places.get(0)[0]) + " 0.35"), doings);
        doings.clear();
        me.mover.goal = op.places.get(0)[0];
        me.mover.arrived = false;
        step(me, T);
        assertEquals(List.of("go " + xz(op.places.get(0)[0]) + " 0.35"), doings);
        doings.clear();
        me.mover.arrived = true;
        step(me, T);
        assertEquals(List.of("go " + xz(op.places.get(0)[0]) + " 0.35", "stack " + (T + 5)), doings);
        // a grenade going in: the cell further along the wall, for all but the thrower, waiting too
        doings.clear();
        op.phase = AiEntryBase.FRAG;
        op.thrower = bot(2, 6.5, 14.5, "red");
        step(me, T);
        assertEquals(List.of("go " + xz(op.places.get(0)[1]) + " 0.35"), doings);
        doings.clear();
        op.phase = AiEntryBase.WAIT;
        op.thrower = me;
        step(me, T);
        assertEquals(List.of("go " + xz(op.places.get(0)[1]) + " 0.35"), doings);
    }

    /** the entry at FRAG since T, me its thrower, off its way's middle by (0.25, -0.5) */
    private void throwing() {
        fates = true;
        AiEntryBase.fates.clear();
        door();
        op.phase = AiEntryBase.FRAG;
        op.phaseAt = T;
        op.made = T;
        op.thrower = me;
        op.offX = 0.25;
        op.offZ = -0.5;
        op.aim = new Vec3d(7.5, 1, 7.5);
        me.grenades = 1;
        time[0] = T;
    }

    @Test
    void fragOutBeforeTheWayInFirst() {
        throwing();
        step(me, T);
        assertEquals(List.of("out " + xz(op.front) + " 0.25 -0.5"), doings);
        assertEquals(List.of(), plans);
        // no way: nothing
        doings.clear();
        op.way = null;
        AiEntryBase.frag(staff, op, SOLDIER, me, level, T);
        assertEquals(List.of(), doings);
    }

    @Test
    void fragThereItsDoorsOpenedAThrowPlannedEveryFifthTickOnlyIfFree() {
        throwing();
        me.mover.arrived = true;
        String out = "out " + xz(op.front) + " 0.25 -0.5";
        List<String> opened = new ArrayList<>();
        for (long c : op.way.cells) opened.add("open " + xz(c));
        AiEntryBase.frag(staff, op, SOLDIER, me, level, T + 4);
        List<String> want = new ArrayList<>(List.of(out));
        want.addAll(opened);
        assertEquals(want, doings);
        assertEquals(List.of(), plans);
        // a plan already this tick
        doings.clear();
        AiGrenadesBase.mayPlan(level, T + 5);
        AiEntryBase.frag(staff, op, SOLDIER, me, level, T + 5);
        assertEquals(want, doings);
        assertEquals(List.of(), plans);
        assertEquals(0, op.tries);
        // free: planned from its eyes, at the aim
        doings.clear();
        AiEntryBase.frag(staff, op, SOLDIER, me, level, T + 10);
        assertEquals(List.of("7.5 " + (0.0 + 1.62F) + " 14.5 " + op.aim), plans);
        assertEquals(1, op.tries);
    }

    @Test
    void fragNoThrowFoundFourTimesInWithNone() {
        throwing();
        me.mover.arrived = true;
        int noThrow = AiEntryBase.noThrow;
        for (int i = 1; i <= 3; i++) {
            AiEntryBase.frag(staff, op, SOLDIER, me, level, T + 5L * i);
            assertEquals(i, op.tries);
            assertEquals(AiEntryBase.FRAG, op.phase);
        }
        assertEquals(noThrow, AiEntryBase.noThrow);
        AiEntryBase.frag(staff, op, SOLDIER, me, level, T + 20);
        assertEquals(noThrow + 1, AiEntryBase.noThrow);
        assertEquals("stepped out and threw none", AiEntryBase.fates.get(0));
        assertEquals(AiEntryBase.GO, op.phase);
        assertEquals(T + 20, op.phaseAt);
    }

    @Test
    void fragThrownItsFillingThenWaitingBackBesideTheWayIn() {
        throwing();
        me.mover.arrived = true;
        powder = true;
        op.fragPlace = true;
        Vec3d b = new Vec3d(7.5, 1, 6.5);
        ask.add(b);
        int frags = AiEntryBase.frags, fought = AiEntryBase.fragsFought;
        AiEntryBase.frag(staff, op, SOLDIER, me, level, T + 5);
        assertEquals("threw " + b + " powder at " + (T + 5), doings.get(doings.size() - 2));
        assertEquals("go " + xz(op.places.get(0)[1]) + " 0.35", doings.get(doings.size() - 1));
        assertEquals(77, op.fragId);
        assertEquals(frags + 1, AiEntryBase.frags);
        assertEquals(fought + 1, AiEntryBase.fragsFought);
        assertEquals(List.of("thrown (a room fought in)"), AiEntryBase.fates);
        assertEquals(AiEntryBase.WAIT, op.phase);
        assertEquals(T + 5, op.phaseAt);
        // HE, no room fought in
        throwing();
        doings.clear();
        powder = false;
        op.fragPlace = false;
        AiEntryBase.frag(staff, op, SOLDIER, me, level, T + 10);
        assertEquals("threw " + b + " he at " + (T + 10), doings.get(doings.size() - 2));
        assertEquals(fought + 1, AiEntryBase.fragsFought);
        assertEquals(List.of("thrown"), AiEntryBase.fates);
    }

    private @Nullable Vec3d throwingAt(long tick) {
        return AiEntryBase.throwing(staff, SOLDIER, me, level, tick);
    }

    @Test
    void throwingOnlyRightAfterAThrowBegan() {
        throwing();
        long max = AiEntryBase.FRAG_MAX + AiEntryBase.HAND_MAX + 20;
        AiEntryBase.fragLast = Long.MIN_VALUE;
        assertNull(throwingAt(T));
        assertEquals(List.of(), doings);
        AiEntryBase.fragLast = T + 1;
        assertNull(throwingAt(T));
        assertEquals(List.of(), doings);
        AiEntryBase.fragLast = T - 1 - max;
        assertNull(throwingAt(T));
        assertEquals(List.of(), doings);
        AiEntryBase.fragLast = T - max;
        // (at FRAG_MAX it is late: its throw began now)
        op.phaseAt = T;
        assertSame(op.door, throwingAt(T));
        assertEquals(List.of("out " + xz(op.front) + " 0.25 -0.5"), doings);
    }

    @Test
    void throwingOnlyItsOwnEntryThrowingAndNotStale() {
        throwing();
        AiEntryBase.fragLast = T;
        op.phase = AiEntryBase.WAIT;
        assertNull(throwingAt(T));
        op.phase = AiEntryBase.FRAG;
        op.members.clear();
        assertNull(throwingAt(T));
        op.members.add(me);
        op.made = T - AiEntryBase.ENTRY_MAX - 1;
        assertNull(throwingAt(T));
        assertEquals(List.of(), doings);
        op.made = T - AiEntryBase.ENTRY_MAX;
        assertSame(op.door, throwingAt(T));
        assertEquals(1, doings.size());
    }

    @Test
    void throwingNotWhenItsClockMovedOnItIsNotTheThrowerOrShotAtSinceItBegan() {
        throwing();
        AiEntryBase.fragLast = T;
        // late: the clock hands it on (none else: in)
        assertNull(throwingAt(T + AiEntryBase.FRAG_MAX + 1));
        assertNotEquals(AiEntryBase.FRAG, op.phase);
        assertEquals(List.of(), doings);
        throwing();
        op.thrower = bot(2, 6.5, 14.5, "red");
        op.members.add(op.thrower);
        assertNull(throwingAt(T + 1));
        assertEquals(List.of(), doings);
        throwing();
        me.memory.shot(T);
        assertNull(throwingAt(T + 1));
        assertEquals(List.of(), doings);
        me.memory.shot(T - 1);
        assertSame(op.door, throwingAt(T + 1));
        assertEquals(1, doings.size());
    }

    @Test
    void throwingAFaultEndsTheEntryAndLooksAtNoOther() {
        throwing();
        AiEntryBase.fragLast = T;
        AiEntryBase.Op<Bot, Vec3d> other = AiEntryBase.make(staff, level, me, PosLong.block(7, 0, 6), 50);
        other.members.add(me);
        other.phase = AiEntryBase.FRAG;
        other.phaseAt = T;
        other.made = T;
        other.thrower = me;
        AiEntryBase.<Bot, Vec3d>opsMade(level).put(2L, other);
        outFails = true;
        int faults = AiRooms.faults;
        assertNull(throwingAt(T));
        assertEquals(faults + 1, AiRooms.faults);
        AiEntryBase.Op<Bot, Vec3d> first = AiEntryBase.<Bot, Vec3d>opsMade(level).get(1L);
        assertEquals(AiEntryBase.OVER, first.phase);
        assertEquals(AiEntryBase.FRAG, other.phase);
    }

    private @Nullable Long sheltered() {
        return AiEntryBase.sheltered(staff, me, level);
    }

    /** the entry at WAIT since T, its grenade (77) out */
    private void waiting() {
        fates = true;
        AiEntryBase.fates.clear();
        op.phase = AiEntryBase.WAIT;
        op.phaseAt = T;
        op.fragId = 77;
        op.aim = new Vec3d(7.5, 1, 7.5);
        time[0] = T + 1;
    }

    @Test
    void shelteredItsPlaceFurtherAlongTheWallWhileTheGrenadeIsOut() {
        waiting();
        assertEquals(op.places.get(0)[1], sheltered());
        // not at WAIT: none
        op.phase = AiEntryBase.FRAG;
        assertNull(sheltered());
    }

    @Test
    void shelteredTheClockByTheWorldsTimeNoneOnceTheGrenadeBurst() {
        waiting();
        // the world's time (there is no other here): the grenade out its fuse and ten ticks, then in
        time[0] = T + AiGrenadesBase.FUSE + 10;
        assertEquals(op.places.get(0)[1], sheltered());
        assertEquals(AiEntryBase.WAIT, op.phase);
        time[0]++;
        assertNull(sheltered());
        assertNotEquals(AiEntryBase.WAIT, op.phase);
        // burst (gone) at once
        waiting();
        who.get(grenade).removed = true;
        assertNull(sheltered());
        assertNotEquals(AiEntryBase.WAIT, op.phase);
    }

    @Test
    void shelteredNotOfItOrPastThePlacesNone() {
        waiting();
        Bot two = bot(2, 6.5, 14.5, "red");
        op.members.set(0, two);
        assertNull(sheltered());
        // one of it beyond the places (none kept for it)
        op.members.clear();
        for (int i = 0; i < op.places.size(); i++) op.members.add(two);
        op.members.add(me);
        assertNull(sheltered());
    }

    @Test
    void shelteredOneDroppedFromItAsTheClockMovesNone() {
        waiting();
        who.get(me.body).alive = false;
        assertNull(sheltered());
        assertEquals(List.of(), op.members);
        assertEquals(AiEntryBase.WAIT, op.phase);
    }

    @Test
    void stepOneOfTheSlicersOnceTheSlicingIsOverToItsPlace() {
        door();
        op.slicers.add(me);
        op.phase = AiEntryBase.STACK;
        step(me, T);
        assertEquals(List.of("go " + xz(op.places.get(0)[0]) + " 0.35"), doings);
    }

    @Test
    void throwingAnEntryNotThrowingPassedOverForTheNext() {
        throwing();
        AiEntryBase.fragLast = T;
        op.phase = AiEntryBase.WAIT;
        AiEntryBase.Op<Bot, Vec3d> other = AiEntryBase.make(staff, level, me, PosLong.block(7, 0, 6), 50);
        other.members.add(me);
        other.phase = AiEntryBase.FRAG;
        other.phaseAt = T;
        other.made = T;
        other.thrower = me;
        other.door = new Vec3d(1, 1, 1);
        AiEntryBase.<Bot, Vec3d>opsMade(level).put(2L, other);
        assertSame(other.door, throwingAt(T + 1));
        assertEquals(AiEntryBase.WAIT, op.phase);
    }

    @Test
    void shelteredAnEntryNotWaitingItsClockNotMoved() {
        throwing();
        int lost = AiEntryBase.throwerLost;
        // its thrower out of time: moved by its own clock, not by the sheltering
        time[0] = T + AiEntryBase.FRAG_MAX + 5;
        assertNull(sheltered());
        assertEquals(AiEntryBase.FRAG, op.phase);
        assertSame(me, op.thrower);
        assertEquals(lost, AiEntryBase.throwerLost);
    }

    // ---- the slicing (N13a): AiEntryBase.slice, band, arc, edge, far, depthIn, sliceStep ----

    /**
     * The slicing's ground (none: the house's): stone below y 0; at y 0 the room's cells and the opening (2, 0, 5) air,
     * the rest stone unless opened (a place may stand there); air above but for what a test sets. The room x 0..4,
     * z 0..4 (room 0), its opening (2, 5) one wide going south out of it.
     */
    private VoxelRay.@Nullable Source ground;
    private final Map<Long, Integer> set = new HashMap<>();
    private final Long2IntOpenHashMap roomOf = new Long2IntOpenHashMap();
    private static final long MOUTH = PosLong.block(2, 0, 5);
    private static final int STONE = AiEntryBaseTest.STONE;

    private AiEntryBase.Op<Bot, Vec3d> sliceRoom() {
        roomOf.defaultReturnValue(AiRooms.OUTSIDE);
        for (int x = 0; x <= 4; x++)
            for (int z = 0; z <= 4; z++) roomOf.put(PosLong.block(x, 0, z), 0);
        set.put(MOUTH, (int) Voxel.AIR);
        ground = (x, y, z) -> {
            Integer v = set.get(PosLong.block(x, y, z));
            if (v != null) return v;
            if (y < 0) return STONE;
            if (y == 0) return roomOf.get(PosLong.block(x, 0, z)) >= 0 ? Voxel.AIR : STONE;
            return Voxel.AIR;
        };
        AiEntryBase.Op<Bot, Vec3d> o = new AiEntryBase.Op<>(Vec3d.ZERO);
        o.plan = new AiRooms.Plan(new int[] {25}, new long[] {PosLong.block(2, 0, 2)}, new AiRooms.Way[0], false, roomOf, new byte[1], new long[0], new long[0],
                new AiRooms.Window[0]);
        o.way = new AiRooms.Way(new long[] {MOUTH}, Dirs.S, 0, AiRooms.OUTSIDE, 1, false, new long[0], new long[0]);
        o.room = 0;
        return o;
    }

    private void open(int x, int z) {
        set.put(PosLong.block(x, 0, z), (int) Voxel.AIR);
    }

    /** the room's walls, three high: the opening's (z 5) and the rest round it (x -1 and 5, z -1) */
    private void wall() {
        for (int i = -1; i <= 5; i++)
            for (int y = 0; y < 3; y++) {
                if (i != 2 || y == 2) set.put(PosLong.block(i, y, 5), STONE);
                set.put(PosLong.block(i, y, -1), STONE);
                set.put(PosLong.block(-1, y, i), STONE);
                set.put(PosLong.block(5, y, i), STONE);
            }
    }

    private static String xz(long[] cells) {
        StringBuilder b = new StringBuilder();
        for (long c : cells) b.append(b.length() == 0 ? "" : " ").append(PosLong.blockX(c)).append(',').append(PosLong.blockZ(c));
        return b.toString();
    }

    /** an entry into the slicing's room, its fates kept; a slicer at (x, z) of it */
    private AiEntryBase.Op<Bot, Vec3d> slicing() {
        fates = true;
        AiEntryBase.fates.clear();
        return sliceRoom();
    }

    private Bot slicer(AiEntryBase.Op<Bot, Vec3d> o, int id, double x, double z) {
        Bot b = bot(id, x, z, "red");
        o.members.add(b);
        return b;
    }

    /** none found: no slicer, no fate, its clocks empty */
    private void noSlicing(AiEntryBase.Op<Bot, Vec3d> o) {
        assertFalse(AiEntryBase.slice(staff, o, level));
        assertEquals(List.of(), o.slicers);
        assertEquals(List.of(), o.arcs);
        assertEquals(0, o.arcAt.length);
        assertEquals(0, o.arcSince.length);
        assertEquals(List.of(), AiEntryBase.fates);
    }

    @Test
    void sliceBandOneTwoThreeWideAndItsEndByTheRoom() {
        long a = PosLong.block(6, 0, 10), b = PosLong.block(7, 0, 10), c = PosLong.block(8, 0, 10);
        // going north into room 0 (its a): end the last cell, the lanes to its right (along the left of north: east) none
        AiRooms.Way one = new AiRooms.Way(new long[] {b}, Dirs.S, 0, AiRooms.OUTSIDE, 1, false, new long[0], new long[0]);
        assertArrayEquals(new int[] {0, 0}, AiEntryBase.band(one, b, Dirs.N));
        AiRooms.Way two = new AiRooms.Way(new long[] {b, c}, Dirs.S, 0, AiRooms.OUTSIDE, 2, false, new long[0], new long[0]);
        assertArrayEquals(new int[] {-1, 0}, AiEntryBase.band(two, c, Dirs.N));
        assertArrayEquals(new int[] {0, 1}, AiEntryBase.band(two, b, Dirs.N));
        AiRooms.Way three = new AiRooms.Way(new long[] {a, b, c}, Dirs.S, 0, AiRooms.OUTSIDE, 3, false, new long[0], new long[0]);
        assertArrayEquals(new int[] {-2, 0}, AiEntryBase.band(three, c, Dirs.N));
        // two deep: only the cells level with its end count
        AiRooms.Way deep = new AiRooms.Way(new long[] {PosLong.block(7, 0, 11), b, PosLong.block(8, 0, 11), c}, Dirs.S, 0, AiRooms.OUTSIDE, 2, false, new long[0],
                new long[0]);
        assertArrayEquals(new int[] {-1, 0}, AiEntryBase.band(deep, c, Dirs.N));
        // wider further out: (6, 11) one aside, not level with its end
        assertArrayEquals(new int[] {0, 0}, AiEntryBase.band(new AiRooms.Way(new long[] {PosLong.block(6, 0, 11), b}, Dirs.S, 0, AiRooms.OUTSIDE, 1, false,
                new long[0], new long[0]), b, Dirs.N));
        // going west: the left of it south
        assertArrayEquals(new int[] {-2, 0}, AiEntryBase.band(new AiRooms.Way(new long[] {PosLong.block(5, 0, 6), PosLong.block(5, 0, 7), PosLong.block(5, 0, 8)},
                Dirs.E, 0, 1, 3, false, new long[0], new long[0]), PosLong.block(5, 0, 6), Dirs.W));
        // the end by the room: into b the first cell, into a the last
        AiEntryBase.Op<Bot, Vec3d> o = slicing();
        o.way = new AiRooms.Way(new long[] {PosLong.block(2, 0, 7), MOUTH}, Dirs.N, AiRooms.OUTSIDE, 0, 1, false, new long[0], new long[0]);
        set.put(PosLong.block(2, 0, 7), (int) Voxel.AIR);
        set.put(PosLong.block(2, 0, 6), (int) Voxel.AIR);
        open(5, 6);
        open(5, 8);
        slicer(o, 5, 5.5, 9.5);
        assertTrue(AiEntryBase.slice(staff, o, level));
        // (into b its end is the first cell, (2, 7): (5, 6) is behind it, depth -1; (5, 8) one out, 3 aside. From the last
        // cell, MOUTH, (5, 6) would be first)
        assertEquals("5,8", xz(o.arcs.get(0)));
        // the sides too from that end: the way's (4, 7) end two aside of MOUTH, one at x 2 on its west side, not on its line
        o = slicing();
        o.way = new AiRooms.Way(new long[] {PosLong.block(4, 0, 7), MOUTH}, Dirs.N, AiRooms.OUTSIDE, 0, 1, false, new long[0], new long[0]);
        open(1, 9);
        Bot w = slicer(o, 5, 2.5, 9.5);
        assertTrue(AiEntryBase.slice(staff, o, level));
        assertEquals(List.of(w), o.slicers);
        assertEquals("1,9", xz(o.arcs.get(0)));
    }

    @Test
    void sliceEdgeTheCellsNearestTheWallFarTheOneFurthestAside() {
        long[] cells = {PosLong.block(1, 0, 4), PosLong.block(3, 0, 4), PosLong.block(0, 0, 2), PosLong.block(4, 0, 3), PosLong.block(2, 0, 0)};
        // in north through (2, 5): one in from it at z 4
        assertEquals(1, AiEntryBase.depthIn(cells[0], MOUTH, Dirs.N));
        assertEquals(5, AiEntryBase.depthIn(cells[4], MOUTH, Dirs.N));
        assertEquals(-2, AiEntryBase.depthIn(PosLong.block(7, 0, 3), PosLong.block(5, 0, 3), Dirs.W));
        java.util.BitSet n = new java.util.BitSet();
        n.set(0, 5);
        assertEquals("{0, 1}", AiEntryBase.edge(n, cells, MOUTH, Dirs.N).toString());
        n.clear(0);
        n.clear(1);
        assertEquals("{3}", AiEntryBase.edge(n, cells, MOUTH, Dirs.N).toString());
        // far from the middle of (2, 5): (0, 2) 2 + 3, (4, 3) 2 + 2, (2, 0) 0 + 5: the first of the most
        n.set(0, 5);
        assertEquals("{2}", AiEntryBase.far(n, cells, 2.5, 5.5).toString());
        n.clear(2);
        assertEquals("{4}", AiEntryBase.far(n, cells, 2.5, 5.5).toString());
        n.clear();
        n.set(1);
        assertEquals("{1}", AiEntryBase.far(n, cells, 1.5, 4.5).toString());
    }

    @Test
    void sliceWalledRoomFarToNearEachShowingNewOneASide() {
        AiEntryBase.Op<Bot, Vec3d> o = slicing();
        wall();
        for (int x = -6; x <= 10; x++)
            for (int z = 6; z <= 12; z++) open(x, z);
        Bot a = slicer(o, 5, 7.5, 8.5), b = slicer(o, 6, -2.5, 8.5);
        // one more on each side, one on the opening's line: none of theirs
        slicer(o, 7, 9.5, 7.5);
        slicer(o, 8, 2.5, 9.5);
        slicer(o, 9, -4.5, 7.5);
        assertTrue(AiEntryBase.slice(staff, o, level));
        assertEquals(List.of(a, b), o.slicers);
        // the east one sees the room's west part, far first; its gun on the cells nearest the opening's wall of what each shows new
        assertEquals("3,10 3,8", xz(o.arcs.get(0)));
        assertEquals("1,10 1,8", xz(o.arcs.get(1)));
        assertArrayEquals(new Vec3d[] {new Vec3d(2.5, 1.2, 4.5), new Vec3d(1.5, 1.2, 3.5)}, o.arcAims.get(0));
        assertArrayEquals(new Vec3d[] {new Vec3d(2.5, 1.2, 4.5), new Vec3d(3.5, 1.2, 3.5)}, o.arcAims.get(1));
        assertSame(Vec3d[].class, o.arcAims.get(0).getClass());
        assertArrayEquals(new int[] {0, 0}, o.arcAt);
        assertArrayEquals(new long[] {Long.MIN_VALUE, Long.MIN_VALUE}, o.arcSince);
        assertEquals(List.of("slicing, side 1: 3 10 (aim 2.5 4.5) 3 8 (aim 1.5 3.5)", "slicing, side -1: 1 10 (aim 2.5 4.5) 1 8 (aim 3.5 3.5)"), AiEntryBase.fates);
        // at most points of them: one, the one showing most
        AiEntryBase.arc(staff, o, level, a, 1, 1);
        assertEquals(1, o.arcs.get(2).length);
    }

    @Test
    void sliceEqualDistancesTheWiderAngleFirst() {
        // the opening's wall alone, no side walls: from (7, 6) the room is seen round the wall's end
        AiEntryBase.Op<Bot, Vec3d> o = slicing();
        for (int x = -1; x <= 5; x++)
            for (int y = 0; y < 3; y++) if (x != 2 || y == 2) set.put(PosLong.block(x, y, 5), STONE);
        for (int x = -6; x <= 10; x++)
            for (int z = 6; z <= 12; z++) open(x, z);
        slicer(o, 5, 7.5, 8.5);
        assertTrue(AiEntryBase.slice(staff, o, level));
        // (7, 6) and (3, 10) both 5 and 1 off the opening's end (26): the wider angle (5 aside) first
        assertEquals("7,6 3,10 3,8", xz(o.arcs.get(0)));
        assertEquals(new Vec3d(4.5, 1.2, 2.5), o.arcAims.get(0)[0]);
    }

    @Test
    void sliceAllSeenFromEachOnePlaceTheFirstOfTheMost() {
        // no walls: every place sees the whole room, the rest show none new (fewer than SLICE_NEW)
        AiEntryBase.Op<Bot, Vec3d> o = slicing();
        for (int x = -6; x <= 10; x++)
            for (int z = 6; z <= 12; z++) open(x, z);
        slicer(o, 5, 7.5, 8.5);
        assertTrue(AiEntryBase.slice(staff, o, level));
        // the first of its side looked at (x then z from the least): one aside, one out
        assertEquals("3,6", xz(o.arcs.get(0)));
        // its gun on the cells nearest the opening's wall: the row z 4
        assertEquals(new Vec3d(2.5, 1.2, 4.5), o.arcAims.get(0)[0]);
        assertEquals(List.of("slicing, side 1: 3 6 (aim 2.5 4.5)"), AiEntryBase.fates);
    }

    @Test
    void sliceAPlaceOpenOnItsSideItsFiltersEachAlone() {
        // the one place (4, 7) on the east side: found
        AiEntryBase.Op<Bot, Vec3d> o = slicing();
        open(4, 7);
        slicer(o, 5, 5.5, 8.5);
        assertTrue(AiEntryBase.slice(staff, o, level));
        assertEquals("4,7", xz(o.arcs.get(0)));
        // on the opening's line, the other side, out of the circle (5 and 4 off: 41 > 36), on the wall's line (depth 0)
        int[][] off = {{2, 7}, {0, 7}, {7, 9}, {4, 5}};
        for (int[] p : off) {
            o = slicing();
            set.clear();
            open(p[0], p[1]);
            slicer(o, 5, 5.5, 8.5);
            noSlicing(o);
        }
        // in the circle at its edge (4 and 4 off: 32): found
        o = slicing();
        set.clear();
        open(6, 9);
        slicer(o, 5, 5.5, 8.5);
        assertTrue(AiEntryBase.slice(staff, o, level));
        // no floor under it, its head in a block, not open where it stands, a cell of the room, nothing seen from it
        for (int k = 0; k < 5; k++) {
            o = slicing();
            set.clear();
            open(4, 7);
            switch (k) {
                case 0 -> set.put(PosLong.block(4, -1, 7), (int) Voxel.AIR);
                case 1 -> set.put(PosLong.block(4, 1, 7), STONE);
                case 2 -> set.put(PosLong.block(4, 0, 7), STONE);
                case 3 -> roomOf.put(PosLong.block(4, 0, 7), 0);
                default -> {
                    for (int x = -6; x <= 10; x++) set.put(PosLong.block(x, 1, 6), STONE);
                }
            }
            slicer(o, 5, 5.5, 8.5);
            noSlicing(o);
            roomOf.remove(PosLong.block(4, 0, 7));
        }
    }

    @Test
    void sliceNoneToDoNoPlanNoWayATurnNoRoomTooBigNoneOfIt() {
        for (int k = 0; k < 6; k++) {
            AiEntryBase.Op<Bot, Vec3d> o = slicing();
            open(4, 7);
            slicer(o, 5, 5.5, 8.5);
            switch (k) {
                case 0 -> o.plan = null;
                case 1 -> o.way = null;
                case 2 -> o.way.turn = Dirs.E;
                case 3 -> o.room = AiRooms.OUTSIDE;
                case 4 -> o.plan = new AiRooms.Plan(new int[] {AiEntryBase.SLICE_CELLS + 1}, o.plan.mid, o.plan.ways, false, roomOf, new byte[1], new long[0], new long[0],
                        new AiRooms.Window[0]);
                default -> o.members.clear();
            }
            noSlicing(o);
        }
        // as big as it may be: sliced
        AiEntryBase.Op<Bot, Vec3d> o = slicing();
        open(4, 7);
        slicer(o, 5, 5.5, 8.5);
        o.plan = new AiRooms.Plan(new int[] {AiEntryBase.SLICE_CELLS}, o.plan.mid, o.plan.ways, false, roomOf, new byte[1], new long[0], new long[0], new AiRooms.Window[0]);
        assertTrue(AiEntryBase.slice(staff, o, level));
    }

    @Test
    void sliceOnTheLineFarFromTheOpeningsMiddleGoingWest() {
        // into the room west through (5, z): the gun on the cell furthest from (5.5, z + 0.5), its z counted too
        for (int z = 1; z <= 2; z++) {
            AiEntryBase.Op<Bot, Vec3d> o = slicing();
            long mouth = PosLong.block(5, 0, z);
            set.put(mouth, (int) Voxel.AIR);
            o.way = new AiRooms.Way(new long[] {mouth}, Dirs.E, 0, AiRooms.OUTSIDE, 1, false, new long[0], new long[0]);
            for (int x = 6; x <= 10; x++) open(x, z);
            Bot b = slicer(o, 5, 8.5, z + 0.5);
            AiEntryBase.arc(staff, o, level, b, 0, 1);
            long[] cells = o.plan.cells()[0];
            java.util.BitSet n = new java.util.BitSet();
            n.set(0, cells.length);
            long far = cells[AiEntryBase.far(n, cells, 5.5, z + 0.5).nextSetBit(0)];
            assertEquals(0, PosLong.blockX(far));
            assertEquals(new Vec3d(0.5, 1.2, PosLong.blockZ(far) + 0.5), o.arcAims.get(0)[0], "z " + z);
        }
    }

    @Test
    void sliceOnTheLineArcFromOnItTheFarthestCellAside() {
        // SLICE_LINE's look (off in the game): from on the opening's line, the gun on the cell furthest aside of what it shows
        AiEntryBase.Op<Bot, Vec3d> o = slicing();
        for (int x = -6; x <= 10; x++)
            for (int z = 6; z <= 12; z++) open(x, z);
        Bot b = slicer(o, 5, 2.5, 9.5);
        AiEntryBase.arc(staff, o, level, b, 0, 1);
        assertEquals(List.of(b), o.slicers);
        // the first on the line (z from the least): (2, 6); the room's corner (0, 0) first of the furthest from (2.5, 5.5)
        assertEquals("2,6", xz(o.arcs.get(0)));
        assertEquals(new Vec3d(0.5, 1.2, 0.5), o.arcAims.get(0)[0]);
        assertEquals(List.of("slicing, side 0: 2 6 (aim 0.5 0.5)"), AiEntryBase.fates);
    }

    // ---- sliceStep ----

    private AiEntryBase.Op<Bot, Vec3d> arcOf(Bot b) {
        AiEntryBase.Op<Bot, Vec3d> o = new AiEntryBase.Op<>(Vec3d.ZERO);
        o.slicers.add(bot(9, 0, 0, "red"));
        o.slicers.add(b);
        o.arcs.add(new long[] {1});
        o.arcs.add(new long[] {PosLong.block(3, 0, 10), PosLong.block(3, 0, 8)});
        o.arcAims.add(new Vec3d[] {Vec3d.ZERO});
        o.arcAims.add(new Vec3d[] {new Vec3d(1, 1, 1), new Vec3d(2, 2, 2)});
        o.arcAt = new int[] {0, 0};
        o.arcSince = new long[] {Long.MIN_VALUE, Long.MIN_VALUE};
        return o;
    }

    @Test
    void sliceStepOnItsWayThereADwellThenOnTheEndHalts() {
        AiEntryBase.Op<Bot, Vec3d> o = arcOf(me);
        int points = AiEntryBase.slicePoints;
        // on its way: crept to its first place, the gun on what that shows
        assertEquals(new Vec3d(1, 1, 1), AiEntryBase.sliceStep(staff, o, 1, me, T));
        assertEquals(List.of("creep 3,10"), doings);
        assertArrayEquals(new int[] {0, 0}, o.arcAt);
        // there: since now, one place stood at
        me.mover.arrived = true;
        assertEquals(new Vec3d(1, 1, 1), AiEntryBase.sliceStep(staff, o, 1, me, T + 1));
        assertEquals(T + 1, o.arcSince[1]);
        assertEquals(points + 1, AiEntryBase.slicePoints);
        // the dwell: SLICE_DWELL ticks there, then on
        AiEntryBase.sliceStep(staff, o, 1, me, T + AiEntryBase.SLICE_DWELL);
        assertEquals(0, o.arcAt[1]);
        assertEquals(T + 1, o.arcSince[1]);
        assertEquals(new Vec3d(1, 1, 1), AiEntryBase.sliceStep(staff, o, 1, me, T + 1 + AiEntryBase.SLICE_DWELL));
        assertArrayEquals(new int[] {0, 1}, o.arcAt);
        assertArrayEquals(new long[] {Long.MIN_VALUE, Long.MIN_VALUE}, o.arcSince);
        assertEquals(points + 1, AiEntryBase.slicePoints);
        // the next place, its walk failed (though "arrived"): on, none stood at
        me.mover.failed = true;
        doings.clear();
        assertEquals(new Vec3d(2, 2, 2), AiEntryBase.sliceStep(staff, o, 1, me, T + 20));
        assertEquals(List.of("creep 3,8"), doings);
        assertEquals(2, o.arcAt[1]);
        assertEquals(Long.MIN_VALUE, o.arcSince[1]);
        assertEquals(points + 1, AiEntryBase.slicePoints);
        // through its places: halted, the gun on the last's
        doings.clear();
        assertEquals(new Vec3d(2, 2, 2), AiEntryBase.sliceStep(staff, o, 1, me, T + 21));
        assertEquals(List.of("halt"), doings);
        assertEquals(2, o.arcAt[1]);
        assertEquals(0, o.arcAt[0]);
    }

    @Test
    void sliceStepFailedAfterAWhileThereOnAtOnce() {
        AiEntryBase.Op<Bot, Vec3d> o = arcOf(me);
        o.arcSince[1] = T;
        me.mover.failed = true;
        AiEntryBase.sliceStep(staff, o, 1, me, T + 3);
        assertEquals(1, o.arcAt[1]);
        assertEquals(Long.MIN_VALUE, o.arcSince[1]);
    }

    // ---- going in (N13b): AiEntryBase.entering, watchIn, fell, through, corner ----

    /** the house's way in from the south, (7, 10), its room north; me in it at (x, z) */
    private void goingIn(double x, double z) {
        drill();
        op.phase = AiEntryBase.GO;
        op.phaseAt = T;
        op.inner = new long[] {AiEntryBaseTest.at(6, 8), AiEntryBaseTest.at(8, 8)};
        AiEntryBase.goLast = T;
        move(me, x, z);
    }

    private void move(Bot b, double x, double z) {
        Who w = who.get(b.body);
        w.x = x;
        w.z = z;
    }

    private @Nullable Vec3d entering(Bot b, long tick) {
        return AiEntryBase.entering(staff, b, level, tick);
    }

    /** the west corner (from (6, 8): to (5, 8) along the wall, l 1; two thirds along, a third in) and the east one */
    private static final Vec3d WEST = new Vec3d(6.5 - 2.0 / 3, 1.1, 8.5 - 1.0 / 3), EAST = new Vec3d(8.5 + 2.0 / 3, 1.1, 8.5 - 1.0 / 3);

    @Test
    void enteringItsWindowByTheLastGoingIn() {
        goingIn(7.5, 7.5);
        assertEquals(Dirs.N, op.way.in(op.room));
        long max = AiEntryBase.GO_MAX + AiEntryBase.ENTER_AIM + AiEntryBase.HOLD_AFTER;
        // none gone in yet, before the last one, past it
        AiEntryBase.goLast = Long.MIN_VALUE;
        assertNull(entering(me, T));
        AiEntryBase.goLast = T + 1;
        assertNull(entering(me, T));
        AiEntryBase.goLast = T - max - 1;
        assertNull(entering(me, T));
        assertEquals(Long.MIN_VALUE, op.deadSeen);
        assertEquals(List.of(), doings);
        // at its end: its corner
        AiEntryBase.goLast = T - max;
        int corners = AiEntryBase.cornerAims;
        assertEquals(WEST, entering(me, T));
        assertEquals(AiEntryBase.CORNER, AiEntryBase.lookWhy);
        assertEquals(T, op.deadSeen);
        assertEquals(Map.of(me, T), op.inAt);
        assertEquals(List.of("go 6,8 0.5"), doings);
        assertEquals(corners + 1, AiEntryBase.cornerAims);
        // the next tick: counted once; done, no go
        AiEntryBase.goLast = T;
        doings.clear();
        op.done.add(me);
        assertEquals(WEST, entering(me, T + 1));
        assertEquals(List.of(), doings);
        assertEquals(corners + 1, AiEntryBase.cornerAims);
        // ENTER_AIM after it came in: none; a null answer leaves the why as it was
        AiEntryBase.lookWhy = 99;
        assertEquals(WEST, entering(me, T + AiEntryBase.ENTER_AIM));
        AiEntryBase.lookWhy = 99;
        assertNull(entering(me, T + AiEntryBase.ENTER_AIM + 1));
        assertEquals(99, AiEntryBase.lookWhy);
    }

    @Test
    void enteringOnlyItsOwnGoingInOrOverInTime() {
        goingIn(7.5, 7.5);
        Bot two = bot(2, 7.5, 7.5, "red");
        assertNull(entering(two, T));
        op.members.add(two);
        AiEntryBase.goLast = T;
        doings.clear();
        assertEquals(EAST, entering(two, T));
        // (on to its own inner place, the second)
        assertEquals(List.of("go 8,8 0.5"), doings);
        // over: still, not on to its place; stacking or with no plan, or past its time since its phase: none
        op.phase = AiEntryBase.OVER;
        doings.clear();
        assertEquals(EAST, entering(two, T));
        assertEquals(List.of(), doings);
        op.phase = AiEntryBase.STACK;
        assertNull(entering(two, T));
        op.phase = AiEntryBase.GO;
        op.phaseAt = T - AiEntryBase.GO_MAX - AiEntryBase.ENTER_AIM - AiEntryBase.HOLD_AFTER - 1;
        assertNull(entering(two, T));
        op.phaseAt = T;
        AiRooms.Plan plan = op.plan;
        op.plan = null;
        int faults = AiRooms.faults;
        assertNull(entering(two, T));
        assertEquals(faults, AiRooms.faults);
        assertEquals(AiEntryBase.GO, op.phase);
        op.plan = plan;
        // an older entry over with none for it: the next one's answer
        AiEntryBase.Op<Bot, Vec3d> older = new AiEntryBase.Op<>(Vec3d.ZERO);
        older.plan = plan;
        older.way = op.way;
        older.room = op.room;
        older.phase = AiEntryBase.OVER;
        older.phaseAt = T;
        older.members.add(me);
        older.members.add(two);
        AiEntryBase.<Bot, Vec3d>opsMade(level).clear();
        AiEntryBase.<Bot, Vec3d>opsMade(level).put(0L, older);
        AiEntryBase.<Bot, Vec3d>opsMade(level).put(1L, op);
        assertEquals(EAST, entering(two, T + 1));
        assertEquals(T + 1, older.deadSeen);
        // the third: no corner of its own (seen in the next tick: watched once a tick)
        Bot three = bot(3, 7.5, 7.5, "red");
        op.members.add(three);
        assertNull(entering(three, T + 1));
        assertNull(op.inAt.get(three));
        assertNull(entering(three, T + 2));
        assertEquals(T + 2, op.inAt.get(three));
    }

    @Test
    void enteringHeldByTheWayInAfterOneKilledInThere() {
        goingIn(7.5, 14.5);
        Bot two = bot(2, 7.5, 7.5, "red"), foe = bot(9, 7.5, 6.5, "blue");
        op.members.add(two);
        // two in, killed there by a foe alive: its eye the killer; one of it not in yet, held
        assertEquals(EAST, entering(two, T));
        assertEquals(Map.of(two, T), op.inAt);
        doings.clear();
        int held = AiEntryBase.heldAfter;
        who.get(two.body).alive = false;
        who.get(two.body).by = foe.body;
        long place = op.places.get(0)[0];
        me.mover.goal = place;
        me.mover.arrived = true;
        Vec3d killer = new Vec3d(7.5, 1.62F, 6.5);
        assertEquals(killer, entering(me, T + 1));
        assertEquals(AiEntryBase.HELD, AiEntryBase.lookWhy);
        assertEquals(T + 1, op.downIn);
        assertEquals(held + 1, AiEntryBase.heldAfter);
        assertEquals(List.of("go " + xz(place) + " 0.35", "stack " + (T + 6)), doings);
        // its goal there, not arrived: no stack; another goal: none either
        doings.clear();
        me.mover.arrived = false;
        assertEquals(killer, entering(me, T + 2));
        assertEquals(List.of("go " + xz(place) + " 0.35"), doings);
        me.mover.arrived = true;
        doings.clear();
        me.mover.goal = 0;
        assertEquals(killer, entering(me, T + 2));
        assertEquals(List.of("go " + xz(place) + " 0.35"), doings);
        // HOLD_AFTER on: none; over: none
        assertEquals(killer, entering(me, T + 1 + AiEntryBase.HOLD_AFTER));
        assertNull(entering(me, T + 2 + AiEntryBase.HOLD_AFTER));
        op.phase = AiEntryBase.OVER;
        assertNull(entering(me, T + 2));
        // in: the gun on the killer (none moved)
        op.phase = AiEntryBase.GO;
        move(me, 7.5, 8.5);
        doings.clear();
        assertEquals(killer, entering(me, T + 3));
        assertEquals(AiEntryBase.KILLER, AiEntryBase.lookWhy);
        assertEquals(List.of(), doings);
        assertEquals(held + 1, AiEntryBase.heldAfter);
        // HOLD_AFTER on: its corner's time (ENTER_AIM after it came in) past too
        assertNull(entering(me, T + 2 + AiEntryBase.HOLD_AFTER));
        // the killer's ahead of its corner: in again a tick before the kill's HOLD_AFTER is out
        op.inAt.put(me, T + 1 + AiEntryBase.HOLD_AFTER);
        assertEquals(killer, entering(me, T + 1 + AiEntryBase.HOLD_AFTER));
        assertEquals(AiEntryBase.KILLER, AiEntryBase.lookWhy);
        assertEquals(WEST, entering(me, T + 2 + AiEntryBase.HOLD_AFTER));
        assertEquals(AiEntryBase.CORNER, AiEntryBase.lookWhy);
    }

    @Test
    void enteringAFaultOverAndTheNextOnesTurn() {
        goingIn(7.5, 14.5);
        Bot two = bot(2, 7.5, 7.5, "red");
        op.members.add(two);
        assertEquals(EAST, entering(two, T));
        who.get(two.body).alive = false;
        op.places.clear();
        // (no place to be held at: the drill's fault, the entry over)
        int faults = AiRooms.faults;
        assertNull(entering(me, T + 1));
        assertEquals(faults + 1, AiRooms.faults);
        assertEquals(AiEntryBase.OVER, op.phase);
        assertEquals(T + 1, op.phaseAt);
    }

    @Test
    void fellItsKillerOrItsCornerOrWhereItFellTheFirstOnly() {
        goingIn(7.5, 7.5);
        Bot two = bot(2, 9.5, 8.5, "red"), three = bot(3, 6.5, 6.5, "red"), foe = bot(9, 7.5, 6.5, "blue");
        op.members.add(two);
        op.members.add(three);
        AiEntryBase.watchIn(staff, op, op.plan, T);
        assertEquals(3, op.inAt.size());
        // not in: not counted
        Bot four = bot(4, 7.5, 14.5, "red");
        op.members.add(four);
        AiEntryBase.fell(staff, op, op.plan, four, T + 1);
        assertEquals(Long.MIN_VALUE, op.downIn);
        // its killer down too: its side's corner (two: the second, east); none held after (all in but four)
        who.get(foe.body).alive = false;
        who.get(two.body).by = foe.body;
        int held = AiEntryBase.heldAfter;
        AiEntryBase.fell(staff, op, op.plan, two, T + 1);
        assertEquals(T + 1, op.downIn);
        assertEquals(EAST, op.killer);
        assertEquals(held + 1, AiEntryBase.heldAfter);
        // the first only
        AiEntryBase.fell(staff, op, op.plan, three, T + 2);
        assertEquals(T + 1, op.downIn);
        assertEquals(EAST, op.killer);
        // none known, no corner of its own (the third): where it fell, 1.1 up (-0.0 too as 0.0)
        op.downIn = Long.MIN_VALUE;
        who.get(three.body).x = -0.0;
        who.get(three.body).z = -0.0;
        op.inAt.put(three, T);
        op.phase = AiEntryBase.OVER;
        AiEntryBase.fell(staff, op, op.plan, three, T + 3);
        assertEquals(new Vec3d(0.0, 1.1, 0.0), op.killer);
        assertEquals(0L, Double.doubleToRawLongBits(op.killer.x()));
        assertEquals(held + 1, AiEntryBase.heldAfter);
        // all in (four gone from it): none held after
        op.downIn = Long.MIN_VALUE;
        op.phase = AiEntryBase.GO;
        op.members.remove(four);
        AiEntryBase.fell(staff, op, op.plan, three, T + 4);
        assertEquals(held + 1, AiEntryBase.heldAfter);
        // watchIn: the dead fall, the rest come in
        op.downIn = Long.MIN_VALUE;
        op.inAt.remove(two);
        op.members.add(four);
        move(four, 7.5, 9.5);
        who.get(three.body).alive = false;
        AiEntryBase.watchIn(staff, op, op.plan, T + 5);
        assertEquals(T + 5, op.downIn);
        assertEquals(T + 5, op.inAt.get(four));
        assertEquals(T + 5, op.inAt.get(two));
        assertEquals(T + 5, op.deadSeen);
    }

    @Test
    void throughInTheRoomOrOnTheWaysCellsOneUpOrDown() {
        goingIn(7.5, 14.5);
        assertFalse(AiEntryBase.through(op, op.plan, me));
        move(me, 7.5, 9.5);
        assertTrue(AiEntryBase.through(op, op.plan, me));
        long c = op.way.cells[0];
        move(me, PosLong.blockX(c) + 0.5, PosLong.blockZ(c) + 0.5);
        Who w = who.get(me.body);
        for (double y : new double[] {PosLong.blockY(c) - 1.2, PosLong.blockY(c) + 1.75}) {
            w.y = y;
            assertTrue(AiEntryBase.through(op, op.plan, me), "y " + y);
        }
        for (double y : new double[] {PosLong.blockY(c) - 1.3, PosLong.blockY(c) + 1.85}) {
            w.y = y;
            assertFalse(AiEntryBase.through(op, op.plan, me), "y " + y);
        }
        w.y = 0;
        move(me, PosLong.blockX(c) + 1.5, PosLong.blockZ(c) + 0.5);
        assertFalse(AiEntryBase.through(op, op.plan, me));
        op.way = null;
        move(me, PosLong.blockX(c) + 0.5, PosLong.blockZ(c) + 0.5);
        assertFalse(AiEntryBase.through(op, op.plan, me));
    }

    @Test
    void cornerTheFirstTwoEachToItsSideNoneOnTheLineOrAgainstTheWall() {
        goingIn(7.5, 7.5);
        assertEquals(WEST, AiEntryBase.corner(staff, op, op.plan, 0));
        assertEquals(EAST, AiEntryBase.corner(staff, op, op.plan, 1));
        assertNull(AiEntryBase.corner(staff, op, op.plan, 2));
        // on the opening's line; against the side wall
        op.inner = new long[] {AiEntryBaseTest.at(7, 8)};
        assertNull(AiEntryBase.corner(staff, op, op.plan, 0));
        op.inner = new long[] {AiEntryBaseTest.at(5, 8), AiEntryBaseTest.at(9, 6)};
        assertNull(AiEntryBase.corner(staff, op, op.plan, 0));
        assertNull(AiEntryBase.corner(staff, op, op.plan, 1));
        // the one inner place for both
        op.inner = new long[] {AiEntryBaseTest.at(8, 8)};
        assertEquals(EAST, AiEntryBase.corner(staff, op, op.plan, 1));
        assertEquals(EAST, AiEntryBase.corner(staff, op, op.plan, 0));
        op.inner = new long[0];
        assertNull(AiEntryBase.corner(staff, op, op.plan, 0));
        op.inner = new long[] {AiEntryBaseTest.at(8, 8)};
        op.way = null;
        assertNull(AiEntryBase.corner(staff, op, op.plan, 0));
    }

    @Test
    void cornerItsWalkSixteenAtMostTheThirdInOnlyInTheRoom() {
        // a long room, x 0..40, z 0..2 (room 0), its way in from the south at (2, 3)
        Long2IntOpenHashMap rooms = new Long2IntOpenHashMap();
        rooms.defaultReturnValue(AiRooms.OUTSIDE);
        for (int x = 0; x <= 40; x++)
            for (int z = 0; z <= 2; z++) rooms.put(PosLong.block(x, 0, z), 0);
        AiEntryBase.Op<Bot, Vec3d> o = new AiEntryBase.Op<>(Vec3d.ZERO);
        o.plan = new AiRooms.Plan(new int[] {123}, new long[] {PosLong.block(20, 0, 1)}, new AiRooms.Way[0], false, rooms, new byte[1], new long[0], new long[0],
                new AiRooms.Window[0]);
        o.way = new AiRooms.Way(new long[] {PosLong.block(2, 0, 3)}, Dirs.S, 0, AiRooms.OUTSIDE, 1, false, new long[0], new long[0]);
        o.room = 0;
        o.inner = new long[] {PosLong.block(3, 0, 1)};
        // from (3, 1) east 16 cells to (19, 1): l 16; a third in (16/3) is out of the room: none in
        assertEquals(new Vec3d(3.5 + 32.0 / 3, 1.1, 1.5), AiEntryBase.corner(staff, o, o.plan, 0));
        // from (3, 2): one along to (4, 2)... the walk the same, its third in (1/3) in the room
        // the room at the way's far end (b): its mouth the way's last cell, not its first
        AiRooms.Way a = o.way;
        o.way = new AiRooms.Way(new long[] {PosLong.block(9, 0, 4), PosLong.block(2, 0, 3)}, Dirs.N, AiRooms.OUTSIDE, 0, 1, false, new long[0], new long[0]);
        assertEquals(Dirs.N, o.way.in(0));
        assertEquals(new Vec3d(3.5 + 32.0 / 3, 1.1, 1.5), AiEntryBase.corner(staff, o, o.plan, 0));
        o.way = a;
        o.inner = new long[] {PosLong.block(38, 0, 2)};
        assertEquals(new Vec3d(38.5 + 2 * 2.0 / 3, 1.1, 2.5 - 2.0 / 3), AiEntryBase.corner(staff, o, o.plan, 0));
    }
}
