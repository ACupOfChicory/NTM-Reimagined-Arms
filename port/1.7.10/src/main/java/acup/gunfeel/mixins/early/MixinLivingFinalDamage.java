package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;

import acup.gunfeel.FinalDamage;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// The damage of a mob's hurt after the armour (FinalDamage; 26.2: LivingDamageEvent.Pre, MixinVanillaBack). The game
// writes over its argument on the way, so the damage as it came is taken at the head.
@Mixin(EntityLivingBase.class)
public abstract class MixinLivingFinalDamage {
    @Inject(method = "damageEntity", at = @At("HEAD"), require = 1)
    private void gunfeel$livingRaw(DamageSource source, float amount, CallbackInfo ci, @Share("raw") LocalFloatRef raw) {
        raw.set(amount);
    }

    @WrapOperation(method = "damageEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;applyArmorCalculations(Lnet/minecraft/util/DamageSource;F)F"), require = 1)
    private float gunfeel$livingArmor(EntityLivingBase target, DamageSource source, float amount, Operation<Float> original) {
        return FinalDamage.armor(target, amount, original.call(target, source, amount));
    }

    @ModifyExpressionValue(method = "damageEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;applyPotionDamageCalculations(Lnet/minecraft/util/DamageSource;F)F"), require = 1)
    private float gunfeel$livingFinal(float damage, DamageSource source, float amount, @Share("raw") LocalFloatRef raw) {
        return FinalDamage.of((EntityLivingBase) (Object) this, source, raw.get(), damage);
    }
}
