package acup.gunfeel;

import org.jspecify.annotations.Nullable;

// What a texture shows at (u, v), for a bullet hole cut on a drawn triangle (MeshTri). The version reads its textures
// (26.2: RenderedMesh.Tex, over an atlas sprite, a machine's image, a window).
public interface MeshTex {
    boolean opaque(float u, float v);

    // it has see-through pixels anywhere
    boolean seeThrough();

    // its pixel grid in its (u, v): {u of a pixel edge, pixel width, v of a pixel edge, pixel height}; null =
    // not known (holes are then cut on a grid of their own)
    default double @Nullable [] grid() {
        return null;
    }

    // glass: holes cover it whole, and what lies behind it shows through (its holes are drawn after the glass)
    default boolean glass() {
        return false;
    }

    // the pixel's colour, ARGB (0 = not known): bullet crumbs on a model drawn with its own texture
    default int color(float u, float v) {
        return 0;
    }
}
