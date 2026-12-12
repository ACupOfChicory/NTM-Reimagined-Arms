package acup.gunfeel;

/**
 * Client -> server: the shape of a part, once a connection before the first pose that names it by its id; the poses then
 * carry the id and the parts' matrices (26.2: ModelMeshPayload). 768 triangles of 36 bytes stay under the 32767 bytes a
 * client's packet may have. Sent by {@link #send}; what the server does with it (its bounds, its cache) is the server
 * side's: read and dropped until that is here.
 */
public record ModelMeshPayload(long id, float[] triangles) {
    public static final Net.Kind<ModelMeshPayload> KIND = Net.toServer("model_mesh", (p, b) -> {
        b.writeLong(p.id);
        b.writeVarIntToBuffer(p.triangles.length / 9);
        for (float x : p.triangles) b.writeFloat(x);
    }, b -> {
        long id = b.readLong();
        int count = b.readVarIntFromBuffer();
        if (count < 1 || count > ModelMesh.MAX_TRIANGLES) throw new IllegalArgumentException("model mesh triangle count " + count);
        float[] triangles = new float[count * 9];
        for (int i = 0; i < triangles.length; i++) triangles[i] = b.readFloat();
        return new ModelMeshPayload(id, triangles);
    }, (player, p) -> {
        // the server's cache of meshes (G2)
    });

    public ModelMeshPayload {
        triangles = triangles.clone();
    }

    /** the client's mesh, to the server (26.2: ModelHitClient's port) */
    static void send(ModelMesh mesh) {
        KIND.toServer(new ModelMeshPayload(mesh.id(), mesh.triangles()));
    }
}
