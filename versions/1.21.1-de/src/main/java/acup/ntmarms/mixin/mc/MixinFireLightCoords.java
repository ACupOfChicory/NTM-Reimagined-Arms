package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.ntmarms.fire.FireSolidLight;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.21.1's copy (26.2 reads a block's light in LightCoordsUtil.getLightCoords; 1.21.1 in LevelRenderer.getLightColor,
 * which the shorter one calls): the fires' block light (FireBlockLight, without LambDynamicLights) in the light the game
 * reads for a block: the world's sections as they are built, particles, block entities. Not in a solid block
 * (FireSolidLight). Nothing when no fire lights.
 */
@Mixin(LevelRenderer.class)
public abstract class MixinFireLightCoords {
    @Inject(method = "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private static void ntmarms$fireLight(BlockAndTintGetter level, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int v = cir.getReturnValueI(), lit = FireSolidLight.lit(v, pos, v == 0 && state.isSolidRender(level, pos));
        if (lit != v) cir.setReturnValue(lit);
    }
}
