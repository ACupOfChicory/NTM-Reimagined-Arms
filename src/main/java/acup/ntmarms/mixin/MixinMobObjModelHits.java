package acup.ntmarms.mixin;

import acup.ntmarms.MobObjPose;
import acup.ntmarms.ModelHitClient;
import acup.ntmarms.ModelHitLog;
import acup.ntmarms.NtmMeshHits;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.hbm.client.render.flywheel.MobObjVisual", remap = false)
public abstract class MixinMobObjModelHits {
    @Shadow @Final private Matrix4f[] lastPoses;
    @Shadow @Final private boolean[] visible;
    @Shadow @Final private Vector3f interpolatedPosition;
    @Unique private List<acup.ntmarms.MobObjBoxes.Part> ntmarms$layout;
    @Unique private boolean ntmarms$failed;

    @Inject(method = "writeFrame", at = @At("RETURN"))
    private void ntmarms$pose(float partial, CallbackInfo ci) {
        if (ntmarms$failed || !ModelHitClient.enabled() || !acup.ntmarms.compat.Feature.MODEL_HITBOXES.on()) return;
        if(acup.ntmarms.GpuModelHits.available(this)) return;
        var target = acup.ntmarms.VisualEntity.of(this);
        if (!(target instanceof LivingEntity living)) return;
        try {
            if (ntmarms$layout == null) {
                ntmarms$layout = MobObjPose.layout(this);
                ModelHitLog.event("client", "obj_layout", living, () -> "parts=" + ntmarms$layout.size());
            }
            var boxes = acup.ntmarms.MobObjBoxes.boxes(ntmarms$layout, lastPoses, visible, interpolatedPosition);
            if (boxes.isEmpty()) return;
            NtmMeshHits.offer(living, acup.ntmarms.ModelHits.takenYaw(living, Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot), partial), boxes,interpolatedPosition);
            ModelHitLog.event("client", "obj_pose", living, () -> "cubes=" + boxes.size());
        } catch (RuntimeException ex) {
            ntmarms$failed = true;
            ModelHitLog.event("client", "obj_failed", living, () -> ex.toString());
        }
    }
}
