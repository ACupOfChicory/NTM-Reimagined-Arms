package acup.ntmarms.mixin.mc;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import acup.ntmarms.gas.GasRules;
import acup.ntmarms.gas.GasState;
import acup.ntmarms.gas.client.GasClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1 runs the effects on the client too, where the regeneration effect fills the player's own hearts between the
// server's words on them. At a mustard dose the server holds the effect back (MixinGasRegeneration), and the hearts would
// run ahead and fall back: there only the server fills them. (26.2 runs the effects on the server alone)
@Mixin(targets = "net.minecraft.world.effect.RegenerationMobEffect")
public abstract class MixinGasRegenerationClient {
    @WrapOperation(method = "applyEffectTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"))
    private void ntmarms$shown(LivingEntity entity, float hp, Operation<Void> original) {
        if (entity instanceof LocalPlayer && GasClient.dose(GasState.MUSTARD) >= GasRules.MUSTARD_L1) return;
        original.call(entity, hp);
    }
}
