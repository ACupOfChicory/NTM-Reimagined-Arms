package acup.gunfeel;

import acup.gunfeel.compat.Feature;

/** Client: the game has loaded its resources anew (a language, a resource pack): what was read from the old ones goes. */
final class ResourceReload {
    private ResourceReload() {
    }

    static void loaded() {
        ModelHitClient.clear();
        if (Feature.TRACERS.on()) Tracers.reloaded();
        if (Feature.TRACERS.on() || Feature.MACHINE_MESH.on()) RenderedMesh.reloaded();
        // machines queued or half taken: their triangles hold the old sprites
        if (Feature.MACHINE_MESH.on()) MeshShapes.forget();
        if (Feature.MACHINE_MESH.on()) ModelShapes.forget();
    }
}
