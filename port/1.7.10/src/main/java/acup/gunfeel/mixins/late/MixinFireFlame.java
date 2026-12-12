package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.particle.ParticleFlamethrower;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;

// NTM's flame particle with NTM's fire as cubes (VoxelFire): one the server put into a burning living thing is not
// drawn (the thing burns with cubes) and goes at once, as one off a flamethrower's bullet (FireStream draws the stream)
@Mixin(value = ParticleFlamethrower.class, remap = false)
public abstract class MixinFireFlame extends EntityFX {
    @Shadow
    public int type;

    @Unique
    private boolean gunfeel$hidden;

    protected MixinFireFlame(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void gunfeel$fireBorn(CallbackInfo ci) {
        if (!VoxelFire.replacing()) return;
        if (VoxelFire.hideAll() || VoxelFire.streaming > 0 && VoxelFire.drawingCubes()
                || VoxelFire.composing == 0 && VoxelFire.serverFlame(worldObj, posX, posY, posZ, type)) {
            gunfeel$hidden = true;
            setDead();
        }
    }

    @Inject(method = "renderParticle", at = @At("HEAD"), cancellable = true, remap = true)
    private void gunfeel$fireNoQuad(Tessellator tess, float partial, float x, float y, float z, float tx, float tz, CallbackInfo ci) {
        if (gunfeel$hidden) ci.cancel();
    }
}
