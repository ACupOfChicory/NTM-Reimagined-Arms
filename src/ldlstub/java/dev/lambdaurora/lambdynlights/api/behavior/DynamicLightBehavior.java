package dev.lambdaurora.lambdynlights.api.behavior;

import net.minecraft.core.BlockPos;

/**
 * LambDynamicLights 4.x's DynamicLightBehavior as far as NTM's fire's light uses it (FireLdlBehavior): only compiled
 * against, never in the mod's jar; in the game LDL's own is the one (FireLdl looks for LDL before it makes a light).
 */
public interface DynamicLightBehavior {
    double lightAtPos(BlockPos pos, double falloff);

    BoundingBox getBoundingBox();

    boolean hasChanged();

    default boolean isRemoved() {
        return false;
    }

    record BoundingBox(int startX, int startY, int startZ, int endX, int endY, int endZ) {
    }
}
