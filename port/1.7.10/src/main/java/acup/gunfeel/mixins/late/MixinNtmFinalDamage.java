package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.util.EntityDamageUtil;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;

import acup.gunfeel.FinalDamage;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// The same as MixinLivingFinalDamage for NTM's own hurt of players and mobs: its guns' (damageEntityNT), and the older
// one (damageEntity).
@Mixin(value = EntityDamageUtil.class, remap = false)
public abstract class MixinNtmFinalDamage {
    @Inject(method = {"damageEntityNT", "damageEntity"}, at = @At("HEAD"), require = 2)
    private static void gunfeel$ntmRaw(EntityLivingBase target, DamageSource source, float amount, CallbackInfo ci, @Share("raw") LocalFloatRef raw) {
        raw.set(amount);
    }

    @WrapOperation(method = {"damageEntityNT", "damageEntity"}, at = {
            @At(value = "INVOKE", target = "Lcom/hbm/util/EntityDamageUtil;applyArmorCalculationsNT(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)F"),
            @At(value = "INVOKE", target = "Lcom/hbm/util/EntityDamageUtil;applyArmorCalculations(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)F")},
            require = 2)
    private static float gunfeel$ntmArmor(EntityLivingBase target, DamageSource source, float amount, Operation<Float> original) {
        return FinalDamage.armor(target, amount, original.call(target, source, amount));
    }

    @ModifyExpressionValue(method = {"damageEntityNT", "damageEntity"}, at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;applyPotionDamageCalculations(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)F"), require = 2)
    private static float gunfeel$ntmFinal(float damage, EntityLivingBase target, DamageSource source, float amount, @Share("raw") LocalFloatRef raw) {
        return FinalDamage.of(target, source, raw.get(), damage);
    }

    @Inject(method = {"damageEntityNT", "damageEntity"}, at = @At("RETURN"), require = 2)
    private static void gunfeel$ntmOver(EntityLivingBase target, DamageSource source, float amount, CallbackInfo ci, @Share("raw") LocalFloatRef raw) {
        FinalDamage.over(target, source, raw.get());
    }
}
