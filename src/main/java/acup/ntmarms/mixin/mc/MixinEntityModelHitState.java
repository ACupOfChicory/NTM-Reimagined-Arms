package acup.ntmarms.mixin.mc;

import acup.ntmarms.ModelHitState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityModelHitState {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void ntmarms$target(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
        ((ModelHitState) state).ntmarms$target(entity instanceof LivingEntity living ? living : null);
    }
}
