package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;

/**
 * F3+B over the model hitboxes (26.2's ModelHitDebug): the game says which entities it would box
 * (RenderManager.renderDebugBoundingBox); a mob's box gives way to the outline of the pose the hits are tested on, put
 * over the finished world at the frame's end.
 */
public final class ModelHitDebug {
    private record Target(Entity entity, AxisAlignedBB fallback) {
    }

    private static final List<Target> TARGETS = new ArrayList<>();

    private ModelHitDebug() {
    }

    static void clear() {
        TARGETS.clear();
        ModelDebugRender.clear();
    }

    /** the entities are about to be drawn: the solid world's depth, which the outlines are hidden behind */
    public static void terrain() {
        TARGETS.clear();
        if (RenderManager.debugBoundingBox && ModelHitClient.enabled()) ModelDebugRender.captureTerrain();
    }

    /** the game is about to box this entity, at x, y, z off the viewer; true: the mod draws it, not the game */
    public static boolean defer(Entity entity, double x, double y, double z) {
        if (!ModelPoseCapture.world()) return false;
        Entity parent = ModelPartEntities.parent(entity);
        if (parent != null) return ModelHits.hasPose(parent);
        if (!(entity instanceof EntityLivingBase)) return false;
        AxisAlignedBB box = entity.boundingBox.getOffsetBoundingBox(RenderManager.renderPosX + x - entity.posX, RenderManager.renderPosY + y - entity.posY,
                RenderManager.renderPosZ + z - entity.posZ);
        TARGETS.add(new Target(entity, box));
        return true;
    }

    static void render() {
        if (TARGETS.isEmpty()) return;
        int n = TARGETS.size();
        List<List<ModelBox>> all = new ArrayList<>(n);
        boolean[] posed = new boolean[n];
        for (int i = 0; i < n; i++) {
            Target target = TARGETS.get(i);
            List<ModelBox> boxes = ModelHits.worldBoxes(target.entity());
            posed[i] = !boxes.isEmpty();
            if (!posed[i]) {
                var b = target.fallback();
                boxes = List.of(new ModelBox("fallback", b.minX, b.minY, b.minZ, b.maxX - b.minX, 0, 0, 0, b.maxY - b.minY, 0, 0, 0, b.maxZ - b.minZ));
            }
            all.add(boxes);
        }
        // All the frame's outlines in one call: those not made yet are made side by side, those of a mob shown already
        // in the background. NTM's groups (its armour, its OBJ models) have each its own outline in its own box: a pose
        // only moves it; the rest, the cubes, are one outline together.
        List<List<ModelBox>> lists = new ArrayList<>(n * 2), parts = new ArrayList<>();
        List<Object> owners = new ArrayList<>(n * 2);
        int[] cubes = new int[n], groups = new int[n + 1];
        for (int i = 0; i < n; i++) {
            var split = ModelContours.split(all.get(i));
            cubes[i] = split.together().isEmpty() ? -1 : lists.size();
            if (cubes[i] >= 0) {
                lists.add(split.together());
                owners.add(TARGETS.get(i).entity());
            }
            groups[i] = parts.size();
            parts.addAll(split.groups());
        }
        groups[n] = parts.size();
        int first = lists.size();
        lists.addAll(parts);
        // a group's shape does not change: no owner, no earlier outline to show meanwhile
        for (int g = 0; g < parts.size(); g++) owners.add(null);
        var outlines = ModelContours.outlines(lists, owners);
        List<ModelDebugRender.Shape> shapes = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int id = i + 1;
            float[] colour = posed[i] ? ModelDebugRender.POSE : ModelDebugRender.PLAIN;
            shapes.add(new ModelDebugRender.Shape(id, all.get(i), cubes[i] < 0 ? null : outlines.get(cubes[i]), colour));
            // the mask has all the mob's parts from its first shape: of the groups only the lines
            for (int g = groups[i]; g < groups[i + 1]; g++) shapes.add(new ModelDebugRender.Shape(id, List.of(), outlines.get(first + g), colour));
            HeadDebug.add(shapes, id, TARGETS.get(i).entity());
        }
        TARGETS.clear();
        ModelDebugRender.draw(shapes);
    }
}
