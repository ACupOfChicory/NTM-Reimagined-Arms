package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.HurtDoor;
import acup.ntmarms.fire.FlamerHits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// NTM's burning, each kind's own tick: the damage of fire and balefire is the pair's on a body a flamer pair lit
// (MixinFlamerBurn), of phosphorus and black fire NTM's
@Mixin(targets = "com.hbm.handler.EntityEffectHandler$Burn", remap = false)
public abstract class MixinFlamerBurnTick {
    @Shadow @Final int damagePeriod;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$hurt(LivingEntity e, ServerLevel level, DamageSource source, float hp, Operation<Boolean> hurt) {
        String kind = ((Enum<?>) (Object) this).name();
        if (!HurtDoor.person(e)) return ntmarms$dealt(kind, e, level, source, hp, hurt);
        // the source is the game's fire for all four kinds: the door is told which
        boolean[] done = {false};
        HurtDoor.burning(e, kind, damagePeriod, () -> done[0] = ntmarms$dealt(kind, e, level, source, hp, hurt));
        return done[0];
    }

    @Unique
    private static boolean ntmarms$dealt(String kind, LivingEntity e, ServerLevel level, DamageSource source, float hp, Operation<Boolean> hurt) {
        if (kind.equals("FIRE") || kind.equals("BALEFIRE")) return FlamerHits.ntmBurn(e, () -> hurt.call(e, level, source, hp));
        return hurt.call(e, level, source, hp);
    }
}
