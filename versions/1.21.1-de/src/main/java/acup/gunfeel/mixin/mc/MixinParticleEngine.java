package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

// 1.21.1 only (delta's part, step D5): 26.2's ParticleEngine keeps ParticleGroups and has extract; 1.21.1's (checked
// with javap against NeoForge 21.1.249) keeps a queue of particles for each render type and draws them in
// render(LightTexture, Camera, float, Frustum, Predicate), which the three-argument render calls: that one is timed as
// 26.2's extract, and the particles counted there.
// Block crumbs of NTM's machine cells (no particle texture: purple and black) get the machine's colours through
// BulletFx.missingTextureCrumb, as 26.2's copy has it.
@Mixin(ParticleEngine.class)
public abstract class MixinParticleEngine {
    private static final String RENDER = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;F"
            + "Lnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V";

    @Shadow
    @org.spongepowered.asm.mixin.Final
    private java.util.Map<net.minecraft.client.particle.ParticleRenderType, java.util.Queue<Particle>> particles;

    @Shadow
    protected net.minecraft.client.multiplayer.ClientLevel level;

    @Shadow
    public abstract void add(Particle particle);

    // measured only (Perf "Not ours")
    @org.spongepowered.asm.mixin.Unique
    private long gunfeel$tickAt, gunfeel$extractAt;

    @Inject(method = "tick", at = @At("HEAD"))
    private void gunfeel$tickStart(CallbackInfo ci) {
        gunfeel$tickAt = System.nanoTime();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gunfeel$tickEnd(CallbackInfo ci) {
        acup.gunfeel.Perf.other(acup.gunfeel.Perf.P_TICK, gunfeel$tickAt);
    }

    @Inject(method = RENDER, at = @At("HEAD"))
    private void gunfeel$extractStart(CallbackInfo ci) {
        gunfeel$extractAt = System.nanoTime();
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void gunfeel$extractEnd(CallbackInfo ci) {
        acup.gunfeel.Perf.other(acup.gunfeel.Perf.P_EXTRACT, gunfeel$extractAt);
        long n = 0;
        for (var queue : particles.values()) n += queue.size();
        acup.gunfeel.Perf.particles(n);
    }

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void gunfeel$machineCrumbs(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
            CallbackInfoReturnable<Particle> cir) {
        if(acup.gunfeel.HoleBenchMetrics.ENABLED && (options.getType()==ParticleTypes.EXPLOSION || options.getType()==ParticleTypes.EXPLOSION_EMITTER)
                && acup.gunfeel.HoleBenchMetrics.explosion()) { cir.setReturnValue(null); return; }
        if (!(options instanceof net.minecraft.core.particles.BlockParticleOption block) || options.getType() != ParticleTypes.BLOCK || level == null
                || !acup.gunfeel.compat.Feature.BULLETS.on()) return;
        Particle p = acup.gunfeel.BulletFx.missingTextureCrumb(level, block.getState(), x, y, z, xa, ya, za);
        if (p == null) return;
        add(p);
        cir.setReturnValue(p);
    }
}
