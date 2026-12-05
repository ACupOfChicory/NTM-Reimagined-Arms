package acup.gunfeel;

import java.util.HashMap;

/** Runs the shared K5 contract against the frozen 26.2 oracle. */
public final class HoleMakingTest extends HoleMakingContract {
    @Override protected Object oldGeometry(int op, BakedQuad q, org.joml.Vector3d point, int[] axes, double u, double v) {
        return switch (op) {
            case 0 -> OldTracersHoles.normalOf(q);
            case 1 -> OldTracersHoles.onQuad(q, point, 0, 0, 0);
            case 2 -> OldTracersHoles.sample(q, axes, u, v);
            case 3 -> OldTracersHoles.outline(q, new int[]{1, -1, 0});
            case 4 -> OldTracersHoles.shows(scene.level, scene.pos, new HashMap<>(java.util.Map.of(scene.pos, java.util.List.of(q))),
                    switch (3 - axes[0] - axes[1]) { case 0 -> Direction.EAST; case 1 -> Direction.UP; default -> Direction.SOUTH; }, axes, u, v);
            default -> throw new AssertionError(op);
        };
    }
    @Override protected Object oldRun(int op, Scene scene) {
        OldTracersHoles.reset();
        Object result = switch (op) {
            case 0 -> { OldTracersHoles.makeHole(scene.level, scene.hit, scene.config, scene.dir); yield null; }
            case 1 -> { OldTracersHoles.meshHole(scene.level, scene.hit, scene.config, scene.dir); yield null; }
            case 2 -> OldTracersHoles.drawnHole(scene.level, scene.hit, scene.config, scene.dir);
            case 3 -> OldTracersHoles.faceRect(scene.level, scene.pos, scene.hit.getDirection());
            case 4 -> OldTracersHoles.mask(scene.level, scene.hit, .2F, new double[]{0, 1, 0, 1});
            case 5 -> OldTracersHoles.alongRay(scene.level, scene.hit, scene.dir, new HashMap<>());
            case 6 -> OldTracersHoles.throughMachine(scene.level, scene.hit.getLocation(), scene.dir, scene.state);
            case 7 -> {
                if (scene.debug) {
                    java.util.List<RenderedMesh.Tri> tris = new java.util.ArrayList<>(scene.renderer); tris.addAll(scene.models);
                    java.util.Set<RenderedMesh.Tri> plain = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()); plain.addAll(scene.models);
                    org.joml.Vector3d d = new org.joml.Vector3d(scene.dir.x, scene.dir.y, scene.dir.z);
                    org.joml.Vector3d o = new org.joml.Vector3d(scene.hit.getLocation().x, scene.hit.getLocation().y, scene.hit.getLocation().z).sub(d);
                    OldTracersHoles.debugCandidates(tris, plain, o, d, 2, scene.state.shape, scene.pos, !scene.renderer.isEmpty(), scene.reaches,
                            tris.isEmpty() ? null : tris.get(0), 1);
                }
                yield null;
            }
            default -> throw new AssertionError(op);
        };
        scene.metWindow = OldTracersHoles.metWindow;
        return result;
    }
}
