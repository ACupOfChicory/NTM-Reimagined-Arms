package acup.ntmarms.mixin.mc;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.CoverDepths;
import acup.ntmarms.FrameCover;
import acup.ntmarms.NtmClouds;
import acup.ntmarms.RenderPort1211;
import acup.ntmarms.fire.VoxelFire;
import acup.ntmarms.smoke.client.SmokeSlices;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;

/**
 * The fire's cubes right before the translucent terrain, where 26.2 has AfterTranslucentFeatures. The cubes write their
 * depth, so all that is not translucent must be there already, or it is cut out behind the fire: after AFTER_BLOCK_ENTITIES
 * 1.21.1 still draws banners, shields, glints, Flywheel's instances and the solid particles, and
 * the smoke copies the opaque depth. No stage event lies between those and the translucent terrain. The render
 * port's queue (the tracers, which write no depth) comes right before the fire. NTM's clouds wait for all that is
 * translucent in the world and come right before the particles, but not in a frame with fire (NtmClouds).
 */
@Mixin(LevelRenderer.class)
public abstract class MixinFireStage {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void ntmarms$begin(CallbackInfo ci) {
        // (the cubes of the frame before: this one's are not known until they are drawn)
        NtmClouds.begin(VoxelFire.cubesLast > 0);
        CoverDepths.begin();
        // (a frame broken off half way)
        FrameCover.end();
    }

    // both ways of drawing it (with the transparency chain and without) begin so
    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=translucent"))
    private void ntmarms$fire(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f view,
            Matrix4f projection, CallbackInfo ci) {
        RenderPort1211.beforeFire();
        VoxelFire.afterFeatures(camera.getPosition(), view);
        NtmClouds.beforeWater(VoxelFire.cubesLast > 0);
        SmokeSlices.beforeWater(camera.getPosition());
    }

    // again both ways; under the transparency chain nothing waits. Not later: many of NTM's particles write no depth, and
    // those before the clouds would be under them
    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=particles"))
    private void ntmarms$cloudsLate(CallbackInfo ci) {
        NtmClouds.afterWater();
        FrameCover.finish();
    }
}
