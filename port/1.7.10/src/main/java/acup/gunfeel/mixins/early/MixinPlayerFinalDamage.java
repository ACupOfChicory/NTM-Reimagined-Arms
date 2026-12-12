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
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

// The same as MixinLivingFinalDamage for a player, whose hurt is a method of its own with Forge's special armour.
@Mixin(EntityPlayer.class)
public abstract class MixinPlayerFinalDamage {
    @Inject(method = "damageEntity", at = @At("HEAD"), require = 1)
    private void gunfeel$playerRaw(DamageSource source, float amount, CallbackInfo ci, @Share("raw") LocalFloatRef raw) {
        raw.set(amount);
    }

    @WrapOperation(method = "damageEntity", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/common/ISpecialArmor$ArmorProperties;ApplyArmor(Lnet/minecraft/entity/EntityLivingBase;[Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/DamageSource;D)F"),
            require = 1)
    private float gunfeel$playerArmor(EntityLivingBase target, ItemStack[] worn, DamageSource source, double amount, Operation<Float> original) {
        return FinalDamage.armor(target, (float) amount, original.call(target, worn, source, amount));
    }

    @ModifyExpressionValue(method = "damageEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;applyPotionDamageCalculations(Lnet/minecraft/util/DamageSource;F)F"), require = 1)
    private float gunfeel$playerFinal(float damage, DamageSource source, float amount, @Share("raw") LocalFloatRef raw) {
        return FinalDamage.of((EntityLivingBase) (Object) this, source, raw.get(), damage);
    }

    @Inject(method = "damageEntity", at = @At("RETURN"), require = 1)
    private void gunfeel$playerOver(DamageSource source, float amount, CallbackInfo ci, @Share("raw") LocalFloatRef raw) {
        FinalDamage.over((EntityLivingBase) (Object) this, source, raw.get());
    }
}
