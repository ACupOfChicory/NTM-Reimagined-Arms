package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.food.MedicalIVItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.HealFight;
import net.minecraft.world.entity.player.Player;

// The blood bag in a fight (HealFight).
@Mixin(value = MedicalIVItem.class, remap = false)
public abstract class MixinHealBlood {
    //? if >=26 {
    @WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"), require = 1)
    //?} else {
    /*@WrapOperation(method = "backport$use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"), require = 1)
    *///?}
    private void gunfeel$heal(Player player, float hp, Operation<Void> original) {
        HealFight.dose(player, HealFight.BLOOD, () -> original.call(player, hp));
    }
}
