package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BulletServer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

/**
 * Server: NTM's standard ricochet (BulletConfig.LAMBDA_STANDARD_RICOCHET, the first lambda of the class) plays its
 * ricochet sound; off steel ours instead. Not found in another NTM version: NTM's sound stays.
 */
@Mixin(value = BulletConfig.class, remap = false)
public abstract class MixinRicochetSound {
    @WrapOperation(method = "lambda$static$0", require = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;playSoundAtEntity(Lnet/minecraft/entity/Entity;Ljava/lang/String;FF)V"))
    private static void gunfeel$sound(World level, Entity at, String sound, float volume, float pitch, Operation<Void> original,
            EntityBulletBaseMK4 bullet, MovingObjectPosition mop) {
        if (!BulletServer.ricochetSound(level, mop)) original.call(level, at, sound, volume, pitch);
    }
}
