package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.fire.FireBlockLight;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/** The fires' block light (FireBlockLight, without LambDynamicLights) on entities, every frame. */
@Mixin(EntityRenderer.class)
public abstract class MixinFireEntityLight {
    @Inject(method = "getBlockLightLevel", at = @At("RETURN"), cancellable = true)
    private void gunfeel$fireLight(Entity entity, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int d = FireBlockLight.level(pos);
        if (d > cir.getReturnValueI()) cir.setReturnValue(d);
    }
}
