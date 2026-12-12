package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceGuns;

// The balance's gun damage (BalanceGuns) for a beam: a beam hits what it hits inside its shot constructor
// (performHitscan), so its damage gets the mult just before (the standard fire, the Tau's charged shot). A wrapped
// call: an @Inject may stand only at a constructor's end. The shooter and the round are on the beam by then.
@Mixin(value = EntityBulletBeamBase.class, remap = false)
public abstract class MixinBalanceGunBeam {
    @WrapOperation(method = "<init>(Lnet/minecraft/entity/EntityLivingBase;Lcom/hbm/items/weapon/sedna/BulletConfig;FFDDD)V",
            at = @At(value = "INVOKE", target = "Lcom/hbm/entity/projectile/EntityBulletBeamBase;performHitscan()V"), require = 1)
    private void gunfeel$balanceBeam(EntityBulletBeamBase self, Operation<Void> hitscan) {
        self.damage = BalanceGuns.shot(self, self.thrower, self.config, self.damage);
        hitscan.call(self);
    }
}
