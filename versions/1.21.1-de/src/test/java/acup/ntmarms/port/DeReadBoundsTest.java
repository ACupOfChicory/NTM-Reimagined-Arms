package acup.ntmarms.port;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import org.junit.jupiter.api.Test;

// DE keeps a multiblock's search for its core inside the 3 x 3 chunks a section is built from (BlockReadBounds), but
// reads their corner through a VarHandle, which a private field refuses: without META-INF/accesstransformer.cfg's two
// lines it lets every read through, and a section by a big machine (launchpad_soyuz) ends the game. DE's own classes and
// Minecraft's here, as the game has them.
class DeReadBoundsTest {
    /** what a section of chunk (0, 2) is built from: chunks -1..1 x 1..3 */
    private static RenderChunkRegion region(int minX, int minZ) throws ReflectiveOperationException {
        for (Constructor<?> c : RenderChunkRegion.class.getDeclaredConstructors()) {
            if (c.getParameterCount() != 4) continue;
            c.setAccessible(true);
            Object chunks = java.lang.reflect.Array.newInstance(c.getParameterTypes()[3].getComponentType(), 9);
            return (RenderChunkRegion) c.newInstance(null, minX, minZ, chunks);
        }
        throw new AssertionError("RenderChunkRegion is made of something else");
    }

    private static boolean canRead(RenderChunkRegion region, int x, int z) throws ReflectiveOperationException {
        Method m = Class.forName("com.hbm.util.BlockReadBounds$Client").getDeclaredMethod("canRead", BlockGetter.class, int.class, int.class, int.class);
        m.setAccessible(true);
        try {
            return (boolean) m.invoke(null, region, x, 64, z);
        } catch (InvocationTargetException e) {
            throw new AssertionError(e.getCause());
        }
    }

    @Test
    void aReadPastTheRegionIsRefused() throws ReflectiveOperationException {
        RenderChunkRegion region = region(-1, 1);
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> region.getBlockState(new BlockPos(0, 64, 15)), "the read that ends the game");
        assertFalse(canRead(region, 0, 15), "DE lets the read that ends the game through");
        assertTrue(canRead(region, 0, 16));
    }

    @Test
    void itRefusesWhatIsOutsideAndNothingElse() throws ReflectiveOperationException {
        for (int minX : new int[] { -3, -1, 0, 2 }) for (int minZ : new int[] { -2, 0, 1 }) {
            RenderChunkRegion region = region(minX, minZ);
            for (int x = -80; x <= 80; x += 7) for (int z = -80; z <= 80; z += 5) {
                int cx = (x >> 4) - minX, cz = (z >> 4) - minZ;
                assertEquals(cx >= 0 && cx < 3 && cz >= 0 && cz < 3, canRead(region, x, z), minX + "," + minZ + " " + x + "," + z);
            }
        }
    }
}
