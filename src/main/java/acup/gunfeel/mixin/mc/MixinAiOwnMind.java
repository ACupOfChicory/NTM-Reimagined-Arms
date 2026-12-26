package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ai.AiBots;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

// What a mob does each tick besides its goals: a piglin's or a villager's Brain, a mod's own steps. One the mob AI
// drives does none of it, whatever its kind: two minds would pull its legs and its hands two ways.
@Mixin(Mob.class)
public abstract class MixinAiOwnMind {
    //? if >=26 {
    @WrapOperation(method = "serverAiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;customServerAiStep(Lnet/minecraft/server/level/ServerLevel;)V"))
    private void gunfeel$aiBot(Mob mob, ServerLevel level, Operation<Void> original) {
        if (AiBots.get(mob) == null) original.call(mob, level);
    }
    //?} else {
    /*@WrapOperation(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;customServerAiStep()V"))
    private void gunfeel$aiBot(Mob mob, Operation<Void> original) {
        if (AiBots.get(mob) == null) original.call(mob);
    }
    *///?}
}
