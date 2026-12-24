package acup.gunfeel;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The textures drawn machines are read with, kept until the game loads its resources anew. An atlas is kept by its
 * sprites, whose pictures the game closes then: read after that they throw. {@code L} a texture's name, {@code S} a
 * sprite, {@code T} the version's texture. Read and filled on the game's thread and on the one machines are taken on.
 */
final class MeshTextures<L, S, T> {
    private volatile Map<L, T> textures = new ConcurrentHashMap<>();
    private final Map<S, T> sprites = Collections.synchronizedMap(new IdentityHashMap<>());

    /** the table now: a machine being taken holds on to the one it began with, so a clear in between is not undone */
    Map<L, T> textures() {
        return textures;
    }

    Map<S, T> sprites() {
        return sprites;
    }

    void clear() {
        textures = new ConcurrentHashMap<>();
        sprites.clear();
    }
}
