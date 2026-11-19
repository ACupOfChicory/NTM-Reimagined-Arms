package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.fire.FireBlockLight;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The fires' block light (FireBlockLight, without LambDynamicLights) in the light the game reads for a block: the
 * world's sections as they are built (vanilla's, and Sodium's, which reads it here too), particles, block entities.
 * Nothing when no fire lights.
 */
@Mixin(LightCoordsUtil.class)
public abstract class MixinFireLightCoords {
    @Inject(method = "getLightCoords(Lnet/minecraft/util/LightCoordsUtil$BrightnessGetter;Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private static void gunfeel$fireLight(LightCoordsUtil.BrightnessGetter getter, BlockAndLightGetter level, BlockState state, BlockPos pos,
            CallbackInfoReturnable<Integer> cir) {
        int v = cir.getReturnValueI(), lit = FireBlockLight.lit(v, pos);
        if (lit != v) cir.setReturnValue(lit);
    }
}
