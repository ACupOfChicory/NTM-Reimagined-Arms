package acup.gunfeel;

/**
 * What is see-through itself and writes no depth (the tracers' ribbons) has no one place among glass, water, clouds and
 * fire: drawn before them it is hidden by a pane far behind it, drawn after them it shines through the pane before it.
 * So it is drawn twice: before them all, and after them once more where it is nearer than what has come over it since.
 *
 * What does write its depth, but only after its colour (the fire's cubes), is drawn once, after them all: in full where
 * it is nearer, and behind them by the light they let through ({@link #share}). No part of it is laid down twice.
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

    /** {@link #share} for a fragment shader */
    public static final String SHARE_GLSL = """
            float share(float mine, float now, float cloud, float cover, float cloudCover) {
                float through = 1.0 - cloudCover;
                float rest = through > 0.004 ? min(1.0, (1.0 - cover) / through) : 1.0;
                return (mine < cloud ? 1.0 : through) * (mine < now ? 1.0 : rest);
            }
            """;

    /** {@link #leads} for a fragment shader */
    public static final String LEADS_GLSL = """
            bool leads(float mine, float cover) {
                return mine * 2.0 + 0.004 >= cover;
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

    /**
     * How much of a pixel is seen of what is drawn once, after all that may stand before it. Its light is added in this
     * part, and it hides this part of what it hides. The clouds and the rest (glass, water) are told apart: a cloud
     * behind it takes nothing from it though there is glass before it, nor water behind it though there is a cloud
     * before it. Two panes with it between them are not: it is taken to be behind both.
     *
     * @param mine       the depth of what is drawn
     * @param now        the frame's depth, with all that stands about it
     * @param cloud      the near edge of what left no depth in the frame; the farthest depth where there is none
     * @param cover      how much of what was behind them the see-through things hide here, 0 to 1
     * @param cloudCover the clouds' part of it, drawn first
     */
    public static float share(float mine, float now, float cloud, float cover, float cloudCover) {
        float through = 1F - cloudCover;
        // behind the thick of a cloud nothing is known of the rest
        float rest = through > 0.004F ? Math.min(1F, (1F - cover) / through) : 1F;
        return (mine < cloud ? 1F : through) * (mine < now ? 1F : rest);
    }

    /**
     * Whether a pixel's one depth is to be that of the nearest see-through thing, for whoever lays smoke by it: over
     * what is nearer than the depth, and under all of the pixel's cover behind it. Smoke between a faint streak and the
     * water beyond it would be hidden by the water too; without the streak's depth it lies over the streak instead. So
     * the depth is the streak's where the most of the cover is its own: the lesser of the two faults everywhere, and
     * where they are equal no edge is seen between them.
     *
     * @param mine  how much the nearest hides of what is behind it, 0 to 1
     * @param cover how much all of the see-through things hide together; the 0.004 is an alpha's last bit
     */
    public static boolean leads(float mine, float cover) {
        return mine * 2F + 0.004F >= cover;
    }
}
