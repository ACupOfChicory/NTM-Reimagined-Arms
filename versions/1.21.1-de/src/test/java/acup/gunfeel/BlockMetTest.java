package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

// DE takes anything but null for an impact: a bullet or a beam that met no block must not go off in the air.
class BlockMetTest {
    @Test
    void aMissIsNoImpact() {
        assertNull(BlockMet.orNull(BlockHitResult.miss(new Vec3(0, 64, 16), Direction.UP, new BlockPos(0, 64, 16))));
        assertNull(BlockMet.orNull(null));
        BlockHitResult hit = new BlockHitResult(new Vec3(0, 64, 8), Direction.NORTH, new BlockPos(0, 64, 8), false);
        assertSame(hit, BlockMet.orNull(hit));
    }

    @Test
    void theBulletsAndTheBeamsAnswerDeByIt() throws IOException {
        for (String mixin : List.of("MixinThrowableHit", "MixinBeamBlocks")) {
            assertTrue(ClientClasses.calls("acup/gunfeel/mixin/" + mixin).contains(
                    "BlockMet.orNull(Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/phys/BlockHitResult;"), mixin);
        }
    }
}
