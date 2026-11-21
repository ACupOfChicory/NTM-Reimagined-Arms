package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.Vec3d;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

// A building's embrasures (AiBunkerBase.slits): an open window one high with a wall over it, seen out of onto open
// ground; its wall's thickness (to THICK_MAX); side by side ones as one, its middle; the places before it, beside it
// (left out where a wedge sees them) and the grenade's in the room; the windows that are none. The wedge (sees): its
// edges exact, along, across and up.
class AiBunkerBaseTest {
    private static final byte WALL = (byte) (Voxel.SOLID | Voxel.SIGHT);
    // the ground: solid up to 63, open from 64; a wall along x = 10 from z 0 to 20, 64 to 66 high; the room west of it
    private final Map<Long, Byte> set = new HashMap<>();
    private final Map<Long, Integer> roofs = new HashMap<>();
    private final Long2IntOpenHashMap roomOf = new Long2IntOpenHashMap();
    private final List<AiRooms.Window> windows = new ArrayList<>();

    AiBunkerBaseTest() {
        roomOf.defaultReturnValue(AiRooms.OUTSIDE);
        for (int z = 0; z <= 20; z++) {
            for (int y = 64; y <= 66; y++) set.put(PosLong.block(10, y, z), WALL);
            for (int x = 4; x < 10; x++) roomOf.put(PosLong.block(x, 64, z), 0);
        }
    }

    private final CellSource src = new CellSource() {
        @Override
        public byte voxel(int x, int y, int z) {
            Byte v = set.get(PosLong.block(x, y, z));
            return v != null ? v : y <= 63 ? WALL : Voxel.AIR;
        }

        @Override
        public SectionCells cells(long key) {
            List<int[]> in = new ArrayList<>();
            for (var e : roofs.entrySet()) {
                long c = e.getKey();
                int x = PosLong.blockX(c), y = PosLong.blockY(c), z = PosLong.blockZ(c);
                if (PosLong.section(x >> 4, y >> 4, z >> 4) == key) in.add(new int[] {x & 15, y & 15, z & 15, e.getValue()});
            }
            if (in.isEmpty()) return null;
            // by column (z, x), each column's first in colStart
            in.sort(java.util.Comparator.comparingInt(c -> c[2] << 4 | c[0]));
            short[] pos = new short[in.size()], flags = new short[in.size()], colStart = new short[257];
            for (int i = 0; i < pos.length; i++) {
                int[] c = in.get(i);
                pos[i] = (short) (c[1] << 8 | c[2] << 4 | c[0]);
                flags[i] = (short) c[3];
            }
            for (int col = 0, i = 0; col <= 256; col++) {
                while (i < pos.length && (pos[i] & 255) < col) i++;
                colStart[col] = (short) i;
            }
            return new SectionCells(key, 0, pos, new int[pos.length], flags, colStart, 0);
        }
    };

    private void hole(int x, int z) {
        set.put(PosLong.block(x, 65, z), Voxel.AIR);
    }

    private void window(int x, int z, boolean glazed) {
        window(x, 65, z, 0, glazed);
    }

    private void window(int x, int y, int z, int room, boolean glazed) {
        set.put(PosLong.block(x, y, z), Voxel.AIR);
        windows.add(new AiRooms.Window(PosLong.block(x, y, z), 2, room, glazed));
    }

    /** the wall at z this thick: the hole on through it, solid under and over */
    private void thick(int z, int t) {
        for (int x = 11; x < 10 + t; x++) {
            hole(x, z);
            set.put(PosLong.block(x, 64, z), WALL);
            set.put(PosLong.block(x, 66, z), WALL);
        }
    }

    private List<AiBunkerBase.Slit> slits() {
        AiRooms.Plan plan = new AiRooms.Plan(new int[] {1}, new long[] {0}, new AiRooms.Way[0], false, roomOf, new byte[1], new long[0], new long[0],
                windows.toArray(new AiRooms.Window[0]));
        return AiBunkerBase.slits(src, plan);
    }

    @Test
    void oneSlitItsFaceWedgePlacesAndAim() {
        window(10, 5, false);
        List<AiBunkerBase.Slit> s = slits();
        assertEquals(1, s.size());
        AiBunkerBase.Slit a = s.get(0);
        assertEquals(11.0, a.fx());
        assertEquals(5.5, a.fz());
        assertEquals(64, a.y());
        assertEquals(2, a.dir());
        assertEquals(1, a.width());
        assertEquals(1, a.thick());
        assertEquals(1.0, a.tan());
        assertEquals(PosLong.block(11, 64, 5), a.front());
        assertArrayEquals(new long[] {PosLong.block(11, 64, 3), PosLong.block(11, 64, 7)}, a.sides());
        // DEEP cells in: the second
        assertEquals(new Vec3d(8.5, 64, 5.5), a.aim());
        assertEquals(0, a.room());
        assertEquals(new Vec3d(11.0, 65.5, 5.5), a.face());
        // a shallow room: the first cell in
        roomOf.remove(PosLong.block(8, 64, 5));
        assertEquals(new Vec3d(9.5, 64, 5.5), slits().get(0).aim());
        // none in: no slit
        roomOf.remove(PosLong.block(9, 64, 5));
        assertEquals(List.of(), slits());
        // the first cell out of the room, the second in: none (it goes no further than the room)
        roomOf.put(PosLong.block(8, 64, 5), 0);
        assertEquals(List.of(), slits());
    }

    @Test
    void theWallsThicknessToItsMost() {
        // three thick: the hole on through, solid under it, a wall over it
        for (int x = 11; x <= 12; x++) {
            hole(x, 5);
            set.put(PosLong.block(x, 64, 5), WALL);
            set.put(PosLong.block(x, 66, 5), WALL);
        }
        window(10, 5, false);
        AiBunkerBase.Slit a = slits().get(0);
        assertEquals(3, a.thick());
        assertEquals(10.5 + 2.5, a.fx());
        assertEquals(1.0 / 3, a.tan());
        assertEquals(PosLong.block(13, 64, 5), a.front());
        // the hole on with no wall over it, or open under it: thick as far as the wall is whole
        set.put(PosLong.block(12, 66, 5), Voxel.AIR);
        assertEquals(List.of(), slits(), "seen out at 12 onto the wall under it: none");
        set.put(PosLong.block(12, 66, 5), WALL);
        set.put(PosLong.block(12, 64, 5), Voxel.AIR);
        assertEquals(2, slits().get(0).thick());
        set.put(PosLong.block(12, 64, 5), WALL);
        // the hole widening in the middle (no wall over it there): thick as far as the wall is whole
        set.put(PosLong.block(12, 66, 5), Voxel.AIR);
        set.put(PosLong.block(12, 65, 5), WALL);
        assertEquals(List.of(), slits(), "seen out of onto a wall: none");
        // THICK_MAX: a hole of five, the fifth no wall any more: four, out at 14
        for (int x = 12; x <= 13; x++) {
            hole(x, 5);
            set.put(PosLong.block(x, 64, 5), WALL);
            set.put(PosLong.block(x, 66, 5), WALL);
        }
        hole(14, 5);
        set.put(PosLong.block(14, 64, 5), WALL);
        set.put(PosLong.block(14, 66, 5), WALL);
        assertEquals(List.of(), slits(), "out at 14 onto the wall under the hole: no ground");
        set.put(PosLong.block(14, 64, 5), Voxel.AIR);
        set.put(PosLong.block(14, 66, 5), Voxel.AIR);
        assertEquals(AiBunkerBase.THICK_MAX, slits().get(0).thick());
    }

    @Test
    void sideBySideAsOneItsMiddleThePlacesBesideAWideOnesWedgeSeesLeftOut() {
        // not in order along the wall: the row grows from the first
        window(10, 7, false);
        window(10, 5, false);
        window(10, 6, false);
        // another one further on, two blocks of wall between: its own
        window(10, 10, false);
        List<AiBunkerBase.Slit> s = slits();
        assertEquals(2, s.size());
        AiBunkerBase.Slit a = s.get(0);
        assertEquals(3, a.width());
        assertEquals(6.5, a.fz());
        assertEquals(3.0, a.tan());
        assertEquals(PosLong.block(11, 64, 6), a.front());
        assertEquals(new Vec3d(8.5, 64, 6.5), a.aim());
        // three wide in a wall one thick: its places beside (z 3, z 9) are in its own wedge, left out
        assertArrayEquals(new long[0], a.sides());
        AiBunkerBase.Slit b = s.get(1);
        assertEquals(10.5, b.fz());
        // the place at z 8 beside the second is out of its own wedge, in the first's: left out; z 12 kept
        assertTrue(!b.sees(11.5, 64, 8.5) && a.sees(11.5, 64, 8.5));
        assertArrayEquals(new long[] {PosLong.block(11, 64, 12)}, b.sides());
        // two wide: its middle the first nearest (a tie: the first of the row)
        windows.clear();
        set.put(PosLong.block(10, 65, 6), WALL);
        set.put(PosLong.block(10, 65, 7), WALL);
        set.put(PosLong.block(10, 65, 10), WALL);
        window(10, 6, false);
        window(10, 5, false);
        assertEquals(PosLong.block(11, 64, 6), slits().get(0).front());
    }

    @Test
    void aRowsThinnestWallItsEndsAndTheMiddlesRoom() {
        // two side by side in a wall three thick: thick as the thinner, the places past each end
        thick(5, 3);
        thick(6, 3);
        window(10, 65, 5, 1, false);
        window(10, 65, 6, 0, false);
        AiBunkerBase.Slit a = slits().get(0);
        assertEquals(2, a.width());
        assertEquals(3, a.thick());
        assertArrayEquals(new long[] {PosLong.block(13, 64, 3), PosLong.block(13, 64, 8)}, a.sides());
        // its middle the first nearest (z 5, room 1): its room that one's, not another's of the row
        assertEquals(1, a.room());
        // one of them thinner (out onto open ground at 12): the row's the thinner's
        set.put(PosLong.block(12, 64, 6), Voxel.AIR);
        set.put(PosLong.block(12, 66, 6), Voxel.AIR);
        assertEquals(2, slits().get(0).thick());
        // three, the middle one of room 0 between two of room 1
        windows.clear();
        thick(7, 3);
        window(10, 65, 5, 1, false);
        window(10, 65, 6, 0, false);
        set.put(PosLong.block(12, 64, 6), WALL);
        set.put(PosLong.block(12, 66, 6), WALL);
        window(10, 65, 7, 1, false);
        assertEquals(0, slits().get(0).room());
    }

    @Test
    void sideBySideOnAnotherFloorNotOne() {
        // one a floor up beside one below: two
        window(10, 5, false);
        for (int z = 4; z <= 7; z++) {
            set.put(PosLong.block(10, 67, z), WALL);
            set.put(PosLong.block(10, 68, z), WALL);
        }
        set.put(PosLong.block(11, 65, 6), WALL);
        roomOf.put(PosLong.block(9, 66, 6), 0);
        window(10, 67, 6, 0, false);
        List<AiBunkerBase.Slit> s = slits();
        assertEquals(2, s.size());
        assertEquals(64, s.get(0).y());
        assertEquals(66, s.get(1).y());
    }

    @Test
    void windowsThatAreNoSlit() {
        // seen out onto a wall at head height; under a lintel that hides nothing (glass): none
        window(10, 2, false);
        set.put(PosLong.block(11, 65, 2), WALL);
        set.put(PosLong.block(11, 64, 2), Voxel.AIR);
        window(10, 20, false);
        set.put(PosLong.block(10, 66, 20), (byte) Voxel.SOLID);
        window(10, 5, true);
        // no wall over it
        window(10, 8, false);
        set.put(PosLong.block(10, 66, 8), Voxel.AIR);
        // onto ground under a roof, onto a room of the building, onto no ground (a drop)
        window(10, 11, false);
        roofs.put(PosLong.block(11, 64, 11), SectionCells.ROOF);
        window(10, 14, false);
        roomOf.put(PosLong.block(11, 64, 14), 1);
        window(10, 17, false);
        set.put(PosLong.block(11, 63, 17), Voxel.AIR);
        assertEquals(List.of(), slits());
        // a roof's other flags are no roof
        roofs.put(PosLong.block(11, 64, 11), SectionCells.EDGE);
        assertEquals(1, slits().size());
        // a place beside it with no floor: not one
        set.put(PosLong.block(11, 63, 13), Voxel.AIR);
        assertArrayEquals(new long[] {PosLong.block(11, 64, 9)}, slits().get(0).sides());
    }

    @Test
    void theWedgeItsEdgesExact() {
        // out east from (11, 5.5) floor 64, one wide, one thick: edge 0.5 + along + 0.3, up 3 + 0.6 along
        AiBunkerBase.Slit a = new AiBunkerBase.Slit(11, 5.5, 64, 2, 1, 1, 1.0, 0, new long[0], Vec3d.ZERO, 0);
        assertTrue(a.sees(11, 64, 5.5));
        assertFalse(a.sees(11 - 1e-9, 64, 5.5));
        assertTrue(a.sees(11 + AiBunkerBase.RANGE, 64, 5.5));
        assertFalse(a.sees(11 + AiBunkerBase.RANGE + 1e-6, 64, 5.5));
        double along = 10, edge = 0.5 + along + AiBunkerBase.MARGIN;
        assertTrue(a.sees(21, 64, 5.5 + edge));
        assertTrue(a.sees(21, 64, 5.5 - edge));
        assertFalse(a.sees(21, 64, 5.5 + edge + 1e-9));
        assertTrue(a.sees(21, 64 + 3 + along * 0.6, 5.5));
        assertTrue(a.sees(21, 64 - 3 - along * 0.6, 5.5));
        assertFalse(a.sees(21, 64 + 3 + along * 0.6 + 1e-9, 5.5));
        for (double y : new double[] {64, 64.5, 63.5, 65, 63}) assertTrue(a.sees(11.5, y, 5.5));
        assertFalse(a.sees(11, 67.5, 5.5));
        // west and north: across by the other axis
        AiBunkerBase.Slit w = new AiBunkerBase.Slit(0, 0, 64, 6, 2, 2, 1.0, 0, new long[0], Vec3d.ZERO, 0);
        assertTrue(w.sees(-4, 64, 1 + 4 + 0.3));
        assertFalse(w.sees(4, 64, 0));
        // a slant one (north-east): across by both
        AiBunkerBase.Slit ne = new AiBunkerBase.Slit(0, 0, 64, 1, 1, 1, 0.0, 0, new long[0], Vec3d.ZERO, 0);
        assertTrue(ne.sees(3, 64, -3));
        assertFalse(ne.sees(3, 64, 3));
        assertFalse(ne.sees(3.5, 64, -2.5));
        AiBunkerBase.Slit n = new AiBunkerBase.Slit(0, 0, 64, 0, 1, 1, 0.5, 0, new long[0], Vec3d.ZERO, 0);
        assertTrue(n.sees(0.5 + 2 + 0.3, 64, -4));
        assertFalse(n.sees(0.5 + 2 + 0.3 + 1e-9, 64, -4));
        assertFalse(n.sees(0, 64, 1));
    }
}
