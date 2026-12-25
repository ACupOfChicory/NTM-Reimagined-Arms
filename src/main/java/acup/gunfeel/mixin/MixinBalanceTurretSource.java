package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.BalanceFinal;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// NTM makes a bullet's hit's damage source: with no shooter (a turret's) it names neither, so the balance keeps the
// source with its bullet from here (BalanceFinal.hitSource)
@Mixin(value = BulletConfig.class, remap = false)
public abstract class MixinBalanceTurretSource {
    @Inject(method = "getDamage", at = @At("RETURN"))
    private static void gunfeel$source(Entity projectile, LivingEntity shooter,
            //? if >=26 {
            net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> kind,
            //?} else {
            /*com.hbm.util.DamageClass kind,
            *///?}
            CallbackInfoReturnable<DamageSource> cir) {
        if (shooter == null) BalanceFinal.hitSource(projectile, cir.getReturnValue());
    }
}
