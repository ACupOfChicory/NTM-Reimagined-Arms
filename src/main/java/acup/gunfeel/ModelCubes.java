package acup.gunfeel;

import net.minecraft.client.model.geom.ModelPart;

/** A game's cube into core's ModelCubeGeometry: its vertices and their UVs read once. */
final class ModelCubes {
    private ModelCubes() {}

    //? if >=26 {
    static ModelCubeGeometry bake(ModelPart.Cube cube, MaskAlpha mask) {
        float[] bounds = ModelCubeGeometry.none();
        for (var face : cube.polygons) for (var v : face.vertices()) ModelCubeGeometry.grow(bounds, v.x(), v.y(), v.z());
        if (mask == null || !ModelCubeGeometry.surfaced(bounds)) return ModelCubeGeometry.plain(bounds);
        float[] f = new float[cube.polygons.length * ModelCubeGeometry.CORNERS];
        int at = 0;
        for (var face : cube.polygons) {
            var v = face.vertices();
            at = put(f, at, v[0]);
            at = put(f, at, v[1]);
            at = put(f, at, v[3]);
        }
        return ModelCubeGeometry.bake(bounds, f, mask);
    }

    private static int put(float[] f, int at, ModelPart.Vertex v) {
        f[at] = v.x();
        f[at + 1] = v.y();
        f[at + 2] = v.z();
        f[at + 3] = v.u();
        f[at + 4] = v.v();
        return at + 5;
    }
    //?} else {
    /*// 1.21.1: the cube's faces are private there (port/CubeFaces reads them once a cube)
    static ModelCubeGeometry bake(ModelPart.Cube cube, MaskAlpha mask) {
        float[] bounds = ModelCubeGeometry.none();
        for (var face : acup.gunfeel.port.CubeFaces.of(cube)) for (var v : face.vertices()) ModelCubeGeometry.grow(bounds, v.x(), v.y(), v.z());
        if (mask == null || !ModelCubeGeometry.surfaced(bounds)) return ModelCubeGeometry.plain(bounds);
        float[] f = new float[acup.gunfeel.port.CubeFaces.of(cube).length * ModelCubeGeometry.CORNERS];
        int at = 0;
        for (var face : acup.gunfeel.port.CubeFaces.of(cube)) {
            var v = face.vertices();
            at = put(f, at, v[0]);
            at = put(f, at, v[1]);
            at = put(f, at, v[3]);
        }
        return ModelCubeGeometry.bake(bounds, f, mask);
    }

    private static int put(float[] f, int at, acup.gunfeel.port.CubeFaces.Vertex v) {
        f[at] = v.x();
        f[at + 1] = v.y();
        f[at + 2] = v.z();
        f[at + 3] = v.u();
        f[at + 4] = v.v();
        return at + 5;
    }
    *///?}
}
