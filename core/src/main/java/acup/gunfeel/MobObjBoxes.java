package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

/**
 * A mob drawn from an OBJ (NTM's MobObjVisual): its groups' fixed geometry ({@link Part}, read once a visual by the
 * version: on 26.2 MobObjPose.layout) and each frame's boxes from the group matrices the visual worked out.
 */
public final class MobObjBoxes {
    public record Part(String name, float[] bounds, long mesh) {}
    private MobObjBoxes() {}
    public static List<ModelBox> boxes(List<Part> layout, org.joml.Matrix4f[] poses, boolean[] visible, org.joml.Vector3f position) {
        if (layout.size() != poses.length || visible.length != poses.length) return List.of();
        List<ModelBox> out = new ArrayList<>(poses.length);
        for (int i = 0; i < poses.length; i++) if (visible[i]) {
            Part part = layout.get(i);
            ModelBox box = MeshModelPose.box(part.name(), part.bounds(), poses[i], -position.x, -position.y, -position.z);
            if (box != null) out.add(box.withMesh(part.mesh()));
        }
        return List.copyOf(out);
    }
}
