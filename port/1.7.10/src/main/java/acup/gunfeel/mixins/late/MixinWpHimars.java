package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityArtilleryRocket;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.gas.WpSmoke;
import net.minecraft.util.MovingObjectPosition;

// Server: NTM's white phosphorus HIMARS rocket (himars_standard_wp, ItemAmmoHIMARS's sixth) lets this mod's white smoke
// out in place of its mushroom; its blast, shrapnel, fire and phosphorus on the living as they were. With smoke off, or
// the spot shut in, the mushroom as before.
@Mixin(targets = "com.hbm.items.weapon.ItemAmmoHIMARS$6", remap = false)
public abstract class MixinWpHimars {
    @WrapOperation(method = "onImpact", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/ItemAmmoHIMARS;standardMush(Lcom/hbm/entity/projectile/EntityArtilleryRocket;Lnet/minecraft/util/MovingObjectPosition;F)V"))
    private void gunfeel$smoke(EntityArtilleryRocket rocket, MovingObjectPosition mop, float scale, Operation<Void> original) {
        if (mop == null || mop.hitVec == null || !WpSmoke.mushroom(rocket.worldObj, mop.hitVec.xCoord, mop.hitVec.yCoord, mop.hitVec.zCoord, WpSmoke.HIMARS))
            original.call(rocket, mop, scale);
    }
}
