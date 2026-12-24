package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

// A foe going about in a cave or a wood (AiBunkerBase.plan): "no building here", worked out at one cell, is known at the
// cells about it too, not read anew at each; and it is what each of them, read by itself, would say, by houses, signs of
// someone living there, doors in the rock and ledges as well.
class AiBunkerWildTest {
    private static final byte STONE = AiEntryBaseTest.STONE;
    private static final byte DOOR = Voxel.of(Voxel.TALL, true, 1, false, false, true);

    /** a world of 48 by 48, its blocks' kinds: natural but where told; counts the readings begun (a section asked for once each) */
    private static final class World implements CellSource {
        final AiEntryBaseTest.Grid grid = new AiEntryBaseTest.Grid(3);
        final Map<Long, Byte> kinds = new HashMap<>();
        int kindsRead;

        void set(int x, int y, int z, byte voxel, byte kind) {
            grid.set(x, y, z, voxel);
            kinds.put(PosLong.block(x, y, z), kind);
        }

        @Override
        public @Nullable SectionCells cells(long key) {
            return grid.cells(key);
        }

        @Override
        public byte voxel(int x, int y, int z) {
            return grid.voxel(x, y, z);
        }

        @Override
        public byte kind(int x, int y, int z) {
            kindsRead++;
            if (voxel(x, y, z) == Voxel.AIR) return kinds.getOrDefault(PosLong.block(x, y, z), CellKind.NEUTRAL);
            return kinds.getOrDefault(PosLong.block(x, y, z), CellKind.NATURAL);
        }
    }

    /** rock over it all at y 4, walls of rock round the edge */
    private static World cave() {
        World w = new World();
        for (int x = 0; x < 48; x++)
            for (int z = 0; z < 48; z++) {
                w.set(x, 4, z, STONE, CellKind.NATURAL);
                if (x == 0 || z == 0 || x == 47 || z == 47) for (int y = 0; y < 4; y++) w.set(x, y, z, STONE, CellKind.NATURAL);
            }
        return w;
    }

    @Test
    void aFoeWalkingThroughACaveIsNoReadingACell() {
        World w = cave();
        w.grid.build();
        var l = new AiBunkerBase.PerLevelBase();
        assertNull(AiBunkerBase.plan(l, w, PosLong.block(14, 0, 24), 1000));
        int one = w.kindsRead;
        assertTrue(one > 0);
        // twenty cells on in five seconds
        for (int i = 1; i <= 20; i++) assertNull(AiBunkerBase.plan(l, w, PosLong.block(14 + i, 0, 24), 1000 + 4 * i));
        assertTrue(w.kindsRead <= 3 * one, "read " + w.kindsRead + ", one reading " + one);
        // standing where it was: known for the term, then read again
        int then = w.kindsRead;
        assertNull(AiBunkerBase.plan(l, w, PosLong.block(15, 0, 24), 1000 + AiBunkerBase.AGAIN * 5 - 1));
        assertEquals(then, w.kindsRead);
        assertNull(AiBunkerBase.plan(l, w, PosLong.block(16, 0, 25), 2000));
        assertTrue(w.kindsRead > then);
    }

    /** a cave of uneven ground, ledges, pillars, holes in its roof, with floors, walls, chests and doors of someone's here and there */
    private static World wild(Random r) {
        World w = cave();
        int signs = r.nextInt(4), doors = r.nextInt(5), houses = r.nextInt(3), rough = r.nextInt(4);
        for (int x = 1; x < 47; x++)
            for (int z = 1; z < 47; z++) {
                int up = r.nextInt(12) < rough ? 1 + r.nextInt(3) : 0;
                for (int y = 0; y < up; y++) w.set(x, y, z, STONE, CellKind.NATURAL);
                if (r.nextInt(60) == 0) w.set(x, 4, z, Voxel.AIR, CellKind.NEUTRAL);
                if (r.nextInt(40) == 0) w.set(x, -1, z, STONE, CellKind.BUILT);
            }
        // plateaus: ground two or three up, dropped off but not climbed
        for (int i = r.nextInt(4); i > 0; i--) {
            int x0 = 2 + r.nextInt(38), z0 = 2 + r.nextInt(38), h = 1 + r.nextInt(2), wide = 2 + r.nextInt(6);
            for (int x = x0; x < Math.min(46, x0 + wide); x++)
                for (int z = z0; z < Math.min(46, z0 + wide); z++) {
                    for (int y = 0; y < 5; y++) w.set(x, y, z, y < h ? STONE : Voxel.AIR, y < h ? CellKind.NATURAL : CellKind.NEUTRAL);
                    w.set(x, 7, z, STONE, CellKind.NATURAL);
                }
        }
        // walls of rock right across with one gap, a door in some
        for (int i = 0; i < doors; i++) {
            int at = 3 + r.nextInt(42), gap = 2 + r.nextInt(43);
            boolean along = r.nextBoolean(), door = r.nextInt(3) != 0;
            for (int k = 1; k < 47; k++) {
                int x = along ? k : at, z = along ? at : k;
                for (int y = 0; y < 4; y++) w.set(x, y, z, STONE, CellKind.NATURAL);
            }
            int x = along ? gap : at, z = along ? at : gap;
            for (int y = 0; y < 2; y++) w.set(x, y, z, door ? DOOR : Voxel.AIR, door ? CellKind.BUILT : CellKind.NEUTRAL);
        }
        for (int i = 0; i < houses; i++) {
            int x0 = 2 + r.nextInt(34), z0 = 2 + r.nextInt(34), x1 = x0 + 4 + r.nextInt(6), z1 = z0 + 4 + r.nextInt(6);
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    boolean wall = x == x0 || x == x1 || z == z0 || z == z1;
                    for (int y = 0; y < 3; y++) w.set(x, y, z, wall ? STONE : Voxel.AIR, wall ? CellKind.BUILT : CellKind.NEUTRAL);
                    w.set(x, 3, z, STONE, CellKind.BUILT);
                    w.set(x, -1, z, STONE, CellKind.BUILT);
                }
            for (int y = 0; y < 2; y++) w.set(x0, y, z0 + 2, Voxel.AIR, CellKind.NEUTRAL);
        }
        for (int i = 0; i < signs; i++) w.set(2 + r.nextInt(44), r.nextInt(3), 2 + r.nextInt(44), STONE, CellKind.MARKER);
        w.grid.build();
        return w;
    }

    @Test
    void whatIsKnownOfTheCellsAboutIsWhatEachReadByItselfSays() {
        int known = 0, differ = 0, readings = 0;
        for (int world = 0; world < 24; world++) {
            Random r = new Random(world * 7919L + 3);
            World w = wild(r);
            for (int seeds = 0; seeds < 3; seeds++) {
                long seed = cell(w, 2 + r.nextInt(44), 2 + r.nextInt(44));
                if (seed == Long.MIN_VALUE) continue;
                var l = new AiBunkerBase.PerLevelBase();
                if (AiBunkerBase.plan(l, w, seed, 100) != null) continue;
                readings++;
                LongOpenHashSet about = new LongOpenHashSet();
                AiRooms.of(w, seed, about);
                // the cells round it: each asked with nothing but the seed's reading known
                for (int x = PosLong.blockX(seed) - 14; x <= PosLong.blockX(seed) + 14; x++)
                    for (int z = PosLong.blockZ(seed) - 14; z <= PosLong.blockZ(seed) + 14; z++) {
                        if ((x + 2 * z) % 5 != 0) continue;
                        long c = cell(w, x, z);
                        if (c == Long.MIN_VALUE || c == seed) continue;
                        int before = w.kindsRead;
                        AiRooms.Plan got = AiBunkerBase.plan(l, w, c, 100);
                        boolean read = w.kindsRead != before;
                        AiRooms.Plan own = AiRooms.of(w, c);
                        assertEquals(own == null, got == null, () -> "world, cell " + PosLong.shortString(c) + " from " + PosLong.shortString(seed));
                        if (!read && got == null) known++;
                        if (own != null && about.contains(c)) differ++;
                        // (only the seed's: what this one's own reading left is taken out again)
                        if (read || got != null) {
                            l = new AiBunkerBase.PerLevelBase();
                            AiBunkerBase.plan(l, w, seed, 100);
                        }
                    }
            }
        }
        System.out.println("Дикие клетки: чтений " + readings + ", ответов без чтения " + known + ", клеток, где чтение с соседней ошиблось бы, " + differ);
        assertTrue(known > 400, "known without a reading: " + known);
        // the border cases are among them: a cell wild as read from the seed, a building's as read from itself
        assertTrue(differ > 0, "no border case in all the worlds");
    }

    /** the cell of the column its lowest roofed, or MIN_VALUE */
    private static long cell(World w, int x, int z) {
        if (x < 1 || z < 1 || x > 46 || z > 46) return Long.MIN_VALUE;
        for (int y = 0; y < 4; y++) {
            SectionCells s = w.cells(PosLong.section(x >> 4, y >> 4, z >> 4));
            int i = s.find(x & 15, y & 15, z & 15);
            if (i >= 0 && (s.flags(i) & SectionCells.ROOF) != 0) return PosLong.block(x, y, z);
        }
        return Long.MIN_VALUE;
    }
}
