package acup.ntmarms.mixin.mc;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.GlassAhead;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.neoforged.neoforge.client.ClientHooks;

/**
 * Water and glass drawn for their depth alone (GlassAhead) are no stage of the frame: whoever draws after them would draw
 * twice, and into that depth. The game and Sodium both end a layer here.
 */
@Mixin(ClientHooks.class)
public abstract class MixinLayerStage {
    @Inject(method = "dispatchRenderStage(Lnet/minecraft/client/renderer/RenderType;Lnet/minecraft/client/renderer/LevelRenderer;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;ILnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;)V",
            at = @At("HEAD"), cancellable = true)
    private static void ntmarms$depthAlone(RenderType layer, LevelRenderer renderer, Matrix4f view, Matrix4f projection, int tick, Camera camera,
            Frustum frustum, CallbackInfo ci) {
        if (GlassAhead.drawing()) ci.cancel();
    }
}
