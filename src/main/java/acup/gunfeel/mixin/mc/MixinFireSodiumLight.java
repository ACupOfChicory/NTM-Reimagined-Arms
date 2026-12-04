package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.fire.FireBlockLight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;

/**
 * Sodium's copy of the world its sections are built from: its block light with the fires' (FireBlockLight), for its
 * smooth lighting, which reads a block's light from here as well as through LightCoordsUtil. Nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
public abstract class MixinFireSodiumLight {
    @Inject(method = "getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"), cancellable = true,
            require = 0)
    private void gunfeel$fireLight(LightLayer layer, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (layer != LightLayer.BLOCK) return;
        int d = FireBlockLight.level(pos);
        if (d > cir.getReturnValueI()) cir.setReturnValue(d);
    }
}
