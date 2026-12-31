package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.Perf;

// Client, measured only (Perf "Not ours"): Flywheel's frame (its visuals, NTM's explosion smoke among them, updated
// for the frame) and its drawing. Nothing when Flywheel (CrankShaft) is missing or changed
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.impl.visualization.VisualizationManagerImpl", remap = false)
public abstract class MixinFlywheelFrame {
    @Unique
    private long ntmarms$frameAt, ntmarms$renderAt;

    @Inject(method = "beginFrame", at = @At("HEAD"), require = 0)
    private void ntmarms$frameStart(CallbackInfo ci) {
        ntmarms$frameAt = System.nanoTime();
    }

    @Inject(method = "beginFrame", at = @At("RETURN"), require = 0)
    private void ntmarms$frameEnd(CallbackInfo ci) {
        Perf.other(Perf.FW_FRAME, ntmarms$frameAt);
    }

    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void ntmarms$renderStart(CallbackInfo ci) {
        ntmarms$renderAt = System.nanoTime();
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void ntmarms$renderEnd(CallbackInfo ci) {
        Perf.other(Perf.FW_RENDER, ntmarms$renderAt);
    }
}
