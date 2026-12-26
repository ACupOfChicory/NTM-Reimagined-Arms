package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.BalanceFinal;
import acup.gunfeel.GunHit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// NTM makes a bullet's hit's damage source: with no shooter (a turret's) it names neither, so the balance keeps the
// source with its bullet from here (BalanceFinal.hitSource), and the view's tilt where it flew from (GunHit)
@Mixin(value = BulletConfig.class, remap = false)
public abstract class MixinBalanceTurretSource {
    //? if >=26 {
    // by its whole signature: NTM's other getDamage names no projectile, a blast's
    @Inject(method = "getDamage(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/world/damagesource/DamageSource;",
            at = @At("RETURN"))
    private static void gunfeel$source(net.minecraft.world.level.Level level, Entity projectile, LivingEntity shooter,
            net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> kind,
    //?} else {
    /*@Inject(method = "getDamage", at = @At("RETURN"))
    private static void gunfeel$source(Entity projectile, LivingEntity shooter, com.hbm.util.DamageClass kind,
    *///?}
            CallbackInfoReturnable<DamageSource> cir) {
        if (shooter != null || projectile == null) return;
        BalanceFinal.hitSource(projectile, cir.getReturnValue());
        GunHit.shotBy(projectile, cir.getReturnValue());
    }
}
