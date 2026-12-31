package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.ParticleStandHooks;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;

// The particle stand only (ParticleStand, off in the game): the quad particles' vertices written (prepareGroup) and
// their draw recorded (executeGroup), timed, the draw on the GPU too. Nothing where another mod (Sodium) takes those methods over
@Mixin(QuadParticleFeatureRenderer.class)
public abstract class MixinParticleStandQuads {
    @Unique
    private long ntmarms$standPrepareAt, ntmarms$standExecuteAt;

    @Inject(method = "prepareGroup", at = @At("HEAD"), require = 0)
    private void ntmarms$standPrepare(CallbackInfo ci) {
        if (ParticleStandHooks.ON) ntmarms$standPrepareAt = System.nanoTime();
    }

    @Inject(method = "prepareGroup", at = @At("RETURN"), require = 0)
    private void ntmarms$standPrepared(CallbackInfo ci) {
        if (ParticleStandHooks.ON) acup.ntmarms.Wiring.checks().particles().prepared(System.nanoTime() - ntmarms$standPrepareAt);
    }

    @Inject(method = "executeGroup", at = @At("HEAD"), require = 0)
    private void ntmarms$standExecute(CallbackInfo ci) {
        if (!ParticleStandHooks.ON) return;
        ntmarms$standExecuteAt = System.nanoTime();
        acup.ntmarms.Wiring.checks().particles().gpuBegin(ParticleStandHooks.Probe.GPU_QUADS);
    }

    @Inject(method = "executeGroup", at = @At("RETURN"), require = 0)
    private void ntmarms$standExecuted(CallbackInfo ci) {
        if (!ParticleStandHooks.ON) return;
        acup.ntmarms.Wiring.checks().particles().gpuEnd(ParticleStandHooks.Probe.GPU_QUADS);
        acup.ntmarms.Wiring.checks().particles().executed(System.nanoTime() - ntmarms$standExecuteAt);
    }
}
