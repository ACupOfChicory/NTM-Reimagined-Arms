package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import acup.gunfeel.RowReader;
import net.minecraft.world.phys.HitResult;

@Mixin(value = BulletBaseMK4Entity.class, remap = false, priority = 900)
public abstract class MixinRowImpact {
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$group(HitResult hit, CallbackInfo ci) {
        if (hit != null) RowReader.landed((BulletBaseMK4Entity) (Object) this, hit);
    }
}
