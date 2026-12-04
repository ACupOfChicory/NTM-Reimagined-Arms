package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.particle.ParticleAshes;
import com.hbm.particle.ParticleSkeleton;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.client.particle.Particle;

// NTM's ashes and skeleton of a mob burnt (or shot) to death lie 60 s, hundreds of them after a crowd burns (the owner
// 11-21: a minute is far too long): with NTM's fire as cubes (VoxelFire) 10 s, fading out over their last 2 s as NTM's
// do. An explosion's gibs (ParticleSkeleton.makeGib, its own 30 s set after this) stay NTM's
@Mixin(value = {ParticleAshes.class, ParticleSkeleton.class}, remap = false)
public abstract class MixinFireAshes {
    /** Ticks they lie with NTM's fire as cubes. */
    private static final int LIE = 200;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gunfeel$ashesShorter(CallbackInfo ci) {
        if (!VoxelFire.replacing()) return;
        Particle self = (Particle) (Object) this;
        self.setLifetime(LIE + (int) (Math.random() * 20));
    }
}
