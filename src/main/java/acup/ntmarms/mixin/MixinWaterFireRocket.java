package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.water.WaterImpact;
import net.minecraft.world.phys.HitResult;

// Server: an incendiary or phosphorus rocket going off in water: its blast, no fire; as NTM's spawnFire, not on any
// mob it hits in its first 3 ticks
@Mixin(value = XFactoryRocket.class, remap = false)
public abstract class MixinWaterFireRocket {
    @WrapMethod(method = "spawnFire")
    private static void ntmarms$water(BulletBaseMK4Entity bullet, HitResult hit, boolean phosphorus, int duration, Operation<Void> original) {
        if (WaterImpact.noFire(bullet, hit)) WaterImpact.fireBlast(bullet, hit, true);
        else original.call(bullet, hit, phosphorus, duration);
    }
}
