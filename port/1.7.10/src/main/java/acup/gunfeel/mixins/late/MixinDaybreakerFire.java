package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.gunfeel.fire.StickyFuel;
import net.minecraft.util.MovingObjectPosition;

// Server: NTM's lingering fire of a bullet put for a hit on a living thing too (NTM's spawnFire only does blocks): the
// Daybreaker hitting a mob leaves its fire at the mob's feet as it does where it hits a block
@Mixin(value = XFactoryFlamer.class, remap = false)
public abstract class MixinDaybreakerFire {
    @Inject(method = "spawnFire", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$onMob(EntityBulletBaseMK4 bullet, MovingObjectPosition hit, float width, float height, int duration, int type, CallbackInfo ci) {
        if (StickyFuel.entityFire(bullet, hit, width, height, duration, type)) ci.cancel();
    }
}
