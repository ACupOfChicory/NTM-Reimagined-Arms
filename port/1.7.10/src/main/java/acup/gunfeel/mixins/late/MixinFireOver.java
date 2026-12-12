package acup.gunfeel.mixins.late;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.fire.FireOver;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

// Server: a bullet's lingering fire laid over burning ones (FireOver): NTM's spawnFire lays none where any lingering fire
// is; only those of its own type count here, and those not always
@Mixin(value = XFactoryFlamer.class, remap = false)
public abstract class MixinFireOver {
    @WrapOperation(method = "spawnFire", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;getEntitiesWithinAABB(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;"))
    private static List<?> gunfeel$over(World level, Class<?> type, AxisAlignedBB box, Operation<List<?>> original, EntityBulletBaseMK4 bullet,
            MovingObjectPosition hit, float width, float height, int duration, int fire) {
        List<?> found = original.call(level, type, box);
        return FireOver.blocking(found, FireOver.shell(bullet), hit.hitVec, duration, fire, width);
    }
}
