package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import acup.ntmarms.RowReader;
import net.minecraft.world.phys.HitResult;

@Mixin(value = BulletBaseMK4Entity.class, remap = false, priority = 900)
public abstract class MixinRowImpact {
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void ntmarms$group(HitResult hit, CallbackInfo ci) {
        if (hit != null) RowReader.landed((BulletBaseMK4Entity) (Object) this, hit);
    }
}
