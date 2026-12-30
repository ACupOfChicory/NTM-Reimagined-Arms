package acup.gunfeel.mixin.mc;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.scope.ScopeLens;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The scope's glass (ScopeLens) over the finished picture of the world and the hand, under the GUI and the shock's HUD.
@Mixin(value = GameRenderer.class, priority = 900)
public abstract class MixinScopeLens {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    private void gunfeel$scope(DeltaTracker delta, boolean advance, CallbackInfo ci) {
        if (Feature.SCOPES.on()) ScopeLens.beforeGui();
    }
}
