package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.HeadDamage;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;

// The part a bullet or a beam hits (HeadDamage) in place of NTM's own headshot multiplier: the three standard hits of
// NTM's bullets (lambda 1) and beams (2, 3).
@Mixin(value = BulletConfig.class, remap = false)
public abstract class MixinHeadDamage {
    @WrapOperation(method = "lambda$static$1", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;attackEntityFromNT(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;FZZDFF)Z"), require = 1)
    private static boolean gunfeel$bulletPart(EntityLivingBase target, DamageSource source, float damage, boolean iFrames, boolean cancel, double knockback,
            float threshold, float piercing, Operation<Boolean> original, EntityBulletBaseMK4 bullet, MovingObjectPosition impact) {
        if (!HeadDamage.on()) return original.call(target, source, damage, iFrames, cancel, knockback, threshold, piercing);
        float base = HeadDamage.base(bullet, target, impact, damage);
        return HeadDamage.attack(target, base, HeadDamage.multiplier(bullet, target),
                d -> original.call(target, source, d, iFrames, cancel, knockback, threshold, piercing));
    }

    @WrapOperation(method = {"lambda$static$2", "lambda$static$3"}, at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;attackEntityFromNT(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;FZZDFF)Z"), require = 2)
    private static boolean gunfeel$beamPart(EntityLivingBase target, DamageSource source, float damage, boolean iFrames, boolean cancel, double knockback,
            float threshold, float piercing, Operation<Boolean> original, EntityBulletBeamBase beam, MovingObjectPosition impact) {
        if (!HeadDamage.on()) return original.call(target, source, damage, iFrames, cancel, knockback, threshold, piercing);
        return HeadDamage.attack(target, damage, HeadDamage.beamMultiplier(target, impact),
                d -> original.call(target, source, d, iFrames, cancel, knockback, threshold, piercing));
    }
}
