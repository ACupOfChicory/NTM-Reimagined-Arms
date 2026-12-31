package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.Perf;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;

// Client, measured only (Perf "Not ours"): how long the game hands the particles to the renderer
@Mixin(ParticlesRenderState.class)
public abstract class MixinParticlesSubmit {
    @Unique
    private long ntmarms$at;

    @Inject(method = "submit", at = @At("HEAD"))
    private void ntmarms$start(CallbackInfo ci) {
        ntmarms$at = System.nanoTime();
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void ntmarms$end(CallbackInfo ci) {
        Perf.other(Perf.P_SUBMIT, ntmarms$at);
    }
}
