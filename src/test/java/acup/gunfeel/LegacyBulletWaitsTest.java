package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

// NTM's old bullet at a block on the client: only the server knows whether it broke the block and flies on
class LegacyBulletWaitsTest {
    private static final BlockHitResult BLOCK = new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false);

    @Test
    void theClientsWaitsAtABlock() {
        assertTrue(LegacyBullets.waits(BLOCK, true, true));
    }

    @Test
    void theServersEndsThere() {
        assertFalse(LegacyBullets.waits(BLOCK, false, true));
    }

    @Test
    void npcShotsOffLeavesNtms() {
        assertFalse(LegacyBullets.waits(BLOCK, true, false));
    }

    @Test
    void aCreatureIsNtms() {
        assertFalse(LegacyBullets.waits(new EntityHitResult(null, Vec3.ZERO), true, true));
    }
}
