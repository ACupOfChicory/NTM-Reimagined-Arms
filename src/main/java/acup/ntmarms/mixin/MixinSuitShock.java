package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.extprop.PlayerState;
import com.hbm.items.armor.ArmorSuitEffects;
import com.hbm.items.armor.ModArmorItem;

import acup.ntmarms.SuitShock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// An electric shock (SuitShock): the set has none of what NTM gives a charged one, nor its wearer a jetpack. And a set
// of Lunar Cybernetics that has run dry does not kill its wearer while the one door is open: no armour is the price there.
@Mixin(value = ArmorSuitEffects.class, remap = false)
public abstract class MixinSuitShock {
    @Inject(method = "hasFullSet(Lnet/minecraft/world/entity/LivingEntity;Lcom/hbm/items/armor/ModArmorItem$Suit;Z)Z", at = @At("RETURN"),
            cancellable = true, require = 1)
    private static void ntmarms$shocked(LivingEntity entity, ModArmorItem.Suit suit, boolean requireCharge, CallbackInfoReturnable<Boolean> cir) {
        if (requireCharge && cir.getReturnValueZ() && SuitShock.on(entity)) cir.setReturnValue(false);
    }

    @Inject(method = "jetpackKind", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$grounded(Player player, CallbackInfoReturnable<ArmorSuitEffects.Jetpack> cir) {
        if (SuitShock.on(player)) cir.setReturnValue(null);
    }

    //? if >=26 {
    @Inject(method = "modularJetpackFlies", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$modularGrounded(Player player, PlayerState props, CallbackInfoReturnable<Boolean> cir) {
        if (SuitShock.on(player)) cir.setReturnValue(false);
    }
    //?}

    @Inject(method = "bjBrownout", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$brownout(ServerPlayer player, CallbackInfo ci) {
        if (SuitShock.spares()) ci.cancel();
    }
}
