package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import acup.gunfeel.fire.FireLerpTarget;
import net.minecraft.client.entity.EntityOtherPlayerMP;

// where the client's copy of another player is going to (FireLerpTarget): it keeps its own, not the mobs' fields
@Mixin(EntityOtherPlayerMP.class)
public abstract class MixinOtherPlayerLerp implements FireLerpTarget {
    @Shadow
    private int otherPlayerMPPosRotationIncrements;
    @Shadow
    private double otherPlayerMPX, otherPlayerMPY, otherPlayerMPZ;

    @Override
    public boolean gunfeel$lerping() {
        return otherPlayerMPPosRotationIncrements > 0;
    }

    @Override
    public double gunfeel$lerpX() {
        return otherPlayerMPX;
    }

    @Override
    public double gunfeel$lerpY() {
        return otherPlayerMPY;
    }

    @Override
    public double gunfeel$lerpZ() {
        return otherPlayerMPZ;
    }
}
