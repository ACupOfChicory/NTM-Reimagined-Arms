package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.GameMath;
import acup.gunfeel.PosLong;
import net.minecraft.core.BlockPos;

/** core's AiDoorsBase geometry against the game's, bit for bit (N06b) */
class AiDoorsGeometryTest {
    private static final double[] EDGE = {0, -0.0, 0.1, -0.1, 0.05, -0.05, 0.9999999999999999, -0.9999999999999999, 1, -1, 1.1, -1.1, 63.9, 64, 64.1,
            -63.9, -64, -64.1, 1e-300, -1e-300, 2.9999999999999996, -2.9999999999999996, 30_000_000.5, -30_000_000.5, 319.95, -64.05};

    @Test
    void theBlockUnderItsFeetAsBlockPosContaining() {
        for (double x : EDGE) for (double y : EDGE) for (double z : EDGE) {
            BlockPos game = BlockPos.containing(x, y - 0.1, z);
            assertEquals(game.getX(), GameMath.floor(x), () -> "x " + x);
            assertEquals(game.getY(), GameMath.floor(y - 0.1), () -> "y " + y);
            assertEquals(game.getZ(), GameMath.floor(z), () -> "z " + z);
        }
        // feet at a whole y: the block a tenth under them, the one below
        for (int y = -64; y <= 320; y++) assertEquals(BlockPos.containing(0, y - 0.1, 0).getY(), GameMath.floor(y - 0.1));
        SplittableRandom r = new SplittableRandom(6);
        for (int i = 0; i < 300_000; i++) {
            double x = (r.nextDouble() - 0.5) * 6e7, y = (r.nextDouble() - 0.5) * 800, z = (r.nextDouble() - 0.5) * 6e7;
            BlockPos game = BlockPos.containing(x, y - 0.1, z);
            assertEquals(game.asLong(), PosLong.block(GameMath.floor(x), GameMath.floor(y - 0.1), GameMath.floor(z)));
        }
    }

    @Test
    void floorAsMthFloor() {
        // straight against the game's Mth.floor (AiBunkerBase.where floors y + 0.2), the edges and at random (N09a)
        for (double v : EDGE) {
            assertEquals(net.minecraft.util.Mth.floor(v), GameMath.floor(v), () -> "v " + v);
            assertEquals(net.minecraft.util.Mth.floor(v + 0.2), GameMath.floor(v + 0.2), () -> "v + 0.2 " + v);
        }
        for (int y = -64; y <= 320; y++) assertEquals(net.minecraft.util.Mth.floor(y - 0.2 + 0.2), GameMath.floor(y - 0.2 + 0.2));
        SplittableRandom r = new SplittableRandom(9);
        for (int i = 0; i < 300_000; i++) {
            double v = (r.nextDouble() - 0.5) * 6e7;
            assertEquals(net.minecraft.util.Mth.floor(v), GameMath.floor(v));
            assertEquals(net.minecraft.util.Mth.floor(v + 0.2), GameMath.floor(v + 0.2));
        }
    }

    @Test
    void aPathsCellPackedAsBlockPos() {
        int[] xs = {0, 1, -1, 30_000_000, -30_000_000, 33_554_431, -33_554_432};
        int[] ys = {0, 1, -1, -64, 319, 2047, -2048};
        for (int x : xs) for (int y : ys) for (int z : xs) {
            long l = new BlockPos(x, y, z).asLong();
            assertEquals(l, PosLong.block(x, y, z));
            assertEquals(x, PosLong.blockX(l));
            assertEquals(y, PosLong.blockY(l));
            assertEquals(z, PosLong.blockZ(l));
        }
    }

    @Test
    void theCentresDistanceAsVec3i() {
        SplittableRandom r = new SplittableRandom(7);
        for (int i = 0; i < 300_000; i++) {
            int bx = r.nextInt(-30_000_000, 30_000_000), by = r.nextInt(-64, 320), bz = r.nextInt(-30_000_000, 30_000_000);
            double x = bx + (r.nextDouble() - 0.5) * 8, y = by + (r.nextDouble() - 0.5) * 8, z = bz + (r.nextDouble() - 0.5) * 8;
            assertEquals(Double.doubleToRawLongBits(new BlockPos(bx, by, bz).distToCenterSqr(x, y, z)),
                    Double.doubleToRawLongBits(AiDoorsBase.distToCenterSqr(bx, by, bz, x, y, z)));
        }
        for (double x : EDGE) for (double y : EDGE)
            assertEquals(Double.doubleToRawLongBits(new BlockPos(3, -4, 5).distToCenterSqr(x, y + 0.5, -x)),
                    Double.doubleToRawLongBits(AiDoorsBase.distToCenterSqr(3, -4, 5, x, y + 0.5, -x)));
    }
}
