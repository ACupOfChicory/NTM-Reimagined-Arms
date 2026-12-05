package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ParticleStandHooks;
import acup.gunfeel.fire.FireBlockLight;

/**
 * The stand: the sections Sodium is asked to build again, by anyone (a block set, our light, LambDynamicLights'), to
 * set the fires' light's cost against LDL's. A count, nothing else. Nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class MixinSodiumRebuilds {
    @Inject(method = "scheduleRebuild(IIIZ)V", at = @At("HEAD"), require = 0)
    private void gunfeel$count(int x, int y, int z, boolean important, CallbackInfo ci) {
        if (ParticleStandHooks.ON) FireBlockLight.rebuilds++;
    }
}
