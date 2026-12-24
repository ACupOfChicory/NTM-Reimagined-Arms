package acup.gunfeel;

/**
 * What is see-through itself and writes no depth (the tracers' ribbons) has no one place among glass, water, clouds and
 * fire: drawn before them it is hidden by a pane far behind it, drawn after them it shines through the pane before it.
 * So it is drawn twice: before them all, and after them once more where it is nearer than what has come over it since.
 *
 * Depths grow away from the eye here. Where they grow towards it (a reversed depth buffer), all four go in negated.
 */
public final class CoverOrder {
    /** {@link #again} for a fragment shader: floats only, so of any GLSL version */
    public static final String GLSL = """
            bool drawnAgain(float mine, float before, float now, float cloud) {
                float front = min(now, cloud);
                return front < before && mine < front;
            }
            """;

    private CoverOrder() {
    }

    /**
     * Whether the second pass draws a pixel.
     *
     * @param mine   the depth of what is drawn
     * @param before the frame's depth as the first pass found it
     * @param now    the frame's depth after all that may have come over it
     * @param cloud  the near edge of what came over it and left no depth in the frame; {@code before} where there is none
     */
    public static boolean again(float mine, float before, float now, float cloud) {
        float front = Math.min(now, cloud);
        return front < before && mine < front;
    }
}
