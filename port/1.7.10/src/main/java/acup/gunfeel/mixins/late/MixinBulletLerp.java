package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.hbm.entity.projectile.EntityThrowableInterp;

import acup.gunfeel.fire.FireLerpTarget;

// where the client's copy of NTM's bullet is going to (FireLerpTarget)
@Mixin(value = EntityThrowableInterp.class, remap = false)
public abstract class MixinBulletLerp implements FireLerpTarget {
    @Shadow
    protected int turnProgress;
    @Shadow
    protected double syncPosX, syncPosY, syncPosZ;

    @Override
    public boolean gunfeel$lerping() {
        return turnProgress > 0;
    }

    @Override
    public double gunfeel$lerpX() {
        return syncPosX;
    }

    @Override
    public double gunfeel$lerpY() {
        return syncPosY;
    }

    @Override
    public double gunfeel$lerpZ() {
        return syncPosZ;
    }
}
