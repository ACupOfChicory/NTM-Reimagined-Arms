package acup.ntmarms.mixin.mc;

import acup.ntmarms.compat.Feature;
import acup.ntmarms.scope.ScopeCamera;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The world's field of view through a scope (ScopeCamera), worked out once a frame; the hand has its own.
@Mixin(Camera.class)
public abstract class MixinScopeCamera {
    @ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
    private float ntmarms$scope(float fov) {
        var player = Minecraft.getInstance().player;
        return Feature.SCOPES.on() && player != null && Minecraft.getInstance().getCameraEntity() == player ? ScopeCamera.fov(fov) : fov;
    }
}
