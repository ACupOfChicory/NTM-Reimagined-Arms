package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ArmorPAMeleeBase;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.MeleeHits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// A power armour's fist (RPA, NCRPA) strikes through a gun of NTM's in the hand: named, or it would pass for a bayonet
@Mixin(value = ArmorPAMeleeBase.class, remap = false)
public abstract class MixinMeleeFist {
    @WrapOperation(method = "hitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 1)
    private boolean gunfeel$fist(LivingEntity victim, ServerLevel level, DamageSource source, float damage, Operation<Boolean> hurt, @Local(argsOnly = true) boolean light) {
        return MeleeHits.blow(light ? "fist_light" : "fist", victim, () -> hurt.call(victim, level, source, damage));
    }
}
