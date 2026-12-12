package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.ModItems;
import com.hbm.items.special.ItemSyringe;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceKit;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.PotionEffect;

// The balance's medicine (BalanceKit): Med-X gives Resistance I for 60 s (NTM: III for 4 min), the super stimpak heals
// its 25 HP over 12 s (NTM: at once). Used on oneself (onItemRightClick) and injected into another (hitEntity). All of
// 1.7.10's syringes are this one class: each call is every syringe's, told by the item.
@Mixin(value = ItemSyringe.class, remap = false)
public abstract class MixinBalanceSyringe {
    @WrapOperation(method = "onItemRightClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/EntityPlayer;heal(F)V"), require = 2, remap = true)
    private void gunfeel$healSelf(EntityPlayer player, float amount, Operation<Void> original) {
        if (gunfeel$slow()) BalanceKit.healOverTime(player, amount);
        else original.call(player, amount);
    }

    @WrapOperation(method = "hitEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;heal(F)V"), require = 2, remap = true)
    private void gunfeel$healOther(EntityLivingBase target, float amount, Operation<Void> original) {
        if (gunfeel$slow()) BalanceKit.healOverTime(target, amount);
        else original.call(target, amount);
    }

    @WrapOperation(method = "onItemRightClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;addPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"), require = 1, remap = true)
    private void gunfeel$effectSelf(EntityPlayer player, PotionEffect effect, Operation<Void> original) {
        original.call(player, gunfeel$medx(effect));
    }

    @WrapOperation(method = "hitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;addPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"), require = 1, remap = true)
    private void gunfeel$effectOther(EntityLivingBase target, PotionEffect effect, Operation<Void> original) {
        original.call(target, gunfeel$medx(effect));
    }

    @Unique
    private boolean gunfeel$slow() {
        return (Object) this == ModItems.syringe_metal_super && BalanceKit.superStimpakOn();
    }

    @Unique
    private PotionEffect gunfeel$medx(PotionEffect effect) {
        return (Object) this == ModItems.syringe_metal_medx ? BalanceKit.medx(effect) : effect;
    }
}
