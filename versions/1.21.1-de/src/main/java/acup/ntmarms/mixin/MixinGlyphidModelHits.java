package acup.ntmarms.mixin;

import acup.ntmarms.MeshModelPose;
import acup.ntmarms.ModelBox;
import acup.ntmarms.ModelHitClient;
import acup.ntmarms.NtmMeshHits;
import com.hbm.entity.mob.glyphid.EntityGlyphid;
import java.util.ArrayList;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Берём матрицы уже обновлённых GPU-частей. Анимацию и рендерер повторно не запускаем.
@Pseudo
@Mixin(targets = {"com.hbm.client.render.flywheel.GlyphidVisual", "com.hbm.client.render.flywheel.GlyphidNuclearVisual"}, remap = false)
public abstract class MixinGlyphidModelHits {
    @Shadow(remap = false) @Final private Matrix4f[] poses;
    @Shadow(remap = false) @Final private Vector3f interpolatedPosition;
    @Shadow(remap = false) private boolean shown;

    @Inject(method = "writeFrame", at = @At("RETURN"))
    private void ntmarms$pose(float partial, CallbackInfo ci) {
        if (!shown || !ModelHitClient.enabled() || !acup.ntmarms.compat.Feature.MODEL_HITBOXES.on()) return;
        if(acup.ntmarms.GpuModelHits.available(this)) return;
        var entity = acup.ntmarms.VisualEntity.of(this);
        if (!(entity instanceof EntityGlyphid glyphid)) return;
        var mesh = GlyphidGeometryAccess.ntmarms$mesh();
        int[] ids = GlyphidGeometryAccess.ntmarms$ids(), armor = GlyphidGeometryAccess.ntmarms$armor();
        if (poses.length != ids.length || armor.length != ids.length) return;
        ArrayList<ModelBox> boxes = new ArrayList<>(ids.length);
        for (int i = 0; i < ids.length; i++) {
            if (armor[i] >= 0 && (glyphid.armor() & 1 << armor[i]) == 0) continue;
            var group = mesh.groups[ids[i]];
            ModelBox box = MeshModelPose.box(group.name, group.bounds(), poses[i], -interpolatedPosition.x,
                    -interpolatedPosition.y, -interpolatedPosition.z);
            if (box != null) boxes.add(box);
        }
        NtmMeshHits.offer(glyphid, acup.ntmarms.ModelHits.takenYaw(glyphid, Mth.rotLerp(partial, glyphid.yBodyRotO, glyphid.yBodyRot), partial), boxes,interpolatedPosition);
    }
}
