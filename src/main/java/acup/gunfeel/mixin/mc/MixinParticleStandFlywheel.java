package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.ParticleStandHooks;

// The particle stand only (ParticleStand, off in the game): Flywheel's frame (its visuals updated, NTM's particle
// visuals among them) and its drawing, timed. Nothing when Flywheel (CrankShaft) is missing or changed
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.impl.visualization.VisualizationManagerImpl", remap = false)
public abstract class MixinParticleStandFlywheel {
    @Unique
    private long gunfeel$standFrameAt, gunfeel$standRenderAt;

    @Inject(method = "beginFrame", at = @At("HEAD"), require = 0)
    private void gunfeel$standFrame(CallbackInfo ci) {
        if (ParticleStandHooks.ON) gunfeel$standFrameAt = System.nanoTime();
    }

    @Inject(method = "beginFrame", at = @At("RETURN"), require = 0)
    private void gunfeel$standFramed(CallbackInfo ci) {
        if (ParticleStandHooks.ON) acup.gunfeel.Wiring.checks().particles().flywheelFrame(System.nanoTime() - gunfeel$standFrameAt);
    }

    // render: the solid visuals; renderOit: the translucent ones (NTM's particle visuals), each on the GPU too
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void gunfeel$standRender(CallbackInfo ci) {
        if (!ParticleStandHooks.ON) return;
        gunfeel$standRenderAt = System.nanoTime();
        acup.gunfeel.Wiring.checks().particles().gpuBegin(ParticleStandHooks.Probe.GPU_FLYWHEEL);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void gunfeel$standRendered(CallbackInfo ci) {
        if (!ParticleStandHooks.ON) return;
        acup.gunfeel.Wiring.checks().particles().gpuEnd(ParticleStandHooks.Probe.GPU_FLYWHEEL);
        acup.gunfeel.Wiring.checks().particles().flywheelRender(System.nanoTime() - gunfeel$standRenderAt);
    }

    @Inject(method = "renderOit", at = @At("HEAD"), require = 0)
    private void gunfeel$standOit(CallbackInfoReturnable<Boolean> cir) {
        if (!ParticleStandHooks.ON) return;
        gunfeel$standRenderAt = System.nanoTime();
        acup.gunfeel.Wiring.checks().particles().gpuBegin(ParticleStandHooks.Probe.GPU_FLYWHEEL);
    }

    @Inject(method = "renderOit", at = @At("RETURN"), require = 0)
    private void gunfeel$standOitDone(CallbackInfoReturnable<Boolean> cir) {
        if (!ParticleStandHooks.ON) return;
        acup.gunfeel.Wiring.checks().particles().gpuEnd(ParticleStandHooks.Probe.GPU_FLYWHEEL);
        acup.gunfeel.Wiring.checks().particles().flywheelRender(System.nanoTime() - gunfeel$standRenderAt);
    }
}
