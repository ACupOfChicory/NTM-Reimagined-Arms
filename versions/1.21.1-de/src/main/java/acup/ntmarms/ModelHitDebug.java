package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

// 1.21.1 only (delta's part, step D3; the old port's hooks, main's outline): F3+B with the model hitboxes. 26.2 swaps
// the gizmos EntityHitboxDebugRenderer.showHitboxes makes; 1.21.1 draws F3+B in EntityRenderDispatcher.renderHitbox
// while the entity is drawn, and MixinModelHitboxDebug asks here (defer): a living entity's box and eye strip give way
// to its outline, and a multipart entity's part boxes (1.21.1 draws them in the owner's renderHitbox) when the owner
// has a pose. The outline is drawn at the level's end (render, after ModelHitClient.finishFrame) with this frame's
// pose, as 26.2's: the same targets, contours (ModelContours.split, outlines), head zones (HeadDebug) and checks; one
// with no pose is drawn as the plain box, in white. renderHitbox outside the level (an inventory's preview) keeps its
// box: the targets are taken from AFTER_SKY (beginLevel) to the level's end. 26.2's other mods' boxes in the same call
// (MixinLegacyHitboxGizmos, replaceLegacyBox) have nothing to match on 1.21.1, which has no gizmos.
public final class ModelHitDebug {
    private record Target(Entity entity, AABB fallback) {}
    private static final List<Target> TARGETS = new ArrayList<>();
    private static boolean level;

    private ModelHitDebug() {}

    // a new level: what renderHitbox left and no frame drew
    public static void beginFrame() { TARGETS.clear(); level = false; ModelDebugRender.clear(); }

    // RenderLevelStageEvent AFTER_SKY: the level's entities come next
    public static void beginLevel() { TARGETS.clear(); level = true; }

    // renderHitbox HEAD: true, the outline is drawn at the level's end and the box and eye strip are not. fallback: the
    // box as renderHitbox draws it, in the world
    public static boolean defer(Entity entity, AABB fallback) {
        if (!level || !(entity instanceof LivingEntity) || !ModelHitClient.enabled()
                || !acup.ntmarms.compat.Feature.MODEL_HITBOXES.on()) return false;
        TARGETS.add(new Target(entity, fallback));
        return true;
    }

    // renderHitbox's part boxes of a multipart entity: left out where the owner's outline has its pose
    public static boolean parts(Entity owner) {
        return level && ModelHitClient.enabled() && ModelHits.hasPose(owner) && targeted(owner);
    }

    // F3+B for an entity Flywheel draws itself: it cancels the entity's LevelRenderer.renderEntity, and with it the
    // game's F3+B, drawn inside. Drawn here where EntityRenderDispatcher.render would, by the game's own renderHitbox, so
    // the outline or the plain box come as for any other entity; only with the model hitboxes on (DE stays as it is)
    public static void skipped(Entity entity, double camX, double camY, double camZ, float partial,
            com.mojang.blaze3d.vertex.PoseStack stack, net.minecraft.client.renderer.MultiBufferSource buffers) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!mc.getEntityRenderDispatcher().shouldRenderHitBoxes() || entity.isInvisible() || mc.showOnlyReducedInfo()) return;
        if (!ModelHitClient.enabled() || !acup.ntmarms.compat.Feature.MODEL_HITBOXES.on()) return;
        if (!dev.engine_room.flywheel.api.visualization.VisualizationManager.supportsVisualization(entity.level())
                || !dev.engine_room.flywheel.lib.visualization.VisualizationHelper.skipVanillaRender(entity)) return;
        stack.pushPose();
        stack.translate(net.minecraft.util.Mth.lerp(partial, entity.xOld, entity.getX()) - camX,
                net.minecraft.util.Mth.lerp(partial, entity.yOld, entity.getY()) - camY,
                net.minecraft.util.Mth.lerp(partial, entity.zOld, entity.getZ()) - camZ);
        acup.ntmarms.mixin.mc.EntityRenderDispatcherAccess.ntmarms$renderHitbox(stack,
                buffers.getBuffer(net.minecraft.client.renderer.RenderType.lines()), entity, partial, 1F, 1F, 1F);
        stack.popPose();
    }

    private static boolean targeted(Entity entity) {
        for (var target : TARGETS) if (target.entity() == entity) return true;
        return false;
    }

    public static void captureTerrain() { ModelDebugRender.captureTerrain(!TARGETS.isEmpty()); }

    // RenderLevelStageEvent AFTER_LEVEL, after ModelHitClient.finishFrame: the level's model-view matrix is off the
    // stack by now
    public static void render(org.joml.Matrix4fc view) {
        level = false;
        if (TARGETS.isEmpty()) return;
        var stack = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        stack.pushMatrix(); stack.set(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        net.minecraft.client.renderer.FogRenderer.setupNoFog();
        try { render(); }
        finally {
            TARGETS.clear();
            stack.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
    }

    // main's ModelHitDebug.render
    private static void render() {
        List<ModelDebugRender.Shape> shapes = new ArrayList<>();
        int id = 0;
        List<List<ModelBox>> all = new ArrayList<>(TARGETS.size());
        var customs = new boolean[TARGETS.size()];
        List<Object> owners = new ArrayList<>(TARGETS.size());
        for (int i = 0; i < customs.length; i++) {
            var target = TARGETS.get(i);
            var boxes = ModelHits.worldBoxes(target.entity());
            if (Wiring.checks().headLabels()) boxes = Wiring.checks().headLabelBoxes(target.entity(), boxes);
            customs[i] = !boxes.isEmpty();
            Wiring.checks().mobHitboxDrawn(target.entity(), customs[i]);
            if (!customs[i]) {
                var b = target.fallback();
                boxes = List.of(new ModelBox("fallback", b.minX, b.minY, b.minZ, b.getXsize(), 0, 0, 0, b.getYsize(), 0, 0, 0, b.getZsize()));
            }
            all.add(boxes); owners.add(target.entity());
        }
        // every outline of the frame in one call; NTM's groups (armor, its OBJ models) each an outline in a frame of its
        // own, the rest (cubes, Flywheel's meshes) one outline (ModelContours.split)
        List<ModelContours.Outline> outlines = null;
        int[] cubes = new int[customs.length], groups = new int[customs.length + 1];
        if (!MobBenchMetrics.LEGACY) {
            long contour = MobBenchMetrics.start();
            List<List<ModelBox>> lists = new ArrayList<>(customs.length * 2);
            List<Object> listOwners = new ArrayList<>(customs.length * 2);
            List<List<ModelBox>> parts = new ArrayList<>();
            for (int i = 0; i < customs.length; i++) {
                var split = ModelContours.split(all.get(i));
                cubes[i] = split.together().isEmpty() ? -1 : lists.size();
                if (cubes[i] >= 0) { lists.add(split.together()); listOwners.add(owners.get(i)); }
                groups[i] = parts.size(); parts.addAll(split.groups());
            }
            groups[customs.length] = parts.size();
            int first = lists.size();
            lists.addAll(parts); for (int g = 0; g < parts.size(); g++) listOwners.add(null);
            outlines = ModelContours.outlines(lists, listOwners);
            for (int i = 0; i <= customs.length; i++) groups[i] += first;
            MobBenchMetrics.add(MobBenchMetrics.CONTOUR, contour);
            if (ContourAge.ENABLED)
                for (int i = 0; i < customs.length; i++) if (customs[i] && cubes[i] >= 0) ContourAge.check(TARGETS.get(i).entity(), lists.get(cubes[i]), outlines.get(cubes[i]));
        }
        for (int i = 0; i < customs.length; i++) {
            var target = TARGETS.get(i); var boxes = all.get(i);
            if (MobBenchMetrics.LEGACY) {
                long contour = MobBenchMetrics.start();
                shapes.add(new ModelDebugRender.Shape(++id, customs[i], boxes, ModelContours.edges(boxes)));
                MobBenchMetrics.add(MobBenchMetrics.CONTOUR, contour);
            } else {
                shapes.add(new ModelDebugRender.Shape(++id, customs[i], boxes, List.of(), cubes[i] < 0 ? null : outlines.get(cubes[i])));
                for (int g = groups[i]; g < groups[i + 1]; g++) shapes.add(new ModelDebugRender.Shape(id, customs[i], List.of(), List.of(), outlines.get(g)));
            }
            if (Wiring.checks().headLabels()) Wiring.checks().headLabelOverlay(shapes, id, target.entity());
            else HeadDebug.add(shapes, id, target.entity());
        }
        if (MobBenchMetrics.ENABLED) MobBenchMetrics.shapes += shapes.size();
        long draw = MobBenchMetrics.start();
        ModelDebugRender.draw(shapes);
        MobBenchMetrics.add(MobBenchMetrics.DRAW, draw);
        ModelDebugRender.probe(); Wiring.checks().mobContourShot();
    }
}
