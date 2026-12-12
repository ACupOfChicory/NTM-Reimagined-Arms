package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.render.entity.projectile.RenderBulletMK4;

import acup.gunfeel.Tracers;
import net.minecraft.entity.Entity;

/** NTM's wide ribbon is not drawn for bullets whose thin tracer Tracers draws. */
@Mixin(value = RenderBulletMK4.class, remap = false)
public abstract class MixinRenderBulletMK4 {
    @Inject(method = "doRender(Lnet/minecraft/entity/Entity;DDDFF)V", at = @At("HEAD"), cancellable = true, remap = true)
    private void gunfeel$hide(Entity entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        if (entity instanceof EntityBulletBaseMK4 bullet && Tracers.replaces(bullet.getBulletConfig())) ci.cancel();
    }
}
