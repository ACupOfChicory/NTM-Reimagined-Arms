package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;

// A shaft on a way down (AiHatchBase.run) and a grenade dropped down one (fallTicks), on the same hand-made shaft as
// 26.2's PathSearchTest; moved here with the code (N17), the asserts as they were.
class AiHatchRunTest {
    static final byte STONE = AiEntryBaseTest.STONE;
    static final byte LADDER = Voxel.of(Voxel.OPEN, false, 0, false, true, false);
    /** a trapdoor shut, a floor: stood on, a hand lifts it */
    static final byte HATCH = Voxel.of(Voxel.SOLID, true, 2, false, false, true);
    /** 26.2's AiHatch.FUSE_LEFT: the fuse a grenade down a shaft has left at its foot at least, ticks */
    static final int FUSE_LEFT = 10;

    static long at(int x, int y, int z) {
        return PosLong.block(x, y, z);
    }

    static boolean passes(PathSearch.Result r, int x, int y, int z) {
        for (long c : r.cells) if (c == at(x, y, z)) return true;
        return false;
    }

    /** as PathSearchTest.shaft: stone up to y 8, a room under it (x 10..14, z 11..14, y 0..2), a ladder at (10, 10) up to 7, a hatch over it at 8 */
    static AiEntryBaseTest.Grid shaft(boolean hatch, boolean ladder) {
        AiEntryBaseTest.Grid g = new AiEntryBaseTest.Grid(2);
        for (int x = 0; x < 32; x++)
            for (int z = 0; z < 32; z++)
                for (int y = 0; y <= 8; y++) g.set(x, y, z, STONE);
        for (int x = 10; x <= 14; x++)
            for (int z = 11; z <= 14; z++)
                for (int y = 0; y <= 2; y++) g.set(x, y, z, Voxel.AIR);
        for (int y = 0; y <= 7; y++) g.set(10, y, 10, ladder ? LADDER : Voxel.AIR);
        g.set(10, 8, 10, hatch ? HATCH : Voxel.AIR);
        return g.build();
    }

    @Test
    void downALadderPastRungsKnockedOut() {
        // two rungs gone (y 4, 5): a drop of three onto the rung under them; three gone is a drop of four, no way
        AiEntryBaseTest.Grid g = shaft(true, true);
        g.set(10, 4, 10, Voxel.AIR);
        g.set(10, 5, 10, Voxel.AIR);
        g.build();
        PathSearch.Result down = PathSearch.find(g, at(20, 9, 20), at(13, 0, 13), 0, 4000, PathSearch.Cost.NONE);
        assertTrue(down.reached, "down past the gap");
        assertTrue(passes(down, 10, 6, 10) && passes(down, 10, 3, 10), "from the rung over the gap to the one under it");
        for (int i = 1; i < down.cells.length; i++)
            assertTrue(PosLong.blockY(down.cells[i - 1]) - PosLong.blockY(down.cells[i]) <= PathSearch.MAX_DROP, "no drop over " + PathSearch.MAX_DROP);
        long[] run = AiHatchBase.run(down.cells);
        assertTrue(run != null && PosLong.blockY(run[2]) <= 1, "one shaft, its foot by the floor");
        PathSearch.Result up = PathSearch.find(g, at(13, 0, 13), at(20, 9, 20), 0, 4000, PathSearch.Cost.NONE);
        assertFalse(up.reached, "no way up past the gap");
        g.set(10, 3, 10, Voxel.AIR);
        g.build();
        assertFalse(PathSearch.find(g, at(20, 9, 20), at(13, 0, 13), 0, 4000, PathSearch.Cost.NONE).reached, "three gone: no way down");
    }

    @Test
    void aShaftFoundOnAWayDown() {
        AiEntryBaseTest.Grid g = shaft(true, true);
        PathSearch.Result down = PathSearch.find(g, at(20, 9, 20), at(13, 0, 13), 0, 4000, PathSearch.Cost.NONE);
        long[] run = AiHatchBase.run(down.cells);
        assertTrue(run != null, "a run of rungs on the way");
        assertEquals(10, PosLong.blockX(run[1]));
        assertEquals(10, PosLong.blockZ(run[1]));
        assertTrue(PosLong.blockY(run[1]) - PosLong.blockY(run[2]) + 1 >= AiHatchBase.RUNGS, "rungs: " + PosLong.shortString(run[1]) + " to " + PosLong.shortString(run[2]));
        assertTrue(PosLong.blockY(run[2]) <= 1, "its foot by the room's floor: " + PosLong.shortString(run[2]));
    }

    @Test
    void aGrenadeDroppedDownATenBlockShaftIsAtItsFootBeforeItsFuseIsOut() {
        int t = AiHatchBase.fallTicks(10);
        assertTrue(t + FUSE_LEFT <= AiGrenadesBase.FUSE, "ten down in " + t + " ticks");
        assertTrue(AiHatchBase.fallTicks(60) + FUSE_LEFT > AiGrenadesBase.FUSE, "sixty down: it bursts in the air");
    }

}
