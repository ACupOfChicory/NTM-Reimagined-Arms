package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

// 1.21.1 only: DE's bullets and beams take null for "no block met" (EntityThrowableNT.doHitscan, HitscanUtil) and
// anything else for an impact, a MISS too: the round goes off in the air where its tick ends. Our clips answer a MISS.
public final class BlockMet {
    private BlockMet() {
    }

    public static @Nullable BlockHitResult orNull(@Nullable BlockHitResult hit) {
        return hit == null || hit.getType() == HitResult.Type.MISS ? null : hit;
    }
}
