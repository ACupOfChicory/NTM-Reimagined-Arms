package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.ability.WeaponAbility;

import acup.gunfeel.MeleeHits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// NTM's Vampire (a second hurt past the armour, all of it given back) and Stunning (Slowness and Weakness V for up to 15
// seconds) are not for players behind the one door: MeleeHits has its own of both, by the balance's table
@Mixin(value = WeaponAbility.class, remap = false)
public abstract class MixinMeleeAbility {
    @Inject(method = "drain", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gunfeel$drain(ServerLevel world, Player attacker, LivingEntity victim, float amount, CallbackInfo ci) {
        if (MeleeHits.holds(victim)) ci.cancel();
    }

    @Inject(method = "stun", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gunfeel$stun(LivingEntity victim, int ticks, CallbackInfo ci) {
        if (MeleeHits.holds(victim)) ci.cancel();
    }
}
