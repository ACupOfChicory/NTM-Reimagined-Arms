package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.ProneCamera;
import net.minecraft.client.renderer.EntityRenderer;

// Client: the camera at a lying entity's eyes. 1.7.10 puts it at posY whatever the eye height is, lower only by yOffset
// (over 1.62), so that is what it is told here (ProneCamera).
@Mixin(EntityRenderer.class)
public abstract class MixinProneCamera {
    @ModifyExpressionValue(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/EntityLivingBase;yOffset:F", ordinal = 0))
    private float gunfeel$eyes(float yOffset, float partial) {
        return yOffset + ProneCamera.down(partial);
    }
}
