package acup.ntmarms.mixin;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.client.render.GlyphidAnimationData;

import acup.ntmarms.GpuPoseAccess;
import acup.ntmarms.JointedPose;

// A glyphid's part keeps its number and its joints' angles here, written by NTM straight to the graphics card's memory,
// which is slow to read back; NTM's shader bends the part by them. The hitboxes bend it with NTM's own code for that.
@Pseudo
@Mixin(targets = "com.hbm.client.render.flywheel.GlyphidInstance", remap = false)
public abstract class MixinGlyphidInstance implements JointedPose {
    @Unique private volatile int ntmarms$part;
    @Unique private volatile float ntmarms$first, ntmarms$second, ntmarms$third;

    @Inject(method = "part", at = @At("HEAD"))
    private void ntmarms$part(int part, CallbackInfoReturnable<?> cir) {
        ntmarms$part = part;
        ntmarms$moved();
    }

    @Inject(method = "joints", at = @At("HEAD"))
    private void ntmarms$joints(float first, float second, float third, CallbackInfoReturnable<?> cir) {
        ntmarms$first = first;
        ntmarms$second = second;
        ntmarms$third = third;
        ntmarms$moved();
    }

    // its boxes are kept while nothing of its pose changes (GpuModelHits)
    @Unique
    private void ntmarms$moved() {
        if ((Object) this instanceof GpuPoseAccess pose) pose.ntmarms$touched();
    }

    @Override
    public Matrix4f ntmarms$bent(Matrix4fc own) {
        return GlyphidAnimationData.appendPose(new Matrix4f(own), ntmarms$part, ntmarms$first, ntmarms$second, ntmarms$third);
    }
}
