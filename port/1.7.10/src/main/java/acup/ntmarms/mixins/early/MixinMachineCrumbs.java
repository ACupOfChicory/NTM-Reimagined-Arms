package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import acup.ntmarms.BulletFx;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;

/**
 * Block crumbs of a block with no texture for them (purple and black squares) get the drawn machine's colours instead
 * (26.2: MixinParticleEngine). Every crumb of 1.7.10 comes by here, whoever makes it.
 */
@Mixin(EffectRenderer.class)
public abstract class MixinMachineCrumbs {
    @ModifyVariable(method = "addEffect", at = @At("HEAD"), argsOnly = true)
    private EntityFX ntmarms$machineCrumbs(EntityFX made) {
        return BulletFx.crumb(made);
    }
}
