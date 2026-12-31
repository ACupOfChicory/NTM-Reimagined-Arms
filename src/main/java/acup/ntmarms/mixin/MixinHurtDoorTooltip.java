package acup.ntmarms.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.resistance.DamageResistanceHandler;

import acup.ntmarms.BalanceTips;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

// Client: NTM's thresholds and shares of a set are not shown while a player's hurt does not ask for them (BalanceTips has the
// numbers in their place)
@Mixin(value = DamageResistanceHandler.class, remap = false)
public abstract class MixinHurtDoorTooltip {
    //? if >=26 {
    @Inject(method = "appendTooltip", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "addInfo", at = @At("HEAD"), cancellable = true, require = 1)
    *///?}
    private static void ntmarms$byHealth(ItemStack stack, Consumer<Component> out, CallbackInfo ci) {
        if (BalanceTips.instead()) ci.cancel();
    }
}
