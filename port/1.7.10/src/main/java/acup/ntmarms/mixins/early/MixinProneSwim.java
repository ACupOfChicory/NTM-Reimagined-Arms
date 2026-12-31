package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.Prone;
import acup.ntmarms.ProneRender;
import net.minecraft.entity.EntityLivingBase;

// Client: every living body's swim amount, eased each tick toward lying or not (ProneRender; 26.2: Entity.updateSwimAmount)
@Mixin(EntityLivingBase.class)
public abstract class MixinProneSwim implements ProneRender.Swim {
    @Unique private float ntmarms$swim, ntmarms$swimO;

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void ntmarms$swimTick(CallbackInfo ci) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (!self.worldObj.isRemote) return;
        ntmarms$swimO = ntmarms$swim;
        ntmarms$swim = ProneRender.next(ntmarms$swim, Prone.lying(self));
    }

    @Override
    public float ntmarms$swim(float partial) {
        return ntmarms$swimO + (ntmarms$swim - ntmarms$swimO) * partial;
    }
}
