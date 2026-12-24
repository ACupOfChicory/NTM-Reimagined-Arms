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

// The natural healing of a peaceful world, whatever the hunger: none while a mustard dose shuts it (GasServer.noRegen).
// 1.21.1 has it in the player's aiStep
//? if >=26 {
@Mixin(ServerPlayer.class)
//?} else {
/*@Mixin(Player.class)
*///?}
public abstract class MixinGasPeacefulHeal {
    //? if >=26 {
    @WrapOperation(method = "tickRegeneration", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"))
    private void gunfeel$peaceful(ServerPlayer player, float hp, Operation<Void> original) {
    //?} else {
    /*@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private void gunfeel$peaceful(Player player, float hp, Operation<Void> original) {
    *///?}
        if (!GasServer.noRegen(player)) original.call(player, hp);
    }
}
