package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.gl54.Gl54Grenade;
import acup.ntmarms.water.WaterImpact;
import net.minecraft.world.phys.HitResult;

// Server: NTM's impact of a bullet, marked for the blasts it sets off (WaterImpact.impact, WaterBlast). What water changes
// in it (b75_inc's small blast, no setting alight) is in its onImpact lambda: MixinExplosiveBullet, WaterImpact.lambda
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinWaterImpact {
    @WrapMethod(method = "onImpact")
    private void ntmarms$water(HitResult hit, Operation<Void> original) {
        // a GL-54 grenade's range fuse before the wall or the creature behind it
        if (Gl54Grenade.burstBefore((BulletBaseMK4Entity) (Object) this, hit)) return;
        WaterImpact.impact((BulletBaseMK4Entity) (Object) this, hit, () -> original.call(hit));
    }
}
