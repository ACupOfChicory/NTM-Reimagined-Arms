package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.WorldView;

// A mob in water, off the game (AiWaterBase): swims reads the body and then the two depths under its feet in the
// former code's order, no further than its answer; under fire is pinned, then suppressed, then hurt lately; ashore the
// nearest dry cell within reach, not the one it could not get to.
class AiWaterBaseTest {
    /** a Body answering these reads, each read written down */
    static Body body(Map<String, Object> answers, List<String> read) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            read.add(m.getName());
            Object v = answers.get(m.getName());
            if (v == null) throw new UnsupportedOperationException(m.getName());
            return v;
        });
    }

    static final Object LEVEL = new Object();
    static final int WATER = 7, SLAB = 8, STONE = 9, AIR = 0, LAVA = 10;

    /** a level of columns: the state at y by the map, its fluid and its collision as the numbers say; each read written */
    static WorldView world(Map<Integer, Integer> column, List<String> read) {
        return (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> {
            switch (m.getName()) {
                case "state" -> {
                    read.add("state " + a[1]);
                    return column.getOrDefault((Integer) a[1], AIR);
                }
                case "fluidKind" -> {
                    int s = (Integer) a[0];
                    read.add("fluidKind " + s);
                    return s == WATER || s == SLAB ? BlockTable.WATER_FLUID : s == LAVA ? BlockTable.OTHER_FLUID : BlockTable.NO_FLUID;
                }
                case "collisionEmpty" -> {
                    int s = (Integer) a[0];
                    read.add("collisionEmpty " + s + " " + a[2]);
                    return s != SLAB && s != STONE;
                }
                default -> throw new UnsupportedOperationException(m.getName());
            }
        });
    }

    private static Map<String, Object> wading(double y) {
        Map<String, Object> m = new HashMap<>();
        m.put("inWater", true);
        m.put("eyeInWater", false);
        m.put("blockX", 3);
        m.put("blockZ", -4);
        m.put("y", y);
        m.put("level", LEVEL);
        return m;
    }

    @Test
    void swimsDryOrEyesUnderWithoutTheWorld() {
        List<String> read = new ArrayList<>();
        Map<String, Object> dry = wading(64);
        dry.put("inWater", false);
        assertFalse(AiWaterBase.swims(body(dry, read), l -> { throw new AssertionError("no world read when dry"); }));
        assertEquals(List.of("inWater"), read);
        read.clear();
        Map<String, Object> under = wading(64);
        under.put("eyeInWater", true);
        assertTrue(AiWaterBase.swims(body(under, read), l -> { throw new AssertionError("no world read with its eyes under"); }));
        assertEquals(List.of("inWater", "eyeInWater"), read);
    }

    @Test
    void swimsLooksAtTwoDepthsInOrderAndStopsAtTheFirstBed() {
        // feet at 64.5: 0.2 under is y 64, BED (1.2) under is y 63
        List<String> read = new ArrayList<>(), world = new ArrayList<>();
        assertTrue(AiWaterBase.swims(body(wading(64.5), read), l -> { assertEquals(LEVEL, l); return world(Map.of(64, WATER, 63, WATER), world); }));
        assertEquals(List.of("inWater", "eyeInWater", "level", "blockX", "y", "blockZ", "blockX", "y", "blockZ"), read);
        assertEquals(List.of("state 64", "fluidKind 7", "collisionEmpty 7 64", "state 63", "fluidKind 7", "collisionEmpty 7 63"), world);
        world.clear();
        assertFalse(AiWaterBase.swims(body(wading(64.5), new ArrayList<>()), l -> world(Map.of(64, WATER, 63, STONE), world)), "a bed BED under: wading");
        assertEquals(List.of("state 64", "fluidKind 7", "collisionEmpty 7 64", "state 63", "fluidKind 9"), world, "stone has no water: its collision not asked");
        world.clear();
        assertFalse(AiWaterBase.swims(body(wading(64.5), new ArrayList<>()), l -> world(Map.of(64, SLAB, 63, WATER), world)), "a waterlogged slab right under: wading");
        assertEquals(List.of("state 64", "fluidKind 8", "collisionEmpty 8 64"), world);
        world.clear();
        assertFalse(AiWaterBase.swims(body(wading(64.5), new ArrayList<>()), l -> world(Map.of(64, LAVA, 63, WATER), world)), "lava is no water");
        assertEquals(List.of("state 64", "fluidKind 10"), world);
        // feet at 64.1: 0.2 under is y 63 (floor of 63.9), BED under is y 62
        world.clear();
        assertTrue(AiWaterBase.swims(body(wading(64.1), new ArrayList<>()), l -> world(Map.of(63, WATER, 62, WATER), world)));
        assertEquals(List.of("state 63", "fluidKind 7", "collisionEmpty 7 63", "state 62", "fluidKind 7", "collisionEmpty 7 62"), world);
    }

    /** a prone part pinned and suppressed as told, each read written */
    static final class Prone extends AiProneBase {
        boolean pinned;
        float suppressed;
        final List<String> read;

        Prone(List<String> read) {
            super(body(Map.of(), new ArrayList<>()), () -> true);
            this.read = read;
        }

        @Override
        public boolean pinned(long tick) {
            read.add("pinned " + tick);
            return pinned;
        }

        @Override
        public float suppressed() {
            read.add("suppressed");
            return suppressed;
        }
    }

    static final class Bot extends AiBotBase {
        final AiProneBase prone;

        Bot(Body body, AiProneBase prone) {
            super(body, SensesTest.P);
            this.prone = prone;
        }

        @Override
        public AiRole role() {
            throw new AssertionError();
        }

        @Override
        public boolean soldier() {
            throw new AssertionError();
        }

        @Override
        public boolean onTheMove() {
            throw new AssertionError();
        }

        @Override
        public boolean inCover() {
            throw new AssertionError();
        }

        @Override
        public boolean searching() {
            throw new AssertionError();
        }

        @Override
        public boolean fightsFallen(int target) {
            throw new AssertionError();
        }

        @Override
        public boolean fallingBack() {
            throw new AssertionError();
        }

        @Override
        public boolean marksman() {
            throw new AssertionError();
        }

        @Override
        public boolean perched() {
            throw new AssertionError();
        }

        @Override
        public boolean atPerch() {
            throw new AssertionError();
        }

        @Override
        public boolean grenadier() {
            throw new AssertionError();
        }

        @Override
        public Object serverLevel() {
            throw new AssertionError();
        }

        @Override
        public acup.gunfeel.host.WorldView world() {
            throw new AssertionError();
        }

        @Override
        public AiMoverBase mover() {
            throw new AssertionError();
        }

        @Override
        public AiGunnerBase gunner() {
            throw new AssertionError();
        }

        @Override
        public AiProneBase prone() {
            return prone;
        }

        @Override
        public AiStoopBase stoop() {
            throw new AssertionError();
        }

        @Override
        public AiDashBase dash() {
            throw new AssertionError();
        }
    }

    @Test
    void underFirePinnedThenSuppressedThenHurtLately() {
        List<String> read = new ArrayList<>();
        Prone prone = new Prone(read);
        Map<String, Object> m = new HashMap<>();
        Bot bot = new Bot(body(m, read), prone);
        prone.pinned = true;
        assertTrue(AiWaterBase.underFire(bot, 500));
        assertEquals(List.of("pinned 500"), read);
        prone.pinned = false;
        prone.suppressed = AiWaterBase.FIRE;
        read.clear();
        assertTrue(AiWaterBase.underFire(bot, 500));
        assertEquals(List.of("pinned 500", "suppressed"), read);
        prone.suppressed = Math.nextDown(AiWaterBase.FIRE);
        Body attacker = body(Map.of(), new ArrayList<>());
        m.put("lastHurtBy", attacker);
        m.put("age", 1000);
        m.put("lastHurtTime", 1000 - AiWaterBase.HURT);
        read.clear();
        assertTrue(AiWaterBase.underFire(bot, 500));
        assertEquals(List.of("pinned 500", "suppressed", "lastHurtBy", "age", "lastHurtTime"), read);
        m.put("lastHurtTime", 1000 - AiWaterBase.HURT - 1);
        assertFalse(AiWaterBase.underFire(bot, 500));
        m.remove("lastHurtBy");
        m.put("lastHurtBy", null);
        read.clear();
        Map<String, Object> none = new HashMap<>();
        Bot calm = new Bot((Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, mm, a) -> {
            read.add(mm.getName());
            if (mm.getName().equals("lastHurtBy")) return null;
            throw new AssertionError(mm.getName());
        }), prone);
        assertFalse(AiWaterBase.underFire(calm, 500));
        assertEquals(List.of("pinned 500", "suppressed", "lastHurtBy"), read, "no attacker: its age not read");
    }

    /** cells by section, each a list of {x, y, z, flags} in the section */
    static CellSource cells(Map<Long, int[][]> sections) {
        return new CellSource() {
            @Override
            public byte voxel(int x, int y, int z) {
                throw new AssertionError("ashore reads no voxels");
            }

            @Override
            public SectionCells cells(long key) {
            int[][] c = sections.get(key);
            if (c == null) return null;
            short[] pos = new short[c.length], flags = new short[c.length];
            for (int i = 0; i < c.length; i++) {
                pos[i] = (short) (c[i][1] << 8 | c[i][2] << 4 | c[i][0]);
                flags[i] = (short) c[i][3];
            }
            return new SectionCells(key, 0, pos, new int[c.length], flags, new short[257], 0);
            }
        };
    }

    @Test
    void ashoreTheNearestDryCellWithinReachNotTheOneItCouldNotGetTo() {
        Map<String, Object> m = new HashMap<>();
        m.put("blockX", 5);
        m.put("blockY", 64);
        m.put("blockZ", 5);
        m.put("x", 5.5);
        m.put("z", 5.5);
        Body mob = body(m, new ArrayList<>());
        // section (0, 4, 0): y 64..79; cells at y 64 (offset 0) and 65, one swum, one too high
        long sec = PosLong.section(0, 4, 0);
        int[][] c = {{9, 0, 5, 0}, {7, 0, 5, SectionCells.SWIM}, {6, 2, 5, 0}, {5, 1, 9, 0}, {8, 0, 5, 0}};
        CellSource map = cells(Map.of(sec, c));
        assertEquals(PosLong.block(8, 64, 5), AiWaterBase.ashore(map, mob, Long.MIN_VALUE));
        assertEquals(PosLong.block(9, 64, 5), AiWaterBase.ashore(map, mob, PosLong.block(8, 64, 5)), "the one it could not get to skipped");
        assertEquals(Long.MIN_VALUE, AiWaterBase.ashore(cells(Map.of()), mob, Long.MIN_VALUE));
        // ties: the first found stays (d >= bestD)
        int[][] tie = {{7, 0, 5, 0}, {3, 0, 5, 0}};
        assertEquals(PosLong.block(7, 64, 5), AiWaterBase.ashore(cells(Map.of(sec, tie)), mob, Long.MIN_VALUE));
        // past SHORE across: none
        m.put("blockX", 30);
        m.put("x", 30.5);
        assertEquals(Long.MIN_VALUE, AiWaterBase.ashore(cells(Map.of(sec, new int[][] {{0, 0, 0, 0}})), body(m, new ArrayList<>()), Long.MIN_VALUE));
    }
}
