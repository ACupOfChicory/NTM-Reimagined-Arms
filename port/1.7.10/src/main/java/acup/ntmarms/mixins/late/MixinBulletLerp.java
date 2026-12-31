package acup.ntmarms.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.hbm.entity.projectile.EntityThrowableInterp;

import acup.ntmarms.fire.FireLerpTarget;

// where the client's copy of NTM's bullet is going to (FireLerpTarget)
@Mixin(value = EntityThrowableInterp.class, remap = false)
public abstract class MixinBulletLerp implements FireLerpTarget {
    @Shadow
    protected int turnProgress;
    @Shadow
    protected double syncPosX, syncPosY, syncPosZ;

    @Override
    public boolean ntmarms$lerping() {
        return turnProgress > 0;
    }

    @Override
    public double ntmarms$lerpX() {
        return syncPosX;
    }

    @Override
    public double ntmarms$lerpY() {
        return syncPosY;
    }

    @Override
    public double ntmarms$lerpZ() {
        return syncPosZ;
    }
}
