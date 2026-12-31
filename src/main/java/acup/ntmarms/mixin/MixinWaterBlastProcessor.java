package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.MultiPointExplosionEntityProcessor;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.ntmarms.BlastParts;
import acup.ntmarms.ExplosiveDamage;
import acup.ntmarms.HeadDamage;
import acup.ntmarms.NtmBlast;
import acup.ntmarms.water.WaterBlast;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Server: a blast with its centre in water (WaterBlast) reaches mobs in water out to waterBlastRadius × its range;
// those out of the water take it by its own range, half the damage and half the push. NTM's bullets and grenades
// blow up through MultiPointExplosionEntityProcessor (WeaponExplosionEntityProcessor): its locals by name, NTM's jar
// keeps them. 1.21.1 has a mixin of its own.
@Mixin(value = MultiPointExplosionEntityProcessor.class, remap = false)
public abstract class MixinWaterBlastProcessor {
    @WrapMethod(method = "sweep")
    private void ntmarms$water(ComposableExplosion blast, Operation<Void> original) {
        WaterBlast.begin(blast, NtmBlast.level(blast), NtmBlast.x(blast), NtmBlast.y(blast), NtmBlast.z(blast));
        // the blast by the body's parts (BlastParts): a weapon's blast of another damage class than the explosive not
        try {
            BlastParts.begin(!((Object) this instanceof ExplosiveDamage.Processor p) || p.ntmarms$explosive());
            original.call(blast);
        } finally {
            BlastParts.end();
            WaterBlast.end();
        }
    }

    @ModifyExpressionValue(method = "sweep", at = @At(value = "INVOKE",
            target = "Lcom/hbm/explosion/vanillant/standard/MultiPointExplosionEntityProcessor;range(Lcom/hbm/explosion/vanillant/ComposableExplosion;)F"), require = 1)
    private float ntmarms$range(float range) {
        return WaterBlast.size(range);
    }

    @ModifyVariable(method = "sweep", at = @At("STORE"), name = "distance", require = 1)
    private double ntmarms$distance(double distance, @Local(name = "entity") Entity entity) {
        return WaterBlast.distance(distance, entity);
    }

    @ModifyVariable(method = "sweep", at = @At("STORE"), name = "impact", require = 1)
    private double ntmarms$push(double impact, @Local(name = "entity") Entity entity) {
        return WaterBlast.knockback(impact, entity);
    }

    // the damage: the whole mob's (in water as WaterBlast counts it), or its parts' (BlastParts), each with its own
    // distance, visibility and push, the water's changes on them as on the whole mob's
    @WrapOperation(method = "sweep", at = @At(value = "INVOKE",
            target = "Lcom/hbm/explosion/vanillant/standard/MultiPointExplosionEntityProcessor;damage(DFDF)F"), require = 1)
    private float ntmarms$damage(MultiPointExplosionEntityProcessor self, double distance, float exposure, double impact, float range,
            Operation<Float> original, @Local(name = "entity") Entity entity, @Local(argsOnly = true) ComposableExplosion blast,
            @Local(name = "nodes") Vec3[] nodes) {
        float whole = WaterBlast.damage(range, impact, entity, (s, k) -> original.call(self, distance, exposure, k, s));
        return BlastParts.damage(entity, NtmBlast.level(blast), NtmBlast.at(blast), nodes, range, whole, exposure,
                (ds, seen, push) -> WaterBlast.damage(range, push, entity, (s, k) -> original.call(self, ds, (float) seen, k, s)),
                ds -> WaterBlast.distance(ds, entity), k -> WaterBlast.knockback(k, entity));
    }

    // the hurt: the parts' mean multiplier after the armour (HeadDamage)
    @WrapOperation(method = "sweep", at = @At(value = "INVOKE",
            target = "Lcom/hbm/explosion/vanillant/standard/MultiPointExplosionEntityProcessor;attack(Lnet/minecraft/world/entity/Entity;Lcom/hbm/explosion/vanillant/ComposableExplosion;F)V"),
            require = 1)
    private void ntmarms$hurt(MultiPointExplosionEntityProcessor self, Entity entity, ComposableExplosion blast, float amount, Operation<Void> original) {
        float m = BlastParts.multiplier(entity);
        if (m == 1F || !(entity instanceof LivingEntity living)) {
            original.call(self, entity, blast, amount);
            return;
        }
        HeadDamage.attack(living, amount, m, d -> {
            original.call(self, entity, blast, d);
            return true;
        });
    }
}
