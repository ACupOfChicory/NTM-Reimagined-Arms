package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.backport.client.particle.ParticleGroup;
import com.hbm.backport.client.particle.ParticleGroupRenderState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.NtmCasings;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;

// DE's draw of a particle group takes the state its casings' bodies were drawn from earlier in the frame (NtmCasings).
// Another DE without this call: nothing applies, NtmCasings leaves the casings DE's.
@Pseudo
@Mixin(targets = "com.hbm.backport.client.particle.ParticleBridge", remap = false)
public abstract class MixinCasingState {
    @WrapOperation(method = "renderGroup", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/hbm/backport/client/particle/ParticleGroup;extractRenderState(Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/Camera;F)Lcom/hbm/backport/client/particle/ParticleGroupRenderState;"))
    private static ParticleGroupRenderState ntmarms$state(ParticleGroup<?> group, Frustum frustum, Camera camera, float partialTick,
            Operation<ParticleGroupRenderState> original) {
        return NtmCasings.state(group, () -> original.call(group, frustum, camera, partialTick));
    }
}
