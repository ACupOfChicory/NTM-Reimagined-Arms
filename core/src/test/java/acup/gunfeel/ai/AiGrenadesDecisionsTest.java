package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.GameMath;
import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.GrenadeWorlds;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

class AiGrenadesDecisionsTest {
    static final VoxelRay.Source AIR = (x, y, z) -> Voxel.OPEN;
    static final VoxelRay.Source WALL = (x, y, z) -> x == 3 ? Voxel.SOLID | Voxel.SIGHT : Voxel.OPEN;

    static final class Person {
        double x, y, z, eyeY;
        int id = 42, ownerReads;
        boolean alive = true, living = true, spectator, removed;
        Body owner;
        final Body body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "x" -> x;
            case "y" -> y;
            case "z" -> z;
            case "blockX" -> GameMath.floor(x);
            case "blockY" -> GameMath.floor(y);
            case "blockZ" -> GameMath.floor(z);
            case "eye" -> { double[] out = (double[]) a[0]; out[0] = x; out[1] = y + eyeY; out[2] = z; yield null; }
            case "living" -> living;
            case "alive" -> alive;
            case "removed" -> removed;
            case "spectator" -> spectator;
            case "id" -> id;
            case "owner" -> { ownerReads++; yield owner; }
            case "equals" -> p == a[0];
            case "hashCode" -> System.identityHashCode(p);
            default -> throw new AssertionError(m.getName());
        });
    }

    static final class Bot extends AiBotBase {
        long goal = Long.MIN_VALUE;
        boolean arrived, soldier;
        CoverQuery.Spot spot;
        final AiMoverBase mover;
        Bot(Body body) {
            super(body, SensesTest.P);
            mover = new AiMoverBase(body) {
                @Override public long goal() { return goal; }
                @Override public boolean arrived() { return arrived; }
            };
        }
        @Override public AiRole role() { return AiRole.RIFLE; }
        @Override public boolean soldier() { return soldier; }
        @Override public boolean onTheMove() { return false; }
        @Override public boolean inCover() { return false; }
        @Override public boolean searching() { return false; }
        @Override public boolean fightsFallen(int id) { return false; }
        @Override public boolean fallingBack() { return false; }
        @Override public boolean marksman() { return false; }
        @Override public boolean perched() { return false; }
        @Override public boolean atPerch() { return false; }
        @Override public boolean grenadier() { return false; }
        @Override public Object serverLevel() { throw new AssertionError(); }
        @Override public WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { return mover; }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    record Danger(Object burst, double clear, boolean own) {}

    static final class Rig implements GrenadeStaffTest, AutoCloseable {
        final Object level = new Object();
        final Person mob = new Person();
        final Bot bot = new Bot(mob.body);
        final List<AiBotBase> bots = new ArrayList<>();
        final List<Body> players = new ArrayList<>(), friendly = new ArrayList<>();
        final List<String> log = new ArrayList<>(), reads = new ArrayList<>();
        final java.util.Map<Long, SectionCells> sections = new java.util.HashMap<>();
        final TacticalMapBase terrain = new TacticalMapBase(-4, 8) {
            @Override public SectionCells cells(long key) { return sections.get(key); }
            @Override protected SectionSnapshot copy(long key, int x, int y, int z, int stamp) { throw new AssertionError(); }
        };
        VoxelRay.Source src = AIR;
        boolean downFor;
        double shield;
        int keep = -1, makes, mapCalls, sourceCalls, clockReads, entityViews;
        Body[] playerBuffer;
        String note = "throw";

        Rig() {
            GrenadeWorlds.put(level, (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> {
                if (m.getName().equals("gameTime")) { clockReads++; return 100L; }
                if (m.getName().equals("minY")) return -64;
                throw new AssertionError(m.getName());
            }));
            AiGrenadesBase.journal = log::add;
        }
        AiGrenadesBase.Live live(Person p, double x, double y, double z) {
            AiGrenadesBase.Live live = AiGrenadesBase.joined(level, p.body);
            live.burst = new Vec3d(x, y, z); live.burstRef = new Vec3d(x, y, z);
            log.clear(); return live;
        }
        Danger danger(double within) {
            return AiGrenadesBase.dangerNow(this, level, mob.body, bot, within, true, (r, c, o) -> { makes++; return new Danger(r, c, o); });
        }
        List<AiGrenadesBase.Live> others(Object token) { return AiGrenadesBase.others(this, level, src, mob.body, token, Vec3d.ZERO); }
        long rings(Vec3d burst, double clear, boolean own, LongOpenHashSet tried, List<AiGrenadesBase.Live> others) {
            return AiGrenadesBase.rings(this, terrain, src, mob.body, burst, burst, clear, own, tried, others);
        }
        long refuge(Vec3d burst, double clear, boolean own, LongOpenHashSet tried) {
            return AiGrenadesBase.refugeNow(this, level, mob.body, burst, burst, clear, own, tried);
        }
        boolean near(double x, double down) { return AiGrenadesBase.ownNear(this, level, src, mob.body, x, 0, 0, down); }
        void floor() {
            for (int sx = -2; sx <= 2; sx++) for (int sz = -2; sz <= 2; sz++) {
                short[] pos = new short[256], cols = new short[257];
                for (int i = 0; i < 256; i++) { pos[i] = (short) i; cols[i] = (short) i; }
                cols[256] = 256;
                long key = PosLong.section(sx, 0, sz);
                sections.put(key, new SectionCells(key, 0, pos, new int[256], new short[256], cols, 0));
            }
        }
        void only(long... cells) {
            floor();
            LongOpenHashSet wanted = new LongOpenHashSet(cells);
            sections.replaceAll((key, old) -> {
                short[] pos = new short[256], cols = new short[257]; int n = 0;
                for (int i = 0; i < 256; i++) {
                    cols[i] = (short) n;
                    int x = (PosLong.sectionX(key) << 4) + (i & 15), z = (PosLong.sectionZ(key) << 4) + (i >> 4);
                    if (wanted.contains(PosLong.block(x, 0, z))) pos[n++] = (short) i;
                }
                cols[256] = (short) n;
                return new SectionCells(key, 0, java.util.Arrays.copyOf(pos, n), new int[n], new short[n], cols, 0);
            });
        }
        @Override public VoxelRay.Source voxels(Object l) { sourceCalls++; return src; }
        @Override public TacticalMapBase map(Object l) { mapCalls++; return terrain; }
        @Override public java.util.Collection<? extends AiBotBase> bots(Object l) { reads.add("bots"); return bots; }
        @Override public EntityView entities(Object l) {
            entityViews++;
            return (EntityView) Proxy.newProxyInstance(EntityView.class.getClassLoader(), new Class<?>[] {EntityView.class}, (p, m, a) -> {
                assertEquals("players", m.getName()); reads.add("players");
                Body[] out = (Body[]) a[0];
                playerBuffer = out;
                if (out.length < players.size()) return -players.size();
                for (int i = 0; i < players.size(); i++) out[i] = players.get(i);
                return players.size();
            });
        }
        @Override public boolean own(Body m, Body o) { return friendly.stream().anyMatch(b -> b == o); }
        @Override public boolean soldier(AiBotBase bot) { return bot.soldier(); }
        @Override public CoverQuery.Spot spot(AiBotBase bot) { return ((Bot) bot).spot; }
        @Override public boolean downFor(AiBotBase b, Body grenade) { reads.add("downFor"); return downFor; }
        @Override public double downShield(AiBotBase b, long tick) { assertEquals(100, tick); reads.add("shield"); return shield; }
        @Override public String downWhy(AiBotBase b, long tick) { reads.add("why"); return " (why)"; }
        @Override public String throwNote(AiBotBase b) { return note; }
        @Override public void appendThrowNote(AiBotBase b, String text) { note += text; }
        @Override public boolean keeps(Object l, AiBotBase b, int id, Object token, VoxelRay.Source src, int kind) {
            reads.add("keep" + kind); return kind == keep;
        }
        @Override public void close() { AiGrenadesBase.forgetLevel(level); Worlds.forget(level); AiGrenadesBase.journal = null; AiGrenadesBase.trace = false; }
    }

    @Test void dangerKeepsFirstEqualDistanceAndAllocatesOnlyForWinningCandidates() {
        try (Rig r = new Rig()) {
            assertNull(r.danger(10)); assertEquals(0, r.makes);
            Person a = new Person(), b = new Person(); a.id = 1; b.id = 2;
            var first = r.live(a, 2, 0, 0); var second = r.live(b, -2, 0, 0);
            Danger danger = r.danger(10);
            assertSame(first.burstRef, danger.burst()); assertEquals(12, danger.clear()); assertFalse(danger.own());
            assertEquals(1, r.makes); assertTrue(first.known.contains(42)); assertTrue(second.known.isEmpty());
            assertEquals(List.of("KNOW 1 42", "CHOICE 0"), r.log);
            r.makes = 0; r.log.clear(); assertSame(first.burstRef, r.danger(10).burst());
            assertEquals(1, r.makes); assertEquals(List.of("CHOICE 0"), r.log);
            first.burst = new Vec3d(4, 0, 0); second.burst = new Vec3d(1, 0, 0); r.makes = 0;
            assertSame(second.burstRef, r.danger(10).burst()); assertEquals(2, r.makes);
        }
    }

    @Test void dangerSkipsMissingRemovedOutOfRangeUnknownAndDodgeOff() {
        try (Rig r = new Rig()) {
            assertNull(AiGrenadesBase.dangerNow(r, null, null, null, 10, false, null));
            Person p = new Person(); var g = r.live(p, 10, 0, 0);
            assertNull(r.danger(10)); g.burst = null; assertNull(r.danger(10));
            g.burst = new Vec3d(1, 0, 0); p.removed = true; assertNull(r.danger(10));
            p.removed = false; p.x = Math.nextUp(24.0); assertNull(r.danger(10)); assertTrue(g.known.isEmpty());
            p.x = 24; assertNotNull(r.danger(10)); assertEquals(1, r.makes);
        }
    }

    @Test void ownSideRequiresLivingAndReferenceIdentityRatherThanIds() {
        try (Rig r = new Rig()) {
            Person p = new Person(), owner = new Person(); var g = r.live(p, 1, 0, 0);
            assertFalse(AiGrenadesBase.ownSide(r, r.mob.body, g)); assertEquals(1, p.ownerReads);
            p.owner = owner.body; assertEquals(r.mob.id, owner.id);
            assertFalse(AiGrenadesBase.ownSide(r, r.mob.body, g));
            r.friendly.add(owner.body); assertTrue(AiGrenadesBase.ownSide(r, r.mob.body, g));
            owner.living = false; assertFalse(AiGrenadesBase.ownSide(r, r.mob.body, g));
            p.owner = r.mob.body; assertTrue(AiGrenadesBase.ownSide(r, r.mob.body, g));
            r.mob.living = false; assertFalse(AiGrenadesBase.ownSide(r, r.mob.body, g));
            assertEquals(6, p.ownerReads);
        }
    }

    @Test void keepsAreOrderedEntryBunkerHatchAndShortCircuitBeforeOwnerReads() {
        for (int keep = 0; keep < 3; keep++) try (Rig r = new Rig()) {
            Person p = new Person(); p.owner = r.mob.body; r.live(p, 1, 0, 0); r.keep = keep;
            assertNull(r.danger(10)); assertEquals(1, p.ownerReads);
            assertEquals(List.of("keep0", "keep1", "keep2").subList(0, keep + 1), r.reads);
        }
    }

    @Test void ownGoalAndHysteresisUseStrictSquaredBoundaries() {
        try (Rig r = new Rig()) {
            Person p = new Person(); p.owner = r.mob.body; var g = r.live(p, 17, 0, 0);
            assertNull(r.danger(10)); assertEquals(2, p.ownerReads);
            assertNotNull(r.danger(Math.nextUp(10.0)));
            g.burst = new Vec3d(19, 0, 0); assertNull(r.danger(12));
            r.bot.goal = PosLong.block(18, 0, 0); assertNotNull(r.danger(10));
            assertEquals(18, r.danger(10).clear()); assertTrue(r.danger(10).own());
            r.bot.arrived = true; assertNull(r.danger(10));
        }
    }

    @Test void closeShieldAndTraceKeepExactlyTheOriginalOwnerReadsAndSingleNote() {
        try (Rig r = new Rig()) {
            Person p = new Person(); p.owner = r.mob.body; var g = r.live(p, 8, 0, 0);
            r.bot.soldier = true; r.downFor = true; r.shield = 0.6; r.src = WALL;
            AiGrenadesBase.trace = true;
            assertNull(r.danger(10)); assertEquals(2, p.ownerReads); assertEquals("throw", r.note);
            assertEquals(List.of("keep0", "keep1", "keep2", "downFor", "shield", "shield"), r.reads);
            r.src = AIR; p.ownerReads = 0; r.reads.clear();
            assertNotNull(r.danger(10)); assertEquals(3, p.ownerReads);
            assertEquals("throw; runs: not hidden from the burst (why)", r.note);
            assertEquals(List.of("NOTE ; runs: not hidden from the burst (why)", "CHOICE 0"), r.log);
            r.log.clear(); r.danger(10); assertEquals(List.of("CHOICE 0"), r.log);
            r.note = "throw"; r.shield = 0; r.danger(10);
            assertEquals("throw; runs: not down (why)", r.note);
            AiGrenadesBase.trace = false; r.note = "throw"; p.ownerReads = 0; r.danger(10);
            assertEquals("throw", r.note); assertEquals(2, p.ownerReads);
            r.downFor = false; AiGrenadesBase.trace = true; r.danger(10); assertEquals("throw", r.note);
            assertSame(g.burstRef, r.danger(10).burst());
        }
    }

    @Test void dangerReadsClockOnceForAllCandidatesWithoutMergingShieldCalls() {
        try (Rig r = new Rig()) {
            r.bot.soldier = true; r.downFor = true; r.shield = 0.6;
            AiGrenadesBase.trace = true;
            for (int i = 0; i < 8; i++) {
                Person p = new Person(); p.owner = r.mob.body; r.live(p, 8, 0, 0);
            }
            assertNotNull(r.danger(10));
            assertEquals(1, r.clockReads);
            assertEquals(17, r.reads.stream().filter("shield"::equals).count());
            assertEquals(1, r.reads.stream().filter("why"::equals).count());
            r.danger(10); assertEquals(2, r.clockReads);
        }
    }

    @Test void ownNearReusesViewsAndBufferButReleasesPlayersAndForgetsEachLevel() {
        try (Rig a = new Rig(); Rig b = new Rig()) {
            Person p = new Person(); p.x = 40;
            a.players.add(p.body); a.friendly.add(p.body);
            b.players.add(p.body);
            assertTrue(a.near(40, 0));
            Body[] buffer = a.playerBuffer;
            assertTrue(java.util.Arrays.stream(buffer).allMatch(java.util.Objects::isNull));
            assertFalse(b.near(40, 0)); assertSame(buffer, b.playerBuffer);
            assertTrue(a.near(40, 0)); assertSame(buffer, a.playerBuffer);
            assertEquals(1, a.entityViews); assertEquals(1, b.entityViews);
            a.players.clear(); assertFalse(a.near(40, 0));
            assertSame(buffer, a.playerBuffer);
            AiGrenadesBase.forgetLevel(a.level);
            assertFalse(a.near(40, 0)); assertEquals(2, a.entityViews);
            assertFalse(b.near(40, 0)); assertEquals(1, b.entityViews);
            AiGrenadesBase.forgetLevel(b.level);
            assertFalse(b.near(40, 0)); assertEquals(2, b.entityViews);
            assertTrue(java.util.Arrays.stream(buffer).allMatch(java.util.Objects::isNull));
        }
    }

    @Test void behindUsesBurstAndChestHeightsOnCoordinateAndVectorEntries() {
        VoxelRay.Source lowWall = (x, y, z) -> x == 3 && y == 0 ? Voxel.SOLID | Voxel.SIGHT : Voxel.OPEN;
        Vec3d burst = new Vec3d(0.25, 0, 0.25);
        assertTrue(AiGrenadesBase.behind(lowWall, burst, 4.25, 0, 0.25));
        assertTrue(AiGrenadesBase.behind(lowWall, burst.x(), burst.y(), burst.z(), 4.25, 0, 0.25));
        assertFalse(AiGrenadesBase.behind(AIR, burst.x(), burst.y(), burst.z(), 4.25, 0, 0.25));
    }

    @Test void ringsKeepAsymmetricBurstCoordinatesAndCandidateOrder() {
        try (Rig r = new Rig()) {
            r.floor(); r.mob.x = 3.25; r.mob.z = -4.75;
            Vec3d burst = new Vec3d(-8.5, 0, 6.25);
            LongOpenHashSet tried = new LongOpenHashSet();
            long expected = PosLong.block(5, 0, -5);
            assertEquals(expected, r.rings(burst, 0, true, tried, List.of()));
            assertEquals(expected, AiGrenadesBase.rings(r, r.terrain, r.src, r.mob.body, burst,
                    burst.x(), burst.y(), burst.z(), 0, true, tried, List.of()));
        }
    }

    @Test void hearingSeeingAndNaNConditionsRemainDifferent() {
        for (double x : new double[] {5, Math.nextUp(5.0), 24, Math.nextUp(24.0), Double.NaN})
            for (VoxelRay.Source src : List.of(AIR, WALL)) try (Rig r = new Rig()) {
                Person p = new Person(); p.x = x; p.id = 8; var g = r.live(p, 1, 0, 0); r.src = src;
                boolean dangerKnows = x <= 5 || x <= 24 && src == AIR;
                assertEquals(dangerKnows, r.danger(10) != null, "danger " + x);
                assertEquals(dangerKnows, g.known.contains(42));
                g.known.clear(); r.log.clear();
                boolean knows = Double.isNaN(x) || dangerKnows;
                assertEquals(knows, AiGrenadesBase.knows(r, src, r.mob.body, g), "knows " + x);
                assertEquals(knows, g.known.contains(42));
                assertEquals(knows ? List.of("KNOW 8 42") : List.of(), r.log);
                if (knows) {
                    r.log.clear(); p.x = 100;
                    assertTrue(AiGrenadesBase.knows(r, src, r.mob.body, g)); assertTrue(r.log.isEmpty());
                }
            }
    }

    @Test void othersKeepOrderTokensAndKnowledgeAndReachHandlesAnEmptyList() {
        try (Rig r = new Rig()) {
            Object token = new Vec3d(1, 0, 0);
            assertTrue(r.others(token).isEmpty());
            assertFalse(AiGrenadesBase.othersReach(r, r.level, r.mob.body, token, Vec3d.ZERO, 0));
            Person a = new Person(), b = new Person(), c = new Person(), d = new Person(); a.id = 1; b.id = 2; c.id = 3; d.id = 4;
            var first = r.live(a, 1, 0, 0); var equal = r.live(b, 1, 0, 0); var far = r.live(c, 50, 0, 0); var gone = r.live(d, 1, 0, 0);
            first.burstRef = token; c.x = 50; c.owner = r.mob.body; d.removed = true;
            assertEquals(List.of(equal, far), r.others(token)); assertTrue(first.known.isEmpty());
            assertTrue(equal.known.contains(42)); assertTrue(far.known.isEmpty());
            assertEquals(List.of("KNOW 2 42", "OTHER 2", "OTHER 3"), r.log);
            assertTrue(AiGrenadesBase.othersReach(r, r.level, r.mob.body, token, Vec3d.ZERO, 0));
            assertFalse(AiGrenadesBase.othersReach(r, r.level, r.mob.body, token, Vec3d.ZERO, PosLong.block(100, 0, 0)));
            equal.burst = null; assertEquals(List.of(far), r.others(token));
        }
    }

    @Test void inOthersKeepsStrictOwnAndEnemyRadiiAndCoverRules() {
        try (Rig r = new Rig()) {
            Person p = new Person(); var g = r.live(p, 0, 0, 0);
            for (boolean own : new boolean[] {false, true}) {
                p.owner = own ? r.mob.body : null;
                double radius = own ? 17 : 12;
                assertFalse(AiGrenadesBase.inOthers(r, AIR, r.mob.body, List.of(g), radius, 0, 0));
                assertTrue(AiGrenadesBase.inOthers(r, AIR, r.mob.body, List.of(g), Math.nextDown(radius), 0, 0));
                assertEquals(own, AiGrenadesBase.inOthers(r, WALL, r.mob.body, List.of(g), 8, 0, 0));
            }
            assertFalse(AiGrenadesBase.inOthers(r, AIR, r.mob.body, List.of(), 0, 0, 0));
        }
    }

    @Test void ringsTryEveryRadiusKeepFirstEqualScoreAndNeverChangeTried() {
        try (Rig r = new Rig()) {
            Vec3d burst = new Vec3d(-0.0, 0, 0);
            assertEquals(Long.MIN_VALUE, r.rings(burst, 0, false, new LongOpenHashSet(), List.of()));
            r.floor();
            assertEquals(PosLong.block(1, 0, 1), r.rings(burst, 0, false, new LongOpenHashSet(), List.of()));
            for (boolean own : new boolean[] {false, true}) for (double radius : own ? AiGrenadesBase.OWN_RINGS : AiGrenadesBase.RINGS) {
                LongOpenHashSet tried = new LongOpenHashSet();
                for (double earlier : own ? AiGrenadesBase.OWN_RINGS : AiGrenadesBase.RINGS) {
                    if (earlier >= radius) break;
                    for (int k = 0; k < 16; k++) {
                        double a = Math.PI * 2 * k / 16;
                        tried.add(PathSearch.snap(r.terrain, Math.cos(a) * earlier, 0, Math.sin(a) * earlier));
                    }
                }
                LongOpenHashSet before = new LongOpenHashSet(tried);
                long cell = r.rings(burst, 0, own, tried, List.of());
                assertNotEquals(Long.MIN_VALUE, cell); assertFalse(before.contains(cell)); assertEquals(before, tried);
                assertTrue(Math.hypot(PosLong.blockX(cell) + 0.5, PosLong.blockZ(cell) + 0.5) >= radius - 1);
            }
            r.sections.clear(); assertEquals(Long.MIN_VALUE, r.rings(burst, 0, true, new LongOpenHashSet(), List.of()));
        }
    }

    @Test void refugeFallsBackWithoutOthersOrASecondBudgetChargeAndGetsPortsOnce() {
        try (Rig r = new Rig()) {
            r.floor(); r.mob.x = 0.5; r.mob.z = 0.5;
            Person other = new Person(); other.owner = r.mob.body;
            r.live(other, 5, 0, 0.5);
            r.live(new Person(), -5, 0, 0.5);
            // One hostile burst near each far exit blocks the remaining directions.
            for (double z : new double[] {-16, 16}) { Person p = new Person(); p.owner = r.mob.body; r.live(p, 0, 0, z); }
            for (double x : new double[] {-16, 16}) { Person p = new Person(); p.owner = r.mob.body; r.live(p, x, 0, 0); }
            Vec3d burst = new Vec3d(-1, 0, 0.5);
            LongOpenHashSet tried = new LongOpenHashSet();
            long wanted = r.rings(burst, 12, false, tried, List.of());
            assertNotEquals(Long.MIN_VALUE, wanted);
            assertEquals(Long.MIN_VALUE, r.rings(burst, 12, false, tried, r.others(burst)));
            assertTrue(AiGrenadesBase.mayRefuge(r.level, 100));
            assertEquals(wanted, r.refuge(burst, 12, false, tried));
            assertEquals(1, r.mapCalls); assertEquals(1, r.sourceCalls);
            for (int i = 0; i < 5; i++) assertTrue(AiGrenadesBase.mayRefuge(r.level, 100));
            assertFalse(AiGrenadesBase.mayRefuge(r.level, 100));
        }
    }

    @Test void ringsRespectHereTriedCoverOutBoundaryAndNeverMoveNearerWithoutCover() {
        try (Rig r = new Rig()) {
            r.mob.x = 0.5; r.mob.z = 0.5;
            LongOpenHashSet tried = new LongOpenHashSet();
            Vec3d burst = new Vec3d(8.5, 0, 0.5);
            long cell = PosLong.block(1, 0, 0);
            r.only(cell); assertEquals(Long.MIN_VALUE, r.rings(burst, 12, false, tried, List.of()));
            r.src = WALL;
            assertEquals(cell, r.rings(burst, 12, false, tried, List.of()));
            assertEquals(Long.MIN_VALUE, r.rings(burst, 12, true, tried, List.of()));
            tried.add(cell); assertEquals(Long.MIN_VALUE, r.rings(burst, 12, false, tried, List.of()));
            assertEquals(new LongOpenHashSet(new long[] {cell}), tried); tried.clear();
            r.only(PosLong.block(0, 0, 0)); assertEquals(Long.MIN_VALUE, r.rings(burst, 0, false, tried, List.of()));
            r.src = AIR; r.only(PosLong.block(-1, 0, 0));
            assertEquals(Long.MIN_VALUE, r.rings(new Vec3d(-20, 0, 0.5), 12, false, tried, List.of()));
            r.only(PosLong.block(2, 0, 0));
            assertEquals(PosLong.block(2, 0, 0), r.rings(new Vec3d(-1, 0, 0.5), 3.5, true, tried, List.of()));
            assertEquals(Long.MIN_VALUE, r.rings(new Vec3d(-1, 0, 0.5), Math.nextUp(3.5), true, tried, List.of()));
        }
    }

    @Test void ownNearChecksSelfFriendsGoalsSpotsPeeksPlayersAndShieldLast() {
        try (Rig r = new Rig()) {
            assertTrue(r.near(0, 0)); assertTrue(r.near(Math.nextDown(6.0), 0.6));
            assertTrue(r.reads.isEmpty()); assertFalse(r.near(17, 0));
            r.reads.clear(); int[] rays = {0};
            r.src = (x, y, z) -> { rays[0]++; assertTrue(r.reads.contains("players")); return Voxel.OPEN; };
            assertTrue(r.near(6, 0.6)); assertTrue(rays[0] > 0);
            Person friend = new Person(); friend.x = 100; Bot bot = new Bot(friend.body); r.bots.add(bot); r.friendly.add(friend.body);
            int before = rays[0];
            bot.goal = PosLong.block(40, 0, 0); assertTrue(r.near(40, 0)); assertEquals(before, rays[0]);
            friend.alive = false; assertFalse(r.near(40, 0)); friend.alive = true; bot.goal = Long.MIN_VALUE;
            bot.soldier = true; bot.spot = new CoverQuery.Spot(PosLong.block(40, 0, 0), 0, 0, false, Long.MIN_VALUE, new long[0]);
            assertTrue(r.near(40, 0));
            bot.spot = new CoverQuery.Spot(PosLong.block(90, 0, 0), 0, 0, false, PosLong.block(40, 0, 0), new long[0]);
            assertTrue(r.near(40, 0)); bot.spot = null;
            friend.x = 40; assertTrue(r.near(40, 0)); r.friendly.clear(); assertFalse(r.near(40, 0));
            r.bots.clear(); Person player = new Person(); player.x = 40; r.players.add(player.body); r.friendly.add(player.body);
            assertTrue(r.near(40, 0)); player.spectator = true; assertFalse(r.near(40, 0));
            player.spectator = false; player.alive = false; assertFalse(r.near(40, 0));
            r.bots.add(r.bot); assertFalse(r.near(40, 0));
            r.src = WALL; assertFalse(r.near(8, 0.6));
        }
    }
}
