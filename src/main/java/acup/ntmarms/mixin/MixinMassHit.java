package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.mob.MassEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.hitmarker.HitMarkers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

// Server: MASS goes at a player's first hurt and says no damage was done, so the game tells of none; its shooter's
// marker is sent from here, once: the hurts after it find it gone
@Mixin(value = MassEntity.class, remap = false)
public abstract class MixinMassHit {
    @WrapMethod(method = "hurtServer")
    private boolean ntmarms$gone(ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        LivingEntity self = (LivingEntity) (Object) this;
        boolean there = !self.isRemoved();
        boolean hurt = original.call(level, source, amount);
        if (there && self.isRemoved()) HitMarkers.vanished(self, source);
        return hurt;
    }
}
