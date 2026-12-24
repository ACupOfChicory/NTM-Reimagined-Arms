package acup.gunfeel.mixin.mc;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.spongepowered.asm.mixin.Mixin;

import acup.gunfeel.gas.GasServer;
//? if >=26 {
import net.minecraft.server.level.ServerPlayer;
//?}
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;

// The healing a full hunger bar gives (both of its rates), none while a mustard dose shuts it: here only whose hunger is
// counted, MixinGasHeal withholds the healing. Another mod may have a method of its own in place of this one, healing by
// any call or none: nothing inside it is looked for
@Mixin(FoodData.class)
public abstract class MixinGasFoodHeal {
    @WrapMethod(method = "tick")
    //? if >=26 {
    private void gunfeel$fed(ServerPlayer player, Operation<Void> original) {
    //?} else {
    /*private void gunfeel$fed(Player player, Operation<Void> original) {
    *///?}
        Player before = GasServer.hungerOf(player);
        try {
            original.call(player);
        } finally {
            GasServer.hungerOf(before);
        }
    }
}
