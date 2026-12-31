package acup.ntmarms.mixin.mc;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import acup.ntmarms.gas.GasServer;
import net.minecraft.world.entity.LivingEntity;

// The regeneration effect's healing, whatever gave the effect (a potion, a golden apple, a beacon, an armour set): at a
// mustard dose no faster than Regeneration I's (GasServer.regenerates). The effect itself stays as it is
@Mixin(targets = "net.minecraft.world.effect.RegenerationMobEffect")
public abstract class MixinGasRegeneration {
    @WrapOperation(method = "applyEffectTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"))
    private void ntmarms$regeneration(LivingEntity entity, float hp, Operation<Void> original) {
        if (GasServer.regenerates(entity, hp)) original.call(entity, hp);
    }
}
