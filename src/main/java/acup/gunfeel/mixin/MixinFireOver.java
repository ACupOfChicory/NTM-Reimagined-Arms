package acup.gunfeel.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.fire.FireOver;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

// Server: a bullet's lingering fire laid over burning ones (FireOver): NTM's spawnFire lays none where any lingering fire
// is; only those of its own type count here, and those not always
@Mixin(value = XFactoryFlamer.class, remap = false)
public abstract class MixinFireOver {
    @SuppressWarnings("unchecked")
    @WrapOperation(method = "spawnFire", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private static List<?> gunfeel$over(Level level, Class<?> type, AABB box, Operation<List<?>> original, BulletBaseMK4Entity bullet, HitResult hit,
            float width, float height, int duration, int fire) {
        List<?> found = original.call(level, type, box);
        return FireOver.blocking((List<FireLingeringEntity>) found, box, FireOver.shell(bullet), hit.getLocation(), duration, fire, width);
    }
}
