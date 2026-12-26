package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.GunHitClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

// 1.21.1 only (delta's part, step D4): 26.2's sets the camera render state's preventFlinch; 1.21.1's
// GameRenderer.bobHurt (checked with javap against NeoForge 21.1.249) tilts the view after its death roll unless the
// last damage source is NO_FLINCH, and with gunHitTilt = false a marked gun hit counts as one (GunHitClient).
// Client: the view's tilt for a hit the server said was an NTM gun's (GunHitClient)
@Mixin(GameRenderer.class)
public abstract class MixinGunHitTilt {
    @Inject(method = "bobHurt", at = @At("HEAD"))
    private void gunfeel$camera(PoseStack pose, float partial, CallbackInfo ci) {
        GunHitClient.camera(Minecraft.getInstance().getCameraEntity(), partial);
    }

    @ModifyExpressionValue(method = "bobHurt", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;hurtTime:I"))
    private int gunfeel$time(int hurtTime) {
        return GunHitClient.time(hurtTime);
    }

    @ModifyExpressionValue(method = "bobHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getHurtDir()F"))
    private float gunfeel$dir(float hurtDir) {
        return GunHitClient.dir(hurtDir);
    }

    @ModifyExpressionValue(method = "bobHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/DamageSource;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean gunfeel$still(boolean noFlinch) {
        return noFlinch || GunHitClient.still();
    }
}
