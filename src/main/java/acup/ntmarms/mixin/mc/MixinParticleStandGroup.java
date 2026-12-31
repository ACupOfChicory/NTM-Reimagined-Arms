package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.ParticleStandHooks;
import net.minecraft.client.particle.ParticleGroup;

// The particle stand only (ParticleStand, off in the game): each particle group's tick timed
@Mixin(ParticleGroup.class)
public abstract class MixinParticleStandGroup {
    @Unique
    private long ntmarms$standAt;

    @Inject(method = "tickParticles", at = @At("HEAD"))
    private void ntmarms$standStart(CallbackInfo ci) {
        if (ParticleStandHooks.ON) ntmarms$standAt = System.nanoTime();
    }

    @Inject(method = "tickParticles", at = @At("RETURN"))
    private void ntmarms$standEnd(CallbackInfo ci) {
        if (ParticleStandHooks.ON) acup.ntmarms.Wiring.checks().particles().groupTicked(this, System.nanoTime() - ntmarms$standAt);
    }
}
