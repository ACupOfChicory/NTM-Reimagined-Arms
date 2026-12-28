package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.MobHurts;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// A mob hurt under the one balance (MobHurts): NTM calls a hurt off before it is dealt when a threshold or a resistance
// would leave nothing of it; one that has a least share is let through to get it
//? if >=26 {
@Mixin(value = com.hbm.handler.resistance.DamageResistanceHandler.class, remap = false)
//?} else {
/*@Mixin(value = com.hbm.util.EntityDamageUtil.class, remap = false)
*///?}
public abstract class MixinMobHurts {
    //? if >=26 {
    @Inject(method = "refuses", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gunfeel$floored(LivingEntity entity, DamageSource source, float amount, float pierceDT, float pierce, CallbackInfoReturnable<Boolean> cir) {
        if (MobHurts.floored(entity, source)) cir.setReturnValue(false);
    }
    //?} else {
    /*// the refusal is a part of allowsAttack here, after what the armour's own filter has refused
    @WrapOperation(method = "allowsAttack", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/EntityDamageUtil;getDTDR(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FFF)[F"), require = 1)
    private static float[] gunfeel$floored(LivingEntity entity, DamageSource source, float amount, float pierceDT, float pierce, Operation<float[]> original) {
        return MobHurts.floored(entity, source) ? new float[2] : original.call(entity, source, amount, pierceDT, pierce);
    }
    *///?}
}
