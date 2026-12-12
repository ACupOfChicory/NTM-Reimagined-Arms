package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.RadialMenu;
import acup.gunfeel.compat.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.util.MouseHelper;

// While the radial ammo menu is open the mouse moves its pointer, not the camera
@Mixin(EntityRenderer.class)
public abstract class MixinMouseTurn {
    @Inject(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/MouseHelper;mouseXYChange()V",
            shift = At.Shift.AFTER))
    private void gunfeel$radial(float partial, CallbackInfo ci) {
        if (!Feature.AMMO_CHOICE.on() || !RadialMenu.isOpen()) return;
        // (LWJGL 2: up is positive)
        MouseHelper mouse = Minecraft.getMinecraft().mouseHelper;
        RadialMenu.move(mouse.deltaX, -mouse.deltaY);
        mouse.deltaX = 0;
        mouse.deltaY = 0;
    }
}
