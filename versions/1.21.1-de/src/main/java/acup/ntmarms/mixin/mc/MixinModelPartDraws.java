package acup.ntmarms.mixin.mc;

import acup.ntmarms.port.ModelPartNode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 1.21.1 only (delta's part; the old port's): a model's parts as they are drawn, for NtmMeshHits. A part knows the part that
// holds it and by what name (ModelPartNode), and each visible part's cubes are taken where 1.21.1 draws them, with
// the pose they are drawn at: ModelPart.compile, which render() calls once the part is turned and moved, unless the
// part is skipDraw. Nothing is taken outside an entity's frame (NtmMeshHits.part returns at once).
@Mixin(ModelPart.class)
public abstract class MixinModelPartDraws implements ModelPartNode {
    @Unique private ModelPart ntmarms$parent;
    @Unique private String ntmarms$name;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void ntmarms$children(List<ModelPart.Cube> cubes, Map<String, ModelPart> children, CallbackInfo ci) {
        for (var e : children.entrySet()) ((ModelPartNode) (Object) e.getValue()).ntmarms$hold((ModelPart) (Object) this, e.getKey());
    }

    @Inject(method = "compile", at = @At("HEAD"))
    private void ntmarms$drawn(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
        acup.ntmarms.NtmMeshHits.part((ModelPart) (Object) this, pose, consumer);
    }

    @Override public ModelPart ntmarms$parent() { return ntmarms$parent; }
    @Override public String ntmarms$name() { return ntmarms$name; }
    @Override public void ntmarms$hold(ModelPart parent, String name) {
        ntmarms$parent = parent;
        ntmarms$name = name;
    }
}
