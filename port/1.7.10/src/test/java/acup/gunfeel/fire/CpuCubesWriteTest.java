package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;

/** Core's cubes in the one buffer: the glowing ones from its start, black fire's from their place, none past either's end. */
class CpuCubesWriteTest {
    private static final int S = FireCubes.STRIDE;

    @Test
    void glowFirstDarkAfter() {
        FireCubes cubes = new FireCubes(8);
        for (int i = 0; i < 3; i++) cubes.spawn(10, 64, 5 + i, 0, 0, 0, 1F, 60, FireCubes.FIRE, 0F, 0F, 0F, 0.1F);
        for (int i = 0; i < 3; i++) cubes.spawn(10, 66, 5 + i, 0, 0, 0, 1F, 60, FireCubes.BLACK, 0F, 0F, 0F, 0.1F);
        ByteBuffer all = ByteBuffer.allocateDirect((8 + 2) * S + 4).order(ByteOrder.nativeOrder());
        all.putInt(10 * S, 0x5A5A5A5A);
        long n = CpuCubes.write(cubes, all, 8 * S, 2, 10, 64, 0, 0F, 0F, 1F, CpuCubes.NEAR);
        assertEquals(3, (int) n);
        // (room for two)
        assertEquals(2, (int) (n >>> 32));
        for (int i = 0; i < 3; i++) {
            assertEquals(0F, all.getFloat(i * S), 1e-3F);
            assertEquals(5F + i, all.getFloat(i * S + 8), 1e-3F);
        }
        assertEquals(2F, all.getFloat(8 * S + 4), 1e-3F);
        assertEquals(6F, all.getFloat(9 * S + 8), 1e-3F);
        assertEquals(0, all.getInt(3 * S + 12));
        assertEquals(0x5A5A5A5A, all.getInt(10 * S));
    }
}
