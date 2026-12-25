package acup.gunfeel.mixin;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.client.render.GlyphidAnimationData;

import acup.gunfeel.GpuPoseAccess;
import acup.gunfeel.JointedPose;

// A glyphid's part keeps its number and its joints' angles here, written by NTM straight to the graphics card's memory,
// which is slow to read back; NTM's shader bends the part by them. The hitboxes bend it with NTM's own code for that.
@Pseudo
@Mixin(targets = "com.hbm.client.render.flywheel.GlyphidInstance", remap = false)
public abstract class MixinGlyphidInstance implements JointedPose {
    @Unique private volatile int gunfeel$part;
    @Unique private volatile float gunfeel$first, gunfeel$second, gunfeel$third;

    @Inject(method = "part", at = @At("HEAD"))
    private void gunfeel$part(int part, CallbackInfoReturnable<?> cir) {
        gunfeel$part = part;
        gunfeel$moved();
    }

    @Inject(method = "joints", at = @At("HEAD"))
    private void gunfeel$joints(float first, float second, float third, CallbackInfoReturnable<?> cir) {
        gunfeel$first = first;
        gunfeel$second = second;
        gunfeel$third = third;
        gunfeel$moved();
    }

    // its boxes are kept while nothing of its pose changes (GpuModelHits)
    @Unique
    private void gunfeel$moved() {
        if ((Object) this instanceof GpuPoseAccess pose) pose.gunfeel$touched();
    }

    @Override
    public Matrix4f gunfeel$bent(Matrix4fc own) {
        return GlyphidAnimationData.appendPose(new Matrix4f(own), gunfeel$part, gunfeel$first, gunfeel$second, gunfeel$third);
    }
}
