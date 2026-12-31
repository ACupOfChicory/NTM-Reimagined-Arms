package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.client.particle.VisualParticle;
import com.hbm.particle.BlackPowderSmokeParticle;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.ntmarms.PowderSmoke;
import acup.ntmarms.smoke.client.SmokeRender;

//? if >=26 {
import net.minecraft.client.particle.ParticleRenderType;
//?} else {
/*import com.hbm.backport.client.particle.ParticleRenderType;
*///?}

// NTM's black powder smoke with a shader pack on: no Flywheel visual, and of PowderSmoke's group. The pack is asked for
// when the particle comes and at every tick, as NTM asks for Flywheel there; without a pack all is as in NTM
@Mixin(value = BlackPowderSmokeParticle.class, remap = false)
public abstract class MixinPowderSmoke implements VisualParticle {
    @Override
    public void refreshVisual() {
        if (SmokeRender.irisPack()) removeVisual();
        else VisualParticle.super.refreshVisual();
    }

    @ModifyReturnValue(method = "getGroup", at = @At("RETURN"))
    private ParticleRenderType ntmarms$group(ParticleRenderType group) {
        return SmokeRender.irisPack() ? PowderSmoke.GROUP : group;
    }
}
