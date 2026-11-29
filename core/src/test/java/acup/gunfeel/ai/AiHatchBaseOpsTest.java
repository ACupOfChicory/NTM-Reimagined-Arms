package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.WorldView;

// An operation's state and questions without the game: the reads of bodies go to a journal,
// the way round is looked for by the real PathSearch over cells set by hand.
class AiHatchBaseOpsTest {
    private final Object level = new Object();
    private final Object otherLevel = new Object();
    private final List<String> reads = new ArrayList<>();
    private final List<Body> players = new ArrayList<>();
    private final AiBotsBase.PerLevelBase<Bot> registry = new AiBotsBase.PerLevelBase<>();
    private int serial, maps, voxels, playerCalls;
    private Body[] playerBuffer;
    private boolean grenades = true, entry = true, smoke = true, shield;
    private boolean failAlive;
    private final int[] counters = {AiHatchBase.bypassMissing, AiHatchBase.bypassDropped, AiHatchBase.noFrag, AiHatchBase.deepNoFrag};
    private final int[] none = AiHatchBase.bypassNone.clone();
    private final String last = AiHatchBase.bypassLast;
    private final boolean bypassOn = AiHatchBase.bypassOn;

    private final class Pawn {
        final int id = ++serial;
        double x = 3.5, y = 10, z = 0.5;
        boolean alive = true, removed, player, spectator, tagged;
        String team = "a";
        final Body body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            reads.add(id + "." + m.getName());
            return switch (m.getName()) {
                case "id" -> id;
                case "x" -> x;
                case "y" -> y;
                case "z" -> z;
                case "alive" -> { if (failAlive) throw new IllegalStateException("alive"); yield alive; }
                case "removed" -> removed;
                case "player" -> player;
                case "spectator" -> spectator;
                case "tagged" -> tagged;
                case "team" -> team;
                case "level" -> level;
                case "bbHeight" -> 1.8F;
                case "hashCode" -> id;
                case "equals" -> p == a[0];
                default -> throw new AssertionError(m.getName());
            };
        });
    }

    private final class Bot extends AiBotBase {
        final Pawn p;
        Bot(Pawn p) { super(p.body, SensesTest.P); this.p = p; }
        @Override public Object serverLevel() { return level; }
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
        @Override public WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private Bot bot() {
        Bot b = new Bot(new Pawn());
        registry.bots.put(b.p.id, b);
        AiBotsBase.LEVELS.put(level, registry);
        return b;
    }

    private static long cell(int x, int y, int z) { return PosLong.block(x, y, z); }
    private static AiHatchBase.Shaft shaft(int top) {
        return new AiHatchBase.Shaft(cell(2, top + 1, 0), cell(0, top, 0), cell(0, 0, 0), cell(1, 0, 0), cell(0, top + 1, 0), top + 1, cell(4, top + 1, 0));
    }
    private AiHatchBase.Op<Bot, Object> op(Bot... members) {
        return new AiHatchBase.Op<>("a", shaft(10), null, new ArrayList<>(List.of(members)), null, 100);
    }
    private AiHatchBase.PerLevel<Bot, Object> state() { return AiHatchBase.of(level); }

    private TargetMemory.Contact contact(Bot b, boolean visible) {
        TargetMemory.Contact k = new TargetMemory.Contact(99);
        k.state = visible ? TargetMemory.State.VISIBLE : TargetMemory.State.LOST;
        k.x = k.lostX = 0.5;
        k.y = k.lostY = 0;
        k.z = k.lostZ = 0.5;
        b.memory.contacts().add(k);
        return k;
    }

    private final EntityView entities = (EntityView) Proxy.newProxyInstance(EntityView.class.getClassLoader(), new Class<?>[] {EntityView.class}, (p, m, a) -> {
        assertEquals("players", m.getName());
        playerCalls++;
        Body[] out = (Body[]) a[0];
        playerBuffer = out;
        if (out.length < players.size()) return -players.size();
        for (int i = 0; i < players.size(); i++) out[i] = players.get(i);
        return players.size();
    });

    private final class MapCells extends TacticalMapBase {
        final Map<Long, SectionCells> cells = new HashMap<>();
        final List<int[]> wanted = new ArrayList<>();
        boolean missing;
        MapCells() { super(-128, 128); }
        @Override public SectionSnapshot copy(long key, int x, int y, int z, int version) { throw new AssertionError(); }
        @Override public SectionCells cells(long key) {
            SectionCells s = cells.get(key);
            return s != null || missing ? s : new SectionCells(key, 1, new short[0], new int[0], new short[0], new short[257], 0);
        }
        @Override public byte voxel(int x, int y, int z) { return Voxel.AIR; }
        @Override public void want(int x, int y, int z, int rx, int ry) { wanted.add(new int[] {x, y, z, rx, ry}); }
        void corridor(int x0, int x1, int y, int z) {
            Map<Long, List<Short>> parts = new HashMap<>();
            for (int x = x0; x <= x1; x++) parts.computeIfAbsent(PosLong.section(x >> 4, y >> 4, z >> 4), k -> new ArrayList<>())
                    .add((short) (((y & 15) << 8) | ((z & 15) << 4) | (x & 15)));
            for (var e : parts.entrySet()) {
                List<Short> ps = e.getValue();
                short[] pos = new short[ps.size()], flags = new short[ps.size()], starts = new short[257];
                Arrays.fill(flags, (short) SectionCells.HEAD3);
                int i = 0;
                for (int col = 0; col < 256; col++) {
                    starts[col] = (short) i;
                    for (short p : ps) if ((p & 255) == col) pos[i++] = p;
                }
                starts[256] = (short) i;
                cells.put(e.getKey(), new SectionCells(e.getKey(), 1, pos, new int[i], flags, starts, 0));
            }
        }
    }
    private final MapCells map = new MapCells();
    private final AiHatchBase.Ops staff = new AiHatchBase.Ops() {
        @Override public WorldView view(Object l) { throw new AssertionError(); }
        @Override public TacticalMapBase map(Object l) { assertSame(level, l); maps++; return map; }
        @Override public VoxelRay.Source voxels(Object l) { assertSame(level, l); voxels++; return (x, y, z) -> shield ? AiEntryBaseTest.STONE : Voxel.AIR; }
        @Override public EntityView entities(Object l) { assertSame(level, l); return entities; }
        @Override public boolean grenadesOn() { reads.add("grenades"); return grenades; }
        @Override public boolean entryFrag() { reads.add("entry"); return entry; }
        @Override public boolean smokeReady() { reads.add("smoke"); return smoke; }
    };

    @AfterEach void restore() {
        AiHatchBase.bypassMissing = counters[0];
        AiHatchBase.bypassDropped = counters[1];
        AiHatchBase.noFrag = counters[2];
        AiHatchBase.deepNoFrag = counters[3];
        System.arraycopy(none, 0, AiHatchBase.bypassNone, 0, none.length);
        AiHatchBase.bypassLast = last;
        AiHatchBase.bypassOn = bypassOn;
        AiHatchBase.forget(level);
        AiHatchBase.forget(otherLevel);
        AiBotsBase.LEVELS.remove(level);
    }

    @Test void perLevelForgetAndOpOrder() {
        Bot a = bot(), b = bot();
        Object hatch = new Object();
        var op = new AiHatchBase.Op<>("a", shaft(10), hatch, new ArrayList<>(List.of(a, b)), a, 45);
        assertSame(hatch, op.hatch);
        assertEquals(45, op.made);
        assertEquals(45, op.phaseAt);
        assertEquals(45, op.lastStep);
        assertEquals(AiHatchBase.GATHER, op.phase);
        assertEquals(-1, op.fragId);
        assertEquals(AiHatchBase.SPACING, op.spacing);
        assertEquals(Long.MIN_VALUE / 2, op.blastAt);
        assertEquals(Long.MIN_VALUE, op.smokeAt);
        assertEquals(List.of(b), op.order());
        assertEquals(List.of(a, b), op.members);
        assertEquals(List.of(a, b), op(a, b).order());
        assertNotSame(op.order(), op.order());
        assertNull(AiHatchBase.get(level));
        var l = state();
        assertSame(l, state());
        assertSame(l, AiHatchBase.get(level));
        assertNotSame(l, AiHatchBase.of(otherLevel));
        l.ops.put("a", op(a, b));
        l.next.put("a", 3L); l.held.put(4L, 5L); l.costly.put(6L, 7L); l.switched.put("a", 8L);
        assertInstanceOf(HashMap.class, l.ops);
        assertInstanceOf(HashMap.class, l.next);
        assertInstanceOf(HashMap.class, l.held);
        assertInstanceOf(HashMap.class, l.costly);
        assertInstanceOf(HashMap.class, l.bypass);
        assertInstanceOf(HashMap.class, l.switched);
        AiHatchBase.forget(level);
        assertNull(AiHatchBase.get(level));
        assertNotNull(AiHatchBase.get(otherLevel));
        assertNotSame(l, state());
    }

    @Test void phase() {
        var op = op(bot());
        AiHatchBase.phase(op, AiHatchBase.HELD, 222);
        assertEquals(AiHatchBase.HELD, op.phase);
        assertEquals(222, op.phaseAt);
        assertEquals(100, op.lastStep);
    }

    @Test void at() {
        Bot b = bot();
        b.p.x = 2.5; b.p.z = 0.5; b.p.y = 0;
        assertTrue(AiHatchBase.at(b, cell(0, 0, 0), 2));
        b.p.x = Math.nextUp(2.5);
        assertFalse(AiHatchBase.at(b, cell(0, 0, 0), 2));
        b.p.x = 0.5;
        for (double y : new double[] {1.2, -1.2}) { b.p.y = y; assertTrue(AiHatchBase.at(b, cell(0, 0, 0), 2)); }
        for (double y : new double[] {Math.nextUp(1.2), Math.nextDown(-1.2)}) { b.p.y = y; assertFalse(AiHatchBase.at(b, cell(0, 0, 0), 2)); }
        b.p.y = 0; b.p.z = 2.5;
        assertTrue(AiHatchBase.at(b, cell(0, 0, 0), 2));
        b.p.z = Math.nextUp(2.5);
        assertFalse(AiHatchBase.at(b, cell(0, 0, 0), 2));
    }

    @Test void climbingAndAnyClimbing() {
        Bot b = bot(); var op = op(b);
        assertFalse(AiHatchBase.climbing(op, b, 0));
        assertFalse(AiHatchBase.anyClimbing(op, 0));
        op.sent.put(b, 100L);
        long limit = 100 + AiHatchBase.CLIMB_BASE + AiHatchBase.CLIMB_RUNG * op.shaft.rungs;
        assertTrue(AiHatchBase.climbing(op, b, limit));
        assertTrue(AiHatchBase.anyClimbing(op, limit));
        assertFalse(AiHatchBase.climbing(op, b, limit + 1));
        assertFalse(AiHatchBase.anyClimbing(op, limit + 1));
        op.downs.add(b); assertFalse(AiHatchBase.climbing(op, b, 100));
        op.downs.clear(); op.backing.add(b); assertFalse(AiHatchBase.climbing(op, b, 100));
        op.backing.clear(); b.active = false; assertFalse(AiHatchBase.anyClimbing(op, 100));
        b.active = true; b.p.alive = false; assertFalse(AiHatchBase.anyClimbing(op, 100));
        b.p.alive = true; b.p.removed = true; assertFalse(AiHatchBase.anyClimbing(op, 100));
    }

    @Test void looksDown() {
        Bot b = bot();
        assertFalse(AiHatchBase.looksDown(b, shaft(10)));
        TargetMemory.Contact k = contact(b, false);
        assertTrue(AiHatchBase.looksDown(b, shaft(10)));
        k.lostY = 20;
        assertFalse(AiHatchBase.looksDown(b, shaft(10)));
    }

    @Test void near() {
        assertTrue(AiHatchBase.near(8, 3, 0, 0, 0, 0));
        assertTrue(AiHatchBase.near(0, -1000, -8, 0, 0, 0));
        assertFalse(AiHatchBase.near(Math.nextUp(8.0), 3, 0, 0, 0, 0));
        assertFalse(AiHatchBase.near(0, 3, Math.nextDown(-8.0), 0, 0, 0));
        assertFalse(AiHatchBase.near(0, Math.nextUp(3.0), 0, 0, 0, 0));
        assertTrue(AiHatchBase.near(14, 12, -3, 6, 9, -3));
    }

    @Test void signOnLadderBoundariesAndPriority() {
        Bot a = bot(), b = bot(); var op = op(a, b);
        assertEquals(-1, AiHatchBase.sign(op, 100));
        op.sent.put(a, 50L); a.p.alive = false;
        contact(b, true); op.holder = a;
        assertEquals(0, AiHatchBase.sign(op, 100));
        // the members in their order: one at the hatch seeing a foe before one fallen on the ladder gives 1
        op.members.clear(); op.members.addAll(List.of(b, a));
        assertEquals(1, AiHatchBase.sign(op, 100));
        op.members.clear(); op.members.addAll(List.of(a, b)); b.memory.contacts().clear(); op.holder = null;
        a.p.alive = true;
        a.memory.heard(0.5, 9.999, 0.5, 99, false, true); a.memory.shot(99);
        assertEquals(0, AiHatchBase.sign(op, 100));
        a.memory.shot(98); assertEquals(-1, AiHatchBase.sign(op, 100));
        a.memory.shot(99); a.memory.heard(0.5, 10, 0.5, 99, false, true);
        assertEquals(-1, AiHatchBase.sign(op, 100));
        a.memory.heard(0.5, 9, 0.5, 99, false, false);
        assertEquals(-1, AiHatchBase.sign(op, 100));
        op.downs.add(a); a.p.alive = false; op.holder = a;
        assertEquals(2, AiHatchBase.sign(op, 100));
        op.holder = null; assertEquals(-1, AiHatchBase.sign(op, 100));
        op.downs.clear(); op.backing.add(a); assertEquals(-1, AiHatchBase.sign(op, 100));
    }

    @Test void signVisibleAndNoiseBoundaries() {
        Bot b = bot(); var op = op(b);
        var k = contact(b, false);
        assertEquals(-1, AiHatchBase.sign(op, 100));
        k.state = TargetMemory.State.GLIMPSED; assertEquals(-1, AiHatchBase.sign(op, 100));
        k.state = TargetMemory.State.VISIBLE; assertEquals(1, AiHatchBase.sign(op, 100));
        k.x = 8.5; k.y = 3; assertEquals(1, AiHatchBase.sign(op, 100));
        k.x = Math.nextUp(8.5); assertEquals(-1, AiHatchBase.sign(op, 100));
        b.memory.contacts().clear();
        b.memory.heard(0.5, 0, 0.5, 60, true, true);
        assertEquals(1, AiHatchBase.sign(op, 100));
        assertEquals(-1, AiHatchBase.sign(op, 101));
        op.blastAt = 55; assertEquals(-1, AiHatchBase.sign(op, 100));
        op.blastAt = 54; assertEquals(1, AiHatchBase.sign(op, 100));
        op.blastAt = 65; assertEquals(-1, AiHatchBase.sign(op, 100));
        op.blastAt = 66; assertEquals(1, AiHatchBase.sign(op, 100));
        b.memory.heard(0.5, 0, 0.5, 60, false, true);
        assertEquals(-1, AiHatchBase.sign(op, 100));
        b.memory.heard(0.5, 4, 0.5, 60, true, true);
        assertEquals(-1, AiHatchBase.sign(op, 100));
        b.p.alive = false; b.memory.heard(0.5, 0, 0.5, 60, true, true);
        assertEquals(-1, AiHatchBase.sign(op, 100));
    }

    @Test void signHolder() {
        Bot a = bot(), b = bot(), c = bot(); var op = op(a, b, c);
        op.holder = a; op.downs.add(a); op.sent.put(a, 0L); a.memory.shot(60);
        assertEquals(2, AiHatchBase.sign(op, 100));
        assertEquals(-1, AiHatchBase.sign(op, 101));
        op.smokeAt = 0; assertEquals(-1, AiHatchBase.sign(op, 100));
        op.smokeAt = Long.MIN_VALUE; op.downs.add(b); assertEquals(-1, AiHatchBase.sign(op, 100));
        op.downs.remove(b); a.p.alive = false; assertEquals(2, AiHatchBase.sign(op, 100));
        b.p.alive = false; c.p.alive = false; assertEquals(-1, AiHatchBase.sign(op, 100));
        b.p.alive = true; op.downs.add(b); assertEquals(-1, AiHatchBase.sign(op, 100));
        c.p.alive = true; assertEquals(2, AiHatchBase.sign(op, 100));
        op.downs.add(c); assertEquals(-1, AiHatchBase.sign(op, 100));
        a.p.alive = true; assertEquals(-1, AiHatchBase.sign(op, 100));
        var alone = op(a); alone.holder = a; alone.sent.put(a, 0L); alone.downs.add(a); a.memory.shot(100);
        assertEquals(-1, AiHatchBase.sign(alone, 100));
    }

    private int find(AiHatchBase.Shaft sh, int through, long start, long goal) {
        return AiHatchBase.bypassFind(staff, state(), level, "a", sh, start, goal, through, 100);
    }

    @Test void bypassAndBypassFind() {
        map.corridor(0, 20, 0, 0);
        var sh = shaft(10);
        assertEquals(1, find(sh, 20, cell(0, 0, 0), cell(20, 0, 0)));
        assertEquals(1, maps);
        var by = state().bypass.get("a");
        assertEquals(sh.top, by.top()); assertEquals(1, by.y0()); assertEquals(9, by.y1());
        assertEquals(2500, by.until()); assertEquals(100, by.made());
        assertTrue(AiHatchBase.bypass(staff, state(), level, "a", sh, cell(0, 0, 0), cell(20, 0, 0), 20, 100));
        AiHatchBase.bypassOn = false;
        assertEquals(0, find(sh, 20, cell(0, 0, 0), cell(20, 0, 0)));
        assertFalse(AiHatchBase.bypass(staff, state(), level, "a", sh, cell(0, 0, 0), cell(20, 0, 0), 20, 100));
        assertEquals(2, maps);
        AiHatchBase.bypassOn = true; state().switched.put("a", sh.top);
        assertEquals(0, find(sh, 20, cell(0, 0, 0), cell(20, 0, 0)));
        assertEquals(2, maps);
        state().switched.put("a", sh.top + 1);
        assertEquals(1, find(sh, 20, cell(0, 0, 0), cell(20, 0, 0)));
        assertEquals(3, maps);
        assertTrue(AiHatchBase.bypassLast.startsWith("reached true, "));
    }

    @Test void bypassFindNoneAndColumn() {
        assertEquals(0, find(shaft(10), 20, cell(0, 0, 0), cell(20, 0, 0)));
        assertEquals(none[0] + 1, AiHatchBase.bypassNone[0]);
        assertEquals(1, maps);
        map.corridor(0, 20, 5, 0);
        assertEquals(0, find(shaft(10), 20, cell(0, 5, 0), cell(20, 5, 0)));
        assertEquals(none[0] + 2, AiHatchBase.bypassNone[0]);
        assertTrue(AiHatchBase.bypassLast.endsWith("on the column true"));
        assertTrue(state().bypass.isEmpty());
    }

    @Test void bypassFindTimesAndMoreSeparately() {
        map.corridor(0, 150, 0, 0);
        // the real search: the goal is reached within 1.5, 150 cells up to x149
        PathSearch.Result r = PathSearch.find(map, cell(0, 0, 0), cell(150, 0, 0), 1.5, AiHatchBase.BYPASS_NODES, PathSearch.Cost.NONE, true);
        assertEquals(150, r.cells.length);
        assertEquals(1, find(shaft(10), 50, cell(0, 0, 0), cell(150, 0, 0)));
        assertEquals(0, find(shaft(10), 49, cell(0, 0, 0), cell(150, 0, 0)));
        map.cells.clear(); map.corridor(0, 75, 0, 0);
        assertEquals(1, find(shaft(10), 15, cell(0, 0, 0), cell(75, 0, 0)));
        assertEquals(0, find(shaft(10), 14, cell(0, 0, 0), cell(75, 0, 0)));
        assertEquals(none[1] + 2, AiHatchBase.bypassNone[1]);
    }

    @Test void bypassFindMissingWants32AndSignedSectionCoordinates() {
        map.missing = true;
        map.corridor(-600, 600, -17, -17);
        long start = cell(-1, -17, -17), goal = cell(10000, -17, -17);
        PathSearch.Result r = PathSearch.find(map, start, goal, 1.5, AiHatchBase.BYPASS_NODES, PathSearch.Cost.NONE, true);
        assertTrue(r.missing.length > 32, "more than 32 sections missing: " + r.missing.length);
        assertEquals(-1, find(shaft(10), 1, start, goal));
        assertEquals(2, maps);
        assertEquals(32, map.wanted.size());
        for (int i = 0; i < 32; i++) {
            long k = r.missing[i];
            assertArrayEquals(new int[] {PosLong.sectionToBlock(PosLong.sectionX(k), 8), PosLong.sectionToBlock(PosLong.sectionY(k), 8),
                    PosLong.sectionToBlock(PosLong.sectionZ(k), 8), 8, 8}, map.wanted.get(i));
        }
        assertEquals(counters[0] + 1, AiHatchBase.bypassMissing);
        assertTrue(state().bypass.isEmpty());
        assertFalse(AiHatchBase.bypass(staff, state(), level, "a", shaft(10), start, goal, 1, 100));
    }

    @Test void bypassFindReachedOnColumnButMissingAndSingleMapWhenReached() {
        map.missing = true; map.corridor(0, 20, 5, 0);
        assertEquals(-1, find(shaft(10), 20, cell(0, 5, 0), cell(20, 5, 0)));
        assertEquals(2, maps); assertFalse(map.wanted.isEmpty());
        assertTrue(AiHatchBase.bypassLast.startsWith("reached true"));
        assertTrue(AiHatchBase.bypassLast.endsWith("on the column true"));
        map.cells.clear(); map.corridor(0, 20, 0, 0); map.wanted.clear(); maps = 0;
        assertEquals(1, find(shaft(10), 20, cell(0, 0, 0), cell(20, 0, 0)));
        assertEquals(1, maps); assertTrue(map.wanted.isEmpty());
    }

    @Test void avoid() {
        Bot b = bot();
        assertSame(PathSearch.Cost.NONE, AiHatchBase.avoid(b, level, 0));
        var l = state();
        assertSame(PathSearch.Cost.NONE, AiHatchBase.avoid(b, level, 0));
        var by = new AiHatchBase.Bypass(99, 0, 0, 1, 9, 500, 100);
        l.bypass.put("other", by);
        assertSame(PathSearch.Cost.NONE, AiHatchBase.avoid(b, level, 0));
        l.bypass.put("a", by);
        b.memory.shot(200);
        PathSearch.Cost cost = AiHatchBase.avoid(b, level, 499);
        assertEquals(1000F, cost.extra(0, 1, 0)); assertEquals(1000F, cost.extra(0, 9, 0));
        for (int[] p : new int[][] {{1, 1, 0}, {0, 1, 1}, {0, 0, 0}, {0, 10, 0}}) assertEquals(0F, cost.extra(p[0], p[1], p[2]));
        b.memory.shot(201); b.p.x = 2.5;
        assertNotSame(PathSearch.Cost.NONE, AiHatchBase.avoid(b, level, 499));
        b.p.x = Math.nextUp(2.5); l.next.put("a", 1000L);
        assertSame(PathSearch.Cost.NONE, AiHatchBase.avoid(b, level, 499));
        assertFalse(l.bypass.containsKey("a")); assertEquals(99L, l.switched.get("a")); assertFalse(l.next.containsKey("a"));
        assertEquals(counters[1] + 1, AiHatchBase.bypassDropped);
        l.bypass.put("a", by);
        assertSame(PathSearch.Cost.NONE, AiHatchBase.avoid(b, level, 500));
        assertFalse(l.bypass.containsKey("a"));
        assertEquals(counters[1] + 1, AiHatchBase.bypassDropped);
    }

    @Test void lost() {
        Bot b = bot(); var op = op(b);
        assertFalse(AiHatchBase.lost(op));
        b.p.alive = false; assertFalse(AiHatchBase.lost(op));
        op.sent.put(b, 1L); assertTrue(AiHatchBase.lost(op));
        b.p.alive = true; assertFalse(AiHatchBase.lost(op));
    }

    @Test void deep() {
        assertFalse(AiHatchBase.deep(shaft(10)));
        assertTrue(AiHatchBase.deep(shaft(60)));
        int atFuse = -1;
        for (int top = 0; top < 150; top++) {
            int total = AiHatchBase.fallTicks(top + 1.5) + AiHatchBase.FUSE_LEFT;
            assertEquals(total > AiGrenadesBase.FUSE, AiHatchBase.deep(shaft(top)));
            if (total == AiGrenadesBase.FUSE) atFuse = top;
        }
        assertTrue(atFuse >= 0, "a shaft right at the fuse's edge");
    }

    @Test void smokeFirst() {
        Bot a = bot(), b = bot(); var op = op(a, b); a.smokes = 1; b.smokes = 1;
        smoke = false; assertFalse(AiHatchBase.smokeFirst(staff, op));
        assertEquals(List.of("smoke"), reads);
        smoke = true; assertFalse(AiHatchBase.smokeFirst(staff, op));
        contact(a, false);
        assertTrue(AiHatchBase.smokeFirst(staff, op)); assertSame(a, op.smoker);
        a.p.x = 0.5; assertTrue(AiHatchBase.smokeFirst(staff, op)); assertSame(b, op.smoker);
        b.smokes = 0; assertFalse(AiHatchBase.smokeFirst(staff, op)); assertNull(op.smoker);
        b.smokes = 1; b.p.alive = false; assertFalse(AiHatchBase.smokeFirst(staff, op));
        b.p.alive = true; a.p.alive = false; assertFalse(AiHatchBase.smokeFirst(staff, op));
        a.p.alive = true;
        var guarded = new AiHatchBase.Op<>("a", shaft(10), null, List.of(a, b), b, 0);
        assertFalse(AiHatchBase.smokeFirst(staff, guarded));
    }

    @Test void thrower() {
        Bot a = bot(), b = bot(); var op = op(a, b); a.grenades = b.grenades = 1;
        int initial = AiHatchBase.noFrag;
        a.p.x = 10; b.p.x = 4;
        assertSame(b, AiHatchBase.thrower(staff, op));
        assertEquals(initial, AiHatchBase.noFrag);
        a.p.x = b.p.x; assertSame(a, AiHatchBase.thrower(staff, op));
        var guarded = new AiHatchBase.Op<>("a", shaft(10), null, List.of(a, b), a, 0);
        assertSame(b, AiHatchBase.thrower(staff, guarded));
        b.grenades = 0; assertNull(AiHatchBase.thrower(staff, guarded));
        assertEquals(initial + 1, AiHatchBase.noFrag);
        b.grenades = 1; b.p.x = 0.5; assertNull(AiHatchBase.thrower(staff, guarded));
        assertEquals(initial + 2, AiHatchBase.noFrag);
        b.p.x = 4; b.p.alive = false; assertNull(AiHatchBase.thrower(staff, guarded));
        assertEquals(initial + 3, AiHatchBase.noFrag);
        b.p.alive = true;
        int before = AiHatchBase.noFrag;
        grenades = false; reads.clear(); assertNull(AiHatchBase.thrower(staff, op)); assertEquals(List.of("grenades"), reads);
        grenades = true; entry = false; reads.clear(); assertNull(AiHatchBase.thrower(staff, op)); assertEquals(List.of("grenades", "entry"), reads);
        entry = true;
        var deep = new AiHatchBase.Op<>("a", shaft(60), null, List.of(a, b), null, 0);
        assertNull(AiHatchBase.thrower(staff, deep));
        assertEquals(before + 3, AiHatchBase.noFrag); assertEquals(counters[3] + 1, AiHatchBase.deepNoFrag);
        for (int top = 0; top < 150; top++) if (AiHatchBase.fallTicks(top + 1.5) + AiHatchBase.FUSE_LEFT == AiGrenadesBase.FUSE)
            assertNotNull(AiHatchBase.thrower(staff, new AiHatchBase.Op<>("a", shaft(top), null, List.of(a), null, 0)));
    }

    @Test void safeBotsAndOwnArgumentOrder() {
        Bot a = bot(), b = bot(); var op = op(a, b);
        a.p.y = b.p.y = 0.2; a.p.x = b.p.x = 0.5;
        assertFalse(AiHatchBase.safe(staff, op, level, a)); assertEquals(1, voxels);
        shield = true; b.p.x = 3.5; assertTrue(AiHatchBase.safe(staff, op, level, a)); b.p.x = 0.5;
        shield = false; b.p.team = "other"; assertTrue(AiHatchBase.safe(staff, op, level, a));
        b.p.team = "a"; b.p.alive = false; reads.clear(); assertTrue(AiHatchBase.safe(staff, op, level, a));
        assertEquals(List.of(b.p.id + ".alive"), reads);
        b.p.alive = true;
        b.p.x = 15.5; assertTrue(AiHatchBase.safe(staff, op, level, a));
        b.p.x = Math.nextDown(15.5); assertFalse(AiHatchBase.safe(staff, op, level, a));
        b.p.x = 0.5; b.p.z = 15.5; assertTrue(AiHatchBase.safe(staff, op, level, a));
        b.p.z = 0.5; b.p.y = 15.2; assertTrue(AiHatchBase.safe(staff, op, level, a));
        b.p.y = 0.2;
        // own(the checked, the first): the marked first is the checked one's foe, the other way round it would be its own
        a.p.tagged = true; assertTrue(AiHatchBase.safe(staff, op, level, a));
        a.p.tagged = false; registry.bots.remove(b.p.id); reads.clear();
        assertTrue(AiHatchBase.safe(staff, op, level, a)); assertTrue(reads.isEmpty(), "the thrower itself is not read");
    }

    @Test void safePlayersOrderAndOwnArguments() throws Exception {
        Bot a = bot(); var op = op(a);
        Pawn p = new Pawn(); p.player = true; p.y = 0.2; p.x = 0.5; players.add(p.body);
        assertFalse(AiHatchBase.safe(staff, op, level, a));
        assertEquals(List.of(p.id + ".alive", p.id + ".spectator"), reads.subList(0, 2));
        assertEquals(1, voxels);
        assertBufferEmpty();
        shield = true; p.x = 3.5; assertTrue(AiHatchBase.safe(staff, op, level, a)); p.x = 0.5;
        shield = false; p.spectator = true; reads.clear(); assertTrue(AiHatchBase.safe(staff, op, level, a));
        assertEquals(List.of(p.id + ".alive", p.id + ".spectator"), reads);
        p.alive = false; reads.clear(); assertTrue(AiHatchBase.safe(staff, op, level, a)); assertEquals(List.of(p.id + ".alive"), reads);
        p.alive = true; p.spectator = false; p.team = "other"; assertTrue(AiHatchBase.safe(staff, op, level, a));
        p.team = "a"; p.x = 15.5; assertTrue(AiHatchBase.safe(staff, op, level, a));
        p.x = Math.nextDown(15.5); assertFalse(AiHatchBase.safe(staff, op, level, a));
        p.x = 0.5; a.p.tagged = true; assertTrue(AiHatchBase.safe(staff, op, level, a));
        a.p.tagged = false; failAlive = true;
        assertThrows(IllegalStateException.class, () -> AiHatchBase.safe(staff, op, level, a));
        assertBufferEmpty();
    }

    private void assertBufferEmpty() throws Exception {
        var f = AiHatchBase.class.getDeclaredField("PLAYERS"); f.setAccessible(true);
        for (Body p : (Body[]) f.get(null)) assertNull(p);
        if (playerBuffer != null) for (Body p : playerBuffer) assertNull(p);
    }

    @Test void safeMoreThan16Players() throws Exception {
        Bot a = bot(); var op = op(a);
        for (int i = 0; i < 100; i++) { Pawn p = new Pawn(); p.player = true; p.x = 100; players.add(p.body); }
        Pawn close = new Pawn(); close.player = true; close.x = 0.5; close.y = 0.2; players.add(close.body);
        assertFalse(AiHatchBase.safe(staff, op, level, a));
        assertEquals(2, playerCalls);
        assertEquals(1, voxels); assertBufferEmpty();
        close.x = 100; assertTrue(AiHatchBase.safe(staff, op, level, a)); assertBufferEmpty();
    }

    @Test void overColumnAndOverAndOverOthers() {
        Bot a = bot(), b = bot(); var op = op(a, b);
        assertFalse(AiHatchBase.over(op)); assertFalse(AiHatchBase.overOthers(op, a));
        a.p.x = 0.5; a.p.z = 0.5; a.p.y = 10;
        assertTrue(AiHatchBase.overColumn(op.shaft, a)); assertTrue(AiHatchBase.over(op));
        assertTrue(AiHatchBase.overOthers(op, b)); assertFalse(AiHatchBase.overOthers(op, a));
        assertFalse(AiHatchBase.overOthers(op, a)); assertTrue(AiHatchBase.overOthers(op, b));
        a.p.x = 0.5 + 0.8; assertFalse(AiHatchBase.overColumn(op.shaft, a));
        a.p.x = 0.5 + Math.nextDown(0.8); assertTrue(AiHatchBase.overColumn(op.shaft, a));
        a.p.x = 0.5; a.p.z = 0.5 + 0.8; assertFalse(AiHatchBase.overColumn(op.shaft, a));
        a.p.z = 0.5 + Math.nextDown(0.8); assertTrue(AiHatchBase.overColumn(op.shaft, a));
        a.p.z = 0.5; a.p.y = Math.nextDown(10.0); assertFalse(AiHatchBase.overColumn(op.shaft, a));
        a.p.y = 10; a.p.x = -0.3; assertFalse(AiHatchBase.overColumn(op.shaft, a));
        a.p.x = Math.nextUp(-0.3); assertTrue(AiHatchBase.overColumn(op.shaft, a));
        a.p.x = 0.5; a.p.z = -0.3; assertFalse(AiHatchBase.overColumn(op.shaft, a));
        a.p.z = Math.nextUp(-0.3); assertTrue(AiHatchBase.overColumn(op.shaft, a));
        a.p.z = 0.5;
        a.p.y = 10; a.p.alive = false; assertFalse(AiHatchBase.over(op)); assertFalse(AiHatchBase.overOthers(op, b));
    }

    @Test void keeps() {
        Bot b = bot(); assertFalse(AiHatchBase.keeps(level, b, 5));
        state(); assertFalse(AiHatchBase.keeps(level, b, 5));
        var op = op(b); op.fragId = 5; state().ops.put("a", op);
        assertFalse(AiHatchBase.keeps(level, b, 6));
        b.p.y = 11; assertTrue(AiHatchBase.keeps(level, b, 5));
        b.p.y = Math.nextDown(11.0); assertFalse(AiHatchBase.keeps(level, b, 5));
        b.p.y = 11; op.phase = AiHatchBase.OVER; assertFalse(AiHatchBase.keeps(level, b, 5));
    }

    @Test void going() {
        Bot a = bot(), b = bot(); assertFalse(AiHatchBase.going(level, a, 100));
        state(); assertFalse(AiHatchBase.going(level, a, 100));
        var op = op(a); state().ops.put("a", op);
        assertTrue(AiHatchBase.going(level, a, 300)); assertFalse(AiHatchBase.going(level, a, 301));
        assertFalse(AiHatchBase.going(level, b, 100));
        op.downs.add(a); assertFalse(AiHatchBase.going(level, a, 100));
        op.downs.clear(); op.phase = AiHatchBase.OVER; assertFalse(AiHatchBase.going(level, a, 100));
        assertFalse(AiHatchBase.going(otherLevel, a, 100));
    }

    @Test void describe() {
        assertEquals("none", AiHatchBase.describe(level, "a", 100));
        state(); assertEquals("none", AiHatchBase.describe(level, "a", 100));
        Bot a = bot(), b = bot(); var op = op(a, b); op.sent.put(a, 100L); op.downs.add(a); state().ops.put("a", op);
        assertEquals("phase 0 members 2 sent 1 downs 1 last 7 rim 2, 11, 0 back 4, 11, 0 top 0, 10, 0 foot 0, 0, 0", AiHatchBase.describe(level, "a", 107));
        assertEquals("none", AiHatchBase.describe(level, "other", 107));
    }
}
