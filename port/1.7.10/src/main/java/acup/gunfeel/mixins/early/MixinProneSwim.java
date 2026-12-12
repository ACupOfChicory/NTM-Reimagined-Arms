package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.Prone;
import acup.gunfeel.ProneRender;
import net.minecraft.entity.EntityLivingBase;

// Client: every living body's swim amount, eased each tick toward lying or not (ProneRender; 26.2: Entity.updateSwimAmount)
@Mixin(EntityLivingBase.class)
public abstract class MixinProneSwim implements ProneRender.Swim {
    @Unique private float gunfeel$swim, gunfeel$swimO;

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void gunfeel$swimTick(CallbackInfo ci) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (!self.worldObj.isRemote) return;
        gunfeel$swimO = gunfeel$swim;
        gunfeel$swim = ProneRender.next(gunfeel$swim, Prone.lying(self));
    }

    @Override
    public float gunfeel$swim(float partial) {
        return gunfeel$swimO + (gunfeel$swim - gunfeel$swimO) * partial;
    }
}
