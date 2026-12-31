package acup.ntmarms.host.render;

/** A material's blending. {@link #DEPTH}: no colour is written, the depth alone; a version need not draw it. */
public final class Blend {
    public static final int OPAQUE = 0, TRANSLUCENT = 1, PREMULTIPLIED = 2, DEPTH = 3;

    private Blend() {
    }
}
