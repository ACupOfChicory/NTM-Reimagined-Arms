package acup.gunfeel.render;

/** A mesh of the version's own for {@link RenderPort1710#keep}: triangles, unmoved, white, unlit. */
public final class MeshVertices {
    private final Vertices vertices = new Vertices();

    public void add(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        vertices.add(x, y, z, -1, u, v, 0, nx, ny, nz);
    }

    public int count() {
        return vertices.count();
    }

    /** the mesh's handle; the memory here is free to be used again */
    public int keep(RenderPort1710 port) {
        return port.keep(vertices.data(), vertices.count());
    }
}
