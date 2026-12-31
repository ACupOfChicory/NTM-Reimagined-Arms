package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.ability.WeaponAbility;

import acup.ntmarms.MeleeHits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// NTM's Vampire (a second hurt past the armour, all of it given back) and Stunning (Slowness and Weakness V for up to 15
// seconds) are not for players behind the one door: MeleeHits has its own of both, by the balance's table
//? if >=26 {
@Mixin(value = WeaponAbility.class, remap = false)
public abstract class MixinMeleeAbility {
    @Inject(method = "drain", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$drain(ServerLevel world, Player attacker, LivingEntity victim, float amount, CallbackInfo ci) {
        if (MeleeHits.holds(victim)) ci.cancel();
    }

    @Inject(method = "stun", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$stun(LivingEntity victim, int ticks, CallbackInfo ci) {
        if (MeleeHits.holds(victim)) ci.cancel();
    }
}
//?} else {
/*// 1.21.1: an ability is a class of its own, the second and the third of the list
@Mixin(targets = {"com.hbm.handler.ability.WeaponAbility$2", "com.hbm.handler.ability.WeaponAbility$3"}, remap = false)
public abstract class MixinMeleeAbility {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true, require = 1)
    private void ntmarms$own(ServerLevel world, int level, Player attacker, LivingEntity victim, CallbackInfo ci) {
        Object ability = this;
        if ((ability == WeaponAbility.VAMPIRE || ability == WeaponAbility.STUN) && MeleeHits.holds(victim)) ci.cancel();
    }
}
*///?}
