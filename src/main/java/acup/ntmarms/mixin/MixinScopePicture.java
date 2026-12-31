package acup.ntmarms.mixin;

import acup.ntmarms.scope.ScopeGlass;
import com.hbm.client.ClientRegistry;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// NTM's picture of a scope over the whole screen: not for ScopeGlass's guns.
@Mixin(value = ClientRegistry.class, remap = false)
public abstract class MixinScopePicture {
    @Inject(method = "renderGunScope", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$glass(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && ScopeGlass.on(player.getMainHandItem())) ci.cancel();
    }
}
