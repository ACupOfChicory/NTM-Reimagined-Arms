package acup.gunfeel.mixin.mc;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import acup.gunfeel.gas.GasServer;
//? if >=26 {
import net.minecraft.server.level.ServerPlayer;
//?} else {
/*import net.minecraft.world.entity.player.Player;
*///?}
import net.minecraft.world.food.FoodData;

// The healing a full hunger bar gives (both of its rates): none while a mustard dose shuts it (GasServer.noRegen)
@Mixin(FoodData.class)
public abstract class MixinGasFoodHeal {
    //? if >=26 {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"))
    private void gunfeel$fed(ServerPlayer player, float hp, Operation<Void> original) {
    //?} else {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private void gunfeel$fed(Player player, float hp, Operation<Void> original) {
    *///?}
        if (!GasServer.noRegen(player)) original.call(player, hp);
    }
}
