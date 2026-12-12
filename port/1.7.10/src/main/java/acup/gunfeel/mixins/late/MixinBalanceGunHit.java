package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm.util.EntityDamageUtil;

import acup.gunfeel.BalanceGuns;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// The balance's gun damage (BalanceGuns): a balanced shot's hit gets its pair's additions to the ammo's armour threshold
// negation and piercing (NTM's hit lambdas pass the ammo's own; the projectile is the damage source's direct entity).
@Mixin(value = EntityDamageUtil.class, remap = false)
public abstract class MixinBalanceGunHit {
    @ModifyVariable(method = "attackEntityFromNT(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;FZZDFF)Z", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 1)
    private static float gunfeel$balanceNeg(float neg, EntityLivingBase living, DamageSource source) {
        float[] e = BalanceGuns.extra(source.getSourceOfDamage());
        return e == null ? neg : neg + e[0];
    }

    @ModifyVariable(method = "attackEntityFromNT(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;FZZDFF)Z", at = @At("HEAD"), ordinal = 2, argsOnly = true, require = 1)
    private static float gunfeel$balancePen(float pen, EntityLivingBase living, DamageSource source) {
        float[] e = BalanceGuns.extra(source.getSourceOfDamage());
        return e == null ? pen : Math.min(1F, pen + e[1]);
    }
}
