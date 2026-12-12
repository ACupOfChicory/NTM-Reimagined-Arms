package acup.gunfeel;

import java.util.List;

import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.S_GroupObject;

import net.minecraftforge.client.model.obj.GroupObject;
import net.minecraftforge.client.model.obj.WavefrontObject;

/**
 * The OBJ parts a mob is drawn with, NTM's loaders and Forge's: taken where they are drawn, while the mob's model or
 * its armour is (26.2's NtmMeshHits takes them from the frame's submits; what it makes of the layers is
 * ModelPoseCapture's here).
 */
public final class NtmMeshHits {
    /** which of the groups: all, those named, all but those named */
    public static final int ALL = 0, ONLY = 1, EXCEPT = 2;

    private NtmMeshHits() {
    }

    public static void drawn(Object model, int which, String... names) {
        if (!ModelPoseCapture.taking) return;
        long from = System.nanoTime();
        try {
            ModelPoseCapture.mesh();
            if (Arms.source(model) instanceof HFRWavefrontObject ntm) {
                List<S_GroupObject> groups = ntm.groupObjects;
                for (int i = 0; i < groups.size(); i++) {
                    S_GroupObject g = groups.get(i);
                    if (takes(which, g.name, names)) ModelPoseCapture.group(g, g.name);
                }
            } else if (model instanceof WavefrontObject forge) {
                List<GroupObject> groups = forge.groupObjects;
                for (int i = 0; i < groups.size(); i++) {
                    GroupObject g = groups.get(i);
                    if (takes(which, g.name, names)) ModelPoseCapture.group(g, g.name);
                }
            }
        } catch (RuntimeException ex) {
            ModelPoseCapture.failed(ex);
        }
        ModelPoseCapture.spent(from);
    }

    static boolean takes(int which, String group, String... names) {
        if (which == ALL) return true;
        for (String n : names) if (group.equalsIgnoreCase(n)) return which == ONLY;
        return which == EXCEPT;
    }
}
