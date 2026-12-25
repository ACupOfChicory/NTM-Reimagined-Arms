package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.SinglePointExplosionEntityProcessor;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;

import acup.gunfeel.BlastParts;
import acup.gunfeel.HeadDamage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Server: NTM's SinglePointExplosionEntityProcessor (C4 and dynamite blocks, plastic explosive, the oil well's and the boilers'
// blowups, the torpedo, the gold and volatile creepers) by the body's parts, as MixinWaterBlastProcessor does MultiPoint:
// each part's distance and rays from its own points to the blast's centre, the parts' mean multiplier after the armour
// (BlastParts). Its locals by name, NTM's jar keeps them. 1.21.1 has a mixin of its own.
@Mixin(value = SinglePointExplosionEntityProcessor.class, remap = false)
public abstract class MixinBlastPartsStandard {
    @WrapMethod(method = "sweep")
    private void gunfeel$parts(ComposableExplosion blast, Operation<Void> original) {
        BlastParts.begin(true);
        try {
            original.call(blast);
        } finally {
            BlastParts.end();
        }
    }

    // how much of the mob the blast sees: NTM keeps only its product with the distance's share
    @ModifyExpressionValue(method = "sweep", at = @At(value = "INVOKE",
            target = "Lcom/hbm/explosion/vanillant/standard/SinglePointExplosionEntityProcessor;exposure(Lcom/hbm/util/LineOfSight$Batch;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;)F"),
            require = 1)
    private float gunfeel$seen(float exposure, @Share("seen") LocalFloatRef seen) {
        seen.set(exposure);
        return exposure;
    }

    @WrapOperation(method = "sweep", at = @At(value = "INVOKE",
            target = "Lcom/hbm/explosion/vanillant/standard/SinglePointExplosionEntityProcessor;defaultDamage(DF)F"), require = 1)
    private float gunfeel$damage(double impact, float range, Operation<Float> original, @Local(name = "entity") Entity entity,
            @Local(argsOnly = true) ComposableExplosion blast, @Local(name = "centre") Vec3 centre, @Share("seen") LocalFloatRef seen) {
        float whole = original.call(impact, range);
        return BlastParts.damage(entity, blast.level(), centre, new Vec3[] { centre }, range, whole, seen.get(),
                (ds, part, push) -> original.call(push, range), ds -> ds, k -> k);
    }

    @WrapOperation(method = "sweep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            require = 1)
    private boolean gunfeel$hurt(Entity entity, ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        float m = BlastParts.multiplier(entity);
        if (!(entity instanceof LivingEntity living)) return original.call(entity, level, source, amount);
        // on the body too: a blast's hurt is a shot's (the hit marker, HitMarkers)
        if (m == 1F) return HeadDamage.shot(living, () -> original.call(entity, level, source, amount));
        return HeadDamage.attack(living, amount, m, d -> original.call(entity, level, source, d));
    }
}
