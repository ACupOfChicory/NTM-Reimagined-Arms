package acup.gunfeel.ai.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelPart;

/**
 * For the stand and the tests: a split limb's layer piece above the cut drawn on its forearm or shin (LayerSeamsBase
 * counts it), read out of the model's parts as posed.
 */
public final class LayerSeams {
    private LayerSeams() {
    }

    /** the four limbs of a split root ({@link BotModel#split}), each as posed now */
    public static LayerSeamsBase.Count measure(ModelPart root, acup.gunfeel.ModelPoseCapture.Parts cubes, LayerSeamsBase.Alpha alpha) {
        LayerSeamsBase.Count c = new LayerSeamsBase.Count(0, 0);
        for (String limb : new String[] { "right_arm", "left_arm", "right_leg", "left_leg" })
            if (root.hasChild(limb)) c = c.plus(limb(root.getChild(limb), cubes, alpha, limb.endsWith("arm") ? BotModel.ARM_V : BotModel.LEG_V));
        return c;
    }

    static LayerSeamsBase.Count limb(ModelPart limb, acup.gunfeel.ModelPoseCapture.Parts cubes, LayerSeamsBase.Alpha alpha, int texV) {
        ModelPart lower = BotModel.lower(limb);
        if (lower == null) return new LayerSeamsBase.Count(0, 0);
        // the upper half's box, as drawn (grown)
        float[] box = LayerSeamsBase.box();
        for (ModelPart.Cube c : cubes.cubes(limb)) for (ModelPart.Polygon p : c.polygons) for (ModelPart.Vertex v : p.vertices())
            LayerSeamsBase.grow(box, v.x(), v.y(), v.z());
        if (LayerSeamsBase.empty(box)) return new LayerSeamsBase.Count(0, 0);
        PoseStack pose = new PoseStack();
        lower.translateAndRotate(pose);
        List<float[][]> faces = new ArrayList<>();
        for (ModelPart.Cube c : cubes.cubes(lower)) for (ModelPart.Polygon p : c.polygons) {
            ModelPart.Vertex[] q = p.vertices();
            float[][] f = new float[q.length][];
            for (int k = 0; k < q.length; k++) f[k] = new float[] { q[k].x(), q[k].y(), q[k].z(), q[k].u(), q[k].v() };
            faces.add(f);
        }
        return LayerSeamsBase.lower(box, pose.last().pose(), faces.toArray(new float[0][][]), texV, BotModel.HALF, BotModel.TEX_W, BotModel.TEX_H, alpha);
    }
}
