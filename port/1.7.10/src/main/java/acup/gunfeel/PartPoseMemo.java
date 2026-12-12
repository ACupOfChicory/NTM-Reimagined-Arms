package acup.gunfeel;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/**
 * One unchanging pose a part, shared by all the holes on it (26.2: PartPoseMemo): a hole compares the reference alone, the
 * matrix and the planes are compared once a part.
 */
final class PartPoseMemo<K> implements MeshCache.Memo<K, RenderedMesh.PartPose> {
    private Map<K, RenderedMesh.PartPose> previous = Map.of();

    @Override
    public Map<K, RenderedMesh.PartPose> frame(Map<K, RenderedMesh.PartPose> submitted) {
        boolean unchanged = previous.size() == submitted.size();
        if (unchanged) for (var entry : submitted.entrySet()) if (!same(previous.get(entry.getKey()), entry.getValue())) {
            unchanged = false;
            break;
        }
        if (unchanged) return previous;
        var next = new HashMap<K, RenderedMesh.PartPose>();
        for (var entry : submitted.entrySet()) {
            var pose = entry.getValue();
            var old = previous.get(entry.getKey());
            if (same(old, pose)) next.put(entry.getKey(), old);
            else {
                float[][] planes = pose.planes();
                if (planes != null) {
                    float[][] copy = new float[planes.length][];
                    for (int i = 0; i < planes.length; i++) copy[i] = planes[i].clone();
                    planes = copy;
                }
                next.put(entry.getKey(), new RenderedMesh.PartPose(new Matrix4f(pose.pose()), planes));
            }
        }
        return previous = Map.copyOf(next);
    }

    private static boolean same(RenderedMesh.@Nullable PartPose a, RenderedMesh.PartPose b) {
        return a != null && a.pose().equals(b.pose()) && Arrays.deepEquals(a.planes(), b.planes());
    }
}
