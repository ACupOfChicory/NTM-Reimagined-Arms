package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.lwjgl.opengl.GL11;

import acup.gunfeel.CameraBurst;
import acup.gunfeel.Config;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.client.renderer.EntityRenderer;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {
    @Inject(method = "renderWorld(FJ)V", at = @At("HEAD"))
    private void gunfeel$start(float partial, long until, CallbackInfo ci) {
        RenderFrame1710.start(partial);
    }

    // Not RenderWorldLastEvent: Angelica ends a shader pack's frame just before it, and what is drawn there lies over
    // the finished picture
    @Inject(method = "renderWorld(FJ)V", at = @At(value = "INVOKE_STRING", args = "ldc=FRenderLast",
            target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V"))
    private void gunfeel$last(float partial, long until, CallbackInfo ci) {
        RenderFrame1710.last();
    }

    // a shot's roll of the view (26.2: ViewportEvent.ComputeCameraAngles)
    @Inject(method = "orientCamera(F)V", at = @At("HEAD"))
    private void gunfeel$roll(float partial, CallbackInfo ci) {
        if (Config.enabled && Feature.RECOIL.on() && CameraBurst.roll != 0F) GL11.glRotatef(CameraBurst.roll, 0F, 0F, 1F);
    }
}
