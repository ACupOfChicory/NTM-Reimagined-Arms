package acup.gunfeel.mixins.late;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm.explosion.vanillant.standard.ExplosionEffectStandard;

import acup.gunfeel.BlastParticles;

/**
 * NTM's standard blast effect on the client: its loop puffing and smoking at every block of the blast goes through at most
 * BlastParticles.MAX of them (26.2: MixinBlastParticleCap).
 */
@Mixin(value = ExplosionEffectStandard.class, remap = false)
public abstract class MixinBlastParticleCap {
    @ModifyVariable(method = "performClient", at = @At("HEAD"), argsOnly = true)
    private static List<?> gunfeel$cap(List<?> blocks) {
        return BlastParticles.cap(blocks);
    }
}
