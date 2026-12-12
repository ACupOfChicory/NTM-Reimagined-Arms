package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import acup.gunfeel.fire.FireLerpTarget;
import net.minecraft.entity.EntityLivingBase;

// where the client's copy of a mob is going to (FireLerpTarget); other players keep their own (MixinOtherPlayerLerp)
@Mixin(EntityLivingBase.class)
public abstract class MixinLivingLerp implements FireLerpTarget {
    @Shadow
    protected int newPosRotationIncrements;
    @Shadow
    protected double newPosX, newPosY, newPosZ;

    @Override
    public boolean gunfeel$lerping() {
        return newPosRotationIncrements > 0;
    }

    @Override
    public double gunfeel$lerpX() {
        return newPosX;
    }

    @Override
    public double gunfeel$lerpY() {
        return newPosY;
    }

    @Override
    public double gunfeel$lerpZ() {
        return newPosZ;
    }
}
