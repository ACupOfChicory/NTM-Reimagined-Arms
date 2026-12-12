package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.EntityProcessorCrossSmooth;
import com.hbm.util.DamageResistanceHandler.DamageClass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ExplosiveDamage;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

/**
 * A bullet's blast on each creature: the round's contact on the one it struck, the blast's share by area
 * (ExplosiveDamage; 26.2: MixinExplosiveProcessor).
 */
@Mixin(value = EntityProcessorCrossSmooth.class, remap = false)
public abstract class MixinExplosiveProcessor implements ExplosiveDamage.Processor {
    @Shadow protected float fixedDamage;
    @Shadow protected DamageClass clazz;

    @Unique private ExplosiveDamage.Blast gunfeel$blast;

    @Override
    public boolean gunfeel$explosive() {
        return clazz == DamageClass.EXPLOSIVE;
    }

    @Override
    public void gunfeel$bind(ExplosionVNT explosion) {
        gunfeel$blast = ExplosiveDamage.bind(explosion, fixedDamage);
    }

    @Override
    public ExplosiveDamage.Blast gunfeel$blast() {
        return gunfeel$blast;
    }

    // the body's parts, the scheme's ladder and the armour's blast power (26.2: BlastParts, BalanceFinal.blastAt,
    // BalanceArmor.withBlastPower, HeadDamage.shot) wait for foxtrot's HeadDamage and balance
    @WrapOperation(method = "attackEntity", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;attackEntityFromNT(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;FZZDFF)Z"))
    private boolean gunfeel$damage(EntityLivingBase target, DamageSource source, float amount, boolean first, boolean second, double knockback,
            float threshold, float piercing, Operation<Boolean> original) {
        float total = ExplosiveDamage.damage(gunfeel$blast, target, amount);
        return ExplosiveDamage.attack(target, source, total, first, second, knockback, threshold, piercing);
    }
}
