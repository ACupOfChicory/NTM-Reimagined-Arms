package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.HealFight;
//? if >=26 {
import net.minecraft.server.level.ServerPlayer;
//?} else {
/*import net.minecraft.world.entity.player.Player;
*///?}
import net.minecraft.world.food.FoodData;

// The hunger bar's healing in a fight (HealFight): while it may not heal, the bar takes the player for a whole one, so no
// hunger is spent on a heal called off.
@Mixin(FoodData.class)
public abstract class MixinHealFood {
    //? if >=26 {
    @WrapMethod(method = "tick")
    private void gunfeel$fight(ServerPlayer player, Operation<Void> original) {
        HealFight.fed(() -> original.call(player));
    }

    // another mod may have a tick of its own in place of this one: the heal itself is still weighed
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isHurt()Z"), require = 0)
    private boolean gunfeel$feeds(ServerPlayer player, Operation<Boolean> original) {
        return original.call(player) && HealFight.feeds(player);
    }
    //?} else {
    /*@WrapMethod(method = "tick")
    private void gunfeel$fight(Player player, Operation<Void> original) {
        HealFight.fed(() -> original.call(player));
    }

    // another mod may have a tick of its own in place of this one: the heal itself is still weighed
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isHurt()Z"), require = 0)
    private boolean gunfeel$feeds(Player player, Operation<Boolean> original) {
        return original.call(player) && HealFight.feeds(player);
    }
    *///?}
}
