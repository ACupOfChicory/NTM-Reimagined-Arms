package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.ntmarms.BulletFx;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

// Block crumbs of NTM's machine cells (no particle texture: purple and black squares, as NTM's explosion debris
// next to a machine) get the machine's colours instead.
@Mixin(ParticleEngine.class)
public abstract class MixinParticleEngine {
    @Shadow
    protected ClientLevel level;

    @Shadow
    public abstract void add(Particle p);

    @Shadow
    @org.spongepowered.asm.mixin.Final
    private java.util.Map<net.minecraft.client.particle.ParticleRenderType, net.minecraft.client.particle.ParticleGroup<?>> particles;

    // measured only (Perf "Not ours")
    @org.spongepowered.asm.mixin.Unique
    private long ntmarms$tickAt, ntmarms$extractAt;

    @Inject(method = "tick", at = @At("HEAD"))
    private void ntmarms$tickStart(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ntmarms$tickAt = System.nanoTime();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void ntmarms$tickEnd(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        acup.ntmarms.Perf.other(acup.ntmarms.Perf.P_TICK, ntmarms$tickAt);
    }

    @Inject(method = "extract", at = @At("HEAD"))
    private void ntmarms$extractStart(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ntmarms$extractAt = System.nanoTime();
    }

    @Inject(method = "extract", at = @At("RETURN"))
    private void ntmarms$extractEnd(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        acup.ntmarms.Perf.other(acup.ntmarms.Perf.P_EXTRACT, ntmarms$extractAt);
        long n = 0;
        for (net.minecraft.client.particle.ParticleGroup<?> g : particles.values()) n += g.size();
        acup.ntmarms.Perf.particles(n);
    }

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void ntmarms$machineCrumbs(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
            CallbackInfoReturnable<Particle> cir) {
        if(acup.ntmarms.HoleBenchMetrics.ENABLED && (options.getType()==ParticleTypes.EXPLOSION || options.getType()==ParticleTypes.EXPLOSION_EMITTER)
                && acup.ntmarms.HoleBenchMetrics.explosion()) { cir.setReturnValue(null); return; }
        if (!(options instanceof BlockParticleOption block) || options.getType() != ParticleTypes.BLOCK || level == null
                || !acup.ntmarms.compat.Feature.BULLETS.on()) return;
        Particle p = BulletFx.missingTextureCrumb(level, block.getState(), x, y, z, xa, ya, za);
        if (p == null) return;
        add(p);
        cir.setReturnValue(p);
    }
}
