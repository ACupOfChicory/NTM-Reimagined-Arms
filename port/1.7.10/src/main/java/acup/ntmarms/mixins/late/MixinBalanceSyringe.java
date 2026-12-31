package acup.ntmarms.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.ModItems;
import com.hbm.items.special.ItemSyringe;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.BalanceKit;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.PotionEffect;

// The balance's medicine (BalanceKit): Med-X gives Resistance I for 60 s (NTM: III for 4 min), the super stimpak heals
// its 25 HP over 12 s (NTM: at once). Used on oneself (onItemRightClick) and injected into another (hitEntity). All of
// 1.7.10's syringes are this one class: each call is every syringe's, told by the item.
@Mixin(value = ItemSyringe.class, remap = false)
public abstract class MixinBalanceSyringe {
    @WrapOperation(method = "onItemRightClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/EntityPlayer;heal(F)V"), require = 2, remap = true)
    private void ntmarms$healSelf(EntityPlayer player, float amount, Operation<Void> original) {
        if (ntmarms$slow()) BalanceKit.healOverTime(player, amount);
        else original.call(player, amount);
    }

    @WrapOperation(method = "hitEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;heal(F)V"), require = 2, remap = true)
    private void ntmarms$healOther(EntityLivingBase target, float amount, Operation<Void> original) {
        if (ntmarms$slow()) BalanceKit.healOverTime(target, amount);
        else original.call(target, amount);
    }

    @WrapOperation(method = "onItemRightClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;addPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"), require = 1, remap = true)
    private void ntmarms$effectSelf(EntityPlayer player, PotionEffect effect, Operation<Void> original) {
        original.call(player, ntmarms$medx(effect));
    }

    @WrapOperation(method = "hitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;addPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"), require = 1, remap = true)
    private void ntmarms$effectOther(EntityLivingBase target, PotionEffect effect, Operation<Void> original) {
        original.call(target, ntmarms$medx(effect));
    }

    @Unique
    private boolean ntmarms$slow() {
        return (Object) this == ModItems.syringe_metal_super && BalanceKit.superStimpakOn();
    }

    @Unique
    private PotionEffect ntmarms$medx(PotionEffect effect) {
        return (Object) this == ModItems.syringe_metal_medx ? BalanceKit.medx(effect) : effect;
    }
}
