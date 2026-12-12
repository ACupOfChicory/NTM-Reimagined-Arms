package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.particle.ParticleAshes;
import com.hbm.particle.ParticleSkeleton;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;

// NTM's ashes and skeleton of a mob burnt (or shot) to death lie 60 s, hundreds of them after a crowd burns: with NTM's
// fire as cubes (VoxelFire) 10 s, fading out over their last 2 s as NTM's do. An explosion's gibs
// (ParticleSkeleton.makeGib, its own 30 s set after this) stay NTM's
@Mixin(value = {ParticleAshes.class, ParticleSkeleton.class}, remap = false)
public abstract class MixinFireAshes extends EntityFX {
    /** Ticks they lie with NTM's fire as cubes. */
    @Unique
    private static final int gunfeel$LIE = 200;

    protected MixinFireAshes(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gunfeel$ashesShorter(CallbackInfo ci) {
        if (VoxelFire.replacing()) particleMaxAge = gunfeel$LIE + (int) (Math.random() * 20);
    }
}
