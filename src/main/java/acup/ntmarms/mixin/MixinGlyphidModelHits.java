package acup.ntmarms.mixin;

import java.util.ArrayList;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.render.GlyphidAnimationData;
import com.hbm.entity.mob.glyphid.GlyphidEntity;
import com.hbm.main.ResourceManager;

import acup.ntmarms.MeshModelPose;
import acup.ntmarms.ModelBox;
import acup.ntmarms.ModelHitClient;
import acup.ntmarms.NtmMeshHits;
import net.minecraft.util.Mth;

// Где модели на видеокарте не читаются (GpuModelHits), берём позы уже посчитанных частей. Анимацию и рендерер повторно
// не запускаем. Ядерный глифид — тот же класс, его заряд идёт последней частью.
@Pseudo
@Mixin(targets = "com.hbm.client.render.flywheel.GlyphidVisual", remap = false)
public abstract class MixinGlyphidModelHits {
    @Shadow @Final private boolean[] baseVisible;
    @Shadow @Final private float[] consumed;
    @Shadow @Final private Matrix4f root;
    @Shadow @Final private Vector3f position;

    @Inject(method = "refresh", at = @At("RETURN"))
    private void ntmarms$pose(float partial, CallbackInfo ci) {
        if (!ModelHitClient.enabled() || !acup.ntmarms.compat.Feature.MODEL_HITBOXES.on()) return;
        if (acup.ntmarms.GpuModelHits.available(this)) return;
        if (!(acup.ntmarms.VisualEntity.of(this) instanceof GlyphidEntity glyphid)) return;
        ArrayList<ModelBox> boxes = new ArrayList<>(baseVisible.length);
        for (int part = 0; part < baseVisible.length; part++) {
            if (!baseVisible[part]) continue; // armor that fell off
            var mesh = part == GlyphidAnimationData.PAYLOAD_PART ? ResourceManager.projectiles : ResourceManager.glyphid;
            var group = mesh.groups[mesh.partId(GlyphidAnimationData.group(part))];
            Matrix4f pose = GlyphidAnimationData.appendPose(new Matrix4f(root), part, consumed[part * 3], consumed[part * 3 + 1], consumed[part * 3 + 2]);
            ModelBox box = MeshModelPose.box(group.name, group.bounds(), pose, -position.x, -position.y, -position.z);
            if (box != null) boxes.add(box);
        }
        NtmMeshHits.offer(glyphid, acup.ntmarms.ModelHits.takenYaw(glyphid, Mth.rotLerp(partial, glyphid.yBodyRotO, glyphid.yBodyRot), partial), boxes, position);
    }
}
