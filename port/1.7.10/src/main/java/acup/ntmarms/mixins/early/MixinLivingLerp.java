package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import acup.ntmarms.fire.FireLerpTarget;
import net.minecraft.entity.EntityLivingBase;

// where the client's copy of a mob is going to (FireLerpTarget); other players keep their own (MixinOtherPlayerLerp)
@Mixin(EntityLivingBase.class)
public abstract class MixinLivingLerp implements FireLerpTarget {
    @Shadow
    protected int newPosRotationIncrements;
    @Shadow
    protected double newPosX, newPosY, newPosZ;

    @Override
    public boolean ntmarms$lerping() {
        return newPosRotationIncrements > 0;
    }

    @Override
    public double ntmarms$lerpX() {
        return newPosX;
    }

    @Override
    public double ntmarms$lerpY() {
        return newPosY;
    }

    @Override
    public double ntmarms$lerpZ() {
        return newPosZ;
    }
}
