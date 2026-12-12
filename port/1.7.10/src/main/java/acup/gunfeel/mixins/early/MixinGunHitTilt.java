package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.GunHitClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;

/** A gun's hit does not tilt the view (GunHitClient): to the game's tilt the player is not hurt. A dead one still falls. */
@Mixin(EntityRenderer.class)
public abstract class MixinGunHitTilt {
    @ModifyExpressionValue(method = "hurtCameraEffect(F)V", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/EntityLivingBase;hurtTime:I"))
    private int gunfeel$still(int hurtTime) {
        return GunHitClient.still(Minecraft.getMinecraft().renderViewEntity) ? -1 : hurtTime;
    }
}
