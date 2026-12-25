package acup.gunfeel.mixin.mc;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.CoverDepths;
import acup.gunfeel.FrameCover;
import acup.gunfeel.NtmClouds;
import acup.gunfeel.RenderPort1211;
import acup.gunfeel.fire.FireDraw;
import acup.gunfeel.fire.VoxelFire;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;

/**
 * The fire's cubes right before the translucent terrain, where 26.2 has AfterTranslucentFeatures. The cubes write their
 * depth, so all that is not translucent must be there already, or it is cut out behind the fire: after AFTER_BLOCK_ENTITIES
 * 1.21.1 still draws banners, shields, glints, Flywheel's instances and the solid particles, and
 * the smoke copies the opaque depth. That is where the fire is moved on; its cubes themselves wait for all that is
 * translucent in the world and come right before the particles (FireDraw.defer), except where they cannot. No stage event lies between those and the translucent terrain. The render
 * port's queue (the tracers, which write no depth) comes right before the fire. NTM's clouds wait as the cubes do and come right before these (NtmClouds).
 */
@Mixin(LevelRenderer.class)
public abstract class MixinFireStage {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void gunfeel$begin(CallbackInfo ci) {
        NtmClouds.begin();
        CoverDepths.begin();
        FireDraw.begin();
        // (a frame broken off half way)
        FrameCover.end();
    }

    // both ways of drawing it (with the transparency chain and without) begin so
    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=translucent"))
    private void gunfeel$fire(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f view,
            Matrix4f projection, CallbackInfo ci) {
        RenderPort1211.beforeFire();
        VoxelFire.afterFeatures(camera.getPosition(), view);
        NtmClouds.beforeWater();
    }

    // again both ways; under the transparency chain nothing waits. Not later: many of NTM's particles write no depth, and
    // those before the fire would be under it
    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=particles"))
    private void gunfeel$fireLate(CallbackInfo ci) {
        NtmClouds.afterWater();
        VoxelFire.late();
        NtmClouds.afterFire();
        FrameCover.finish();
    }
}
