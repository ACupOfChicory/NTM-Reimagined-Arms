package acup.gunfeel.mixin.mc;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import acup.gunfeel.gas.GasServer;
import net.minecraft.world.entity.LivingEntity;

// The regeneration effect's healing, whatever gave the effect (a potion, a golden apple, a beacon): none while a mustard
// dose shuts it (GasServer.noRegen). The effect itself stays on, and heals again once the dose is down
@Mixin(targets = "net.minecraft.world.effect.RegenerationMobEffect")
public abstract class MixinGasRegeneration {
    @WrapOperation(method = "applyEffectTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"))
    private void gunfeel$regeneration(LivingEntity entity, float hp, Operation<Void> original) {
        if (!GasServer.noRegen(entity)) original.call(entity, hp);
    }
}
