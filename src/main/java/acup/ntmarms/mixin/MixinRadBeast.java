package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.mob.RADBeastEntity;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.MobHurts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// A RAD Beast's pulse under the one balance (MobHurts): its blow meets the armour as any mob's, a wall between it and its
// prey stops two thirds of the blow and of the radiation, and the radiation it leaves has a limit
@Mixin(targets = "com.hbm.entity.mob.RADBeastEntity$RadiationAttackGoal", remap = false)
public abstract class MixinRadBeast {
    @Shadow @Final private RADBeastEntity beast;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/handler/radiation/RadiationSystemNT;incrementRad(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;D)V"))
    private void ntmarms$radiation(ServerLevel level, BlockPos at, double rad, Operation<Void> original) {
        if (!MobHurts.pulses()) {
            original.call(level, at, rad);
            return;
        }
        double share = MobHurts.reach(beast, beast.getTarget());
        RadiationSystemNT.incrementRad(level, at, rad * share, MobHurts.mostRad(share));
    }

    //? if >=26 {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$blow(LivingEntity target, ServerLevel level, DamageSource source, float damage, Operation<Boolean> original) {
        if (!MobHurts.pulses()) return original.call(target, level, source, damage);
        boolean[] done = {false};
        float reached = (float) (damage * MobHurts.reach(beast, target));
        MobHurts.pulse(() -> done[0] = original.call(target, level, source, reached));
        return done[0];
    }
    //?} else {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$blow(LivingEntity target, DamageSource source, float damage, Operation<Boolean> original) {
        if (!MobHurts.pulses()) return original.call(target, source, damage);
        boolean[] done = {false};
        float reached = (float) (damage * MobHurts.reach(beast, target));
        MobHurts.pulse(() -> done[0] = original.call(target, source, reached));
        return done[0];
    }
    *///?}
}
