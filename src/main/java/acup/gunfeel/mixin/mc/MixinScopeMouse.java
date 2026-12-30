package acup.gunfeel.mixin.mc;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.scope.ScopeCamera;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The mouse turns slower through a scope (ScopeCamera).
@Mixin(MouseHandler.class)
public abstract class MixinScopeMouse {
    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void gunfeel$scope(LocalPlayer player, double yaw, double pitch, Operation<Void> original) {
        double k = Feature.SCOPES.on() ? ScopeCamera.mouse() : 1D;
        original.call(player, yaw * k, pitch * k);
    }
}
