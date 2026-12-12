package acup.gunfeel.mixins.late;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ExplosiveDamage;
import net.minecraft.util.MovingObjectPosition;

/** A bullet's impact and its own tick, round which its blast is known as its (ExplosiveDamage; 26.2: MixinExplosiveBullet). */
@Mixin(value = EntityBulletBaseMK4.class, remap = false)
public abstract class MixinExplosiveBullet {
    @Unique private boolean gunfeel$impactSent;

    // ordinal 0: the round's onImpact (then onRicochet, onEntityHit). In water b75_inc's small blast, nothing set alight
    // (26.2: WaterImpact.lambda), comes with the water
    @WrapOperation(method = "onImpact",
            at = @At(value = "INVOKE", target = "Ljava/util/function/BiConsumer;accept(Ljava/lang/Object;Ljava/lang/Object;)V", ordinal = 0))
    private void gunfeel$impact(BiConsumer<Object, Object> callback, Object bullet, Object hit, Operation<Void> original) {
        gunfeel$impactSent |= ExplosiveDamage.impact((b, h) -> original.call(callback, b, h), (EntityBulletBaseMK4) bullet, (MovingObjectPosition) hit,
                !gunfeel$impactSent);
    }

    @WrapOperation(method = "onUpdate", remap = true,
            at = @At(value = "INVOKE", remap = false, target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
    private void gunfeel$update(Consumer<Object> callback, Object bullet, Operation<Void> original) {
        ExplosiveDamage.update(b -> original.call(callback, b), (EntityBulletBaseMK4) bullet);
    }
}
