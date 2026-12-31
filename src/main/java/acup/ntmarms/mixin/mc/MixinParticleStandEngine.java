package acup.ntmarms.mixin.mc;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.ParticleStandHooks;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import net.minecraft.core.particles.ParticleOptions;

// The particle stand only (ParticleStand, off in the game): the particle tick timed with the groups' sizes, gathering
// them for drawing timed (by group) or skipped (its hidden frames), and every particle counted or refused (its X runs)
@Mixin(ParticleEngine.class)
public abstract class MixinParticleStandEngine {
    @Shadow
    @Final
    private Map<ParticleRenderType, ParticleGroup<?>> particles;

    @Unique
    private long ntmarms$standTickAt, ntmarms$standExtractAt;

    @Inject(method = "tick", at = @At("HEAD"))
    private void ntmarms$standTick(CallbackInfo ci) {
        if (ParticleStandHooks.ON) ntmarms$standTickAt = System.nanoTime();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void ntmarms$standTicked(CallbackInfo ci) {
        if (ParticleStandHooks.ON) acup.ntmarms.Wiring.checks().particles().ticked(System.nanoTime() - ntmarms$standTickAt, particles);
    }

    @Inject(method = "extract", at = @At("HEAD"), cancellable = true)
    private void ntmarms$standExtract(CallbackInfo ci) {
        if (!ParticleStandHooks.ON) return;
        if (acup.ntmarms.Wiring.checks().particles().hidden()) {
            ci.cancel();
            return;
        }
        ntmarms$standExtractAt = System.nanoTime();
    }

    @Inject(method = "extract", at = @At("RETURN"))
    private void ntmarms$standExtracted(CallbackInfo ci) {
        if (ParticleStandHooks.ON) acup.ntmarms.Wiring.checks().particles().extracted(System.nanoTime() - ntmarms$standExtractAt);
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleGroup;extractRenderState(Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/Camera;F)Lnet/minecraft/client/renderer/state/level/ParticleGroupRenderState;"))
    private ParticleGroupRenderState ntmarms$standGroupExtract(ParticleGroup<?> group, Frustum frustum, Camera camera, float partialTick,
            Operation<ParticleGroupRenderState> op) {
        if (!ParticleStandHooks.ON) return op.call(group, frustum, camera, partialTick);
        long at = System.nanoTime();
        ParticleGroupRenderState state = op.call(group, frustum, camera, partialTick);
        acup.ntmarms.Wiring.checks().particles().groupExtracted(group, state, System.nanoTime() - at);
        return state;
    }

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void ntmarms$standRefuse(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
            CallbackInfoReturnable<Particle> cir) {
        if (ParticleStandHooks.ON && acup.ntmarms.Wiring.checks().particles().refused(options)) cir.setReturnValue(null);
    }

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void ntmarms$standAdd(Particle p, CallbackInfo ci) {
        if (ParticleStandHooks.ON && acup.ntmarms.Wiring.checks().particles().added(p)) ci.cancel();
    }
}
