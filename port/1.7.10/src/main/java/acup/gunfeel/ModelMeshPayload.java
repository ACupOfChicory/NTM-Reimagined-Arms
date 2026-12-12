package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client -> server: the shape of a part, once a connection before the first pose that names it by its id; the poses
 * then carry the id and the parts' matrices (26.2's ModelMeshPayload). 768 triangles of 36 bytes stay under the 32 767
 * bytes a client's packet may have.
 */
public record ModelMeshPayload(long id, float[] triangles) {
    public static final Net.Kind<ModelMeshPayload> KIND = Net.toServer("model_mesh", (p, out) -> {
        out.writeLong(p.id);
        out.writeVarIntToBuffer(p.triangles.length / 9);
        for (float x : p.triangles) out.writeFloat(x);
    }, in -> {
        long id = in.readLong();
        int count = in.readVarIntFromBuffer();
        if (count < 1 || count > ModelMesh.MAX_TRIANGLES) throw new IllegalArgumentException("model mesh triangle count " + count);
        float[] triangles = new float[count * 9];
        for (int i = 0; i < triangles.length; i++) triangles[i] = in.readFloat();
        return new ModelMeshPayload(id, triangles);
    }, (player, p) -> p.receive(player.getUniqueID()));

    public ModelMeshPayload {
        triangles = triangles.clone();
    }

    // The server's cache of meshes is shared and never emptied while it runs. What one player may add to it, and what
    // all players may add together, is bounded, so a client that sends made-up meshes cannot fill the memory or the
    // cache for everyone; an honest client stays far below. A mesh over the bound is dropped and the poses that use it
    // are turned away (ModelBox.valid): those entities keep their plain box. A failed mesh (its id not its hash, a
    // coordinate out of the box) counts against the player's meshes too.
    static final int PLAYER_MESHES = 1024, PLAYER_TRIANGLES = 1 << 17, SERVER_MESHES = 3072, SERVER_TRIANGLES = 1 << 20;
    private static final Map<UUID, int[]> ADDED = new HashMap<>();
    private static int serverMeshes, serverTriangles;

    // one more mesh of `count` triangles from a player who added `meshes` of `triangles`, all players `serverMeshes`
    // of `server`
    static boolean fits(int meshes, int triangles, int serverMeshes, int server, int count) {
        return meshes < PLAYER_MESHES && triangles + count <= PLAYER_TRIANGLES && serverMeshes < SERVER_MESHES
                && server + count <= SERVER_TRIANGLES;
    }

    /** {@code from}: the player who sent it; null for the server's own. Never throws: that would only fill the log */
    public boolean receive(UUID from) {
        if (!ModelHits.enabled() || ModelMesh.get(id) != null) return true;
        int count = triangles.length / 9;
        synchronized (ADDED) {
            int[] added = from == null ? null : ADDED.computeIfAbsent(from, k -> new int[2]);
            if (from != null && !fits(added[0], added[1], serverMeshes, serverTriangles, count)) {
                ModelHitLog.event("server", "mesh_over_budget", null, () -> "player=" + from + " meshes=" + added[0]
                        + " triangles=" + added[1] + " server_triangles=" + serverTriangles + " new=" + count);
                return false;
            }
            // the id is the hash of the triangles: checked before the tree and the edges are built
            if (ModelMesh.hash(triangles) != id) {
                if (added != null) added[0]++;
                ModelHitLog.event("server", "mesh_rejected", null, () -> "player=" + from + " hash mismatch");
                return false;
            }
            try {
                if (ModelMesh.register(new ModelMesh(triangles)).id() != id) return false;
            } catch (RuntimeException ex) {
                // a coordinate out of the unit box, or the cache full
                if (added != null) added[0]++;
                ModelHitLog.event("server", "mesh_rejected", null, () -> "player=" + from + " " + ex.getMessage());
                return false;
            }
            if (added != null) {
                added[0]++;
                added[1] += count;
                serverMeshes++;
                serverTriangles += count;
            }
            return true;
        }
    }
}
