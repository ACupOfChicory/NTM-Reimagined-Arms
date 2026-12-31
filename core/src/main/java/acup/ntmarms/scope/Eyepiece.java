package acup.ntmarms.scope;

import acup.ntmarms.GameMath;

/** What is drawn round a scope's glass, in the units of the gun's model: quads, their faces to the eye (a shader pack goes by the order of the corners). */
public final class Eyepiece {
    /** one corner: its place, its colour, its place in the texture */
    @FunctionalInterface
    public interface Corner {
        void at(float x, float y, float z, int red, int green, int blue, float u, float v);
    }

    /** the eyepiece's rim: its steps outwards, of the glass's radius, how light each is, and how much its top is lighter */
    private static final float[] STEPS = {1.02F, 1.045F, 1.06F, 1.105F, 1.12F, 1.165F};
    private static final int[] LIGHT = {26, 62, 78, 40, 58}, TOP = {-8, 26, 40, 14, 26};
    private static final int EDGES = 96;

    private Eyepiece() {
    }

    /** a flat black ring before the glass, at the edge of what is open of it, with the whole glass's part of the picture on it */
    public static void ring(Lens glass, float open, Corner to) {
        float r = glass.radius() * open, inner = Math.max(0F, r * 0.98F), outer = r + glass.radius() * 0.02F, near = glass.near(0.017F);
        for (int i = 0; i < Lens.POINTS; i++) {
            float a = GameMath.TWO_PI * i / Lens.POINTS, b = GameMath.TWO_PI * (i + 1) / Lens.POINTS;
            point(glass, a, inner, near, to);
            point(glass, b, inner, near, to);
            point(glass, b, outer, near, to);
            point(glass, a, outer, near, to);
        }
    }

    /** the eyepiece's rim before the scope's own end, stepped, light from above, its outer step milled */
    public static void rim(Lens glass, Corner to) {
        for (int step = 0; step < LIGHT.length; step++) for (int i = 0; i < EDGES; i++) {
            float a = GameMath.TWO_PI * i / EDGES, b = GameMath.TWO_PI * (i + 1) / EDGES, inner = STEPS[step] * glass.radius(), outer = STEPS[step + 1] * glass.radius();
            int cut = step == LIGHT.length - 1 && i % 3 == 0 ? 30 : 0;
            int first = LIGHT[step] - cut + Math.round(TOP[step] * GameMath.sin(a)), last = LIGHT[step] - cut + Math.round(TOP[step] * GameMath.sin(b));
            metal(glass, a, inner, first, to);
            metal(glass, b, inner, last, to);
            metal(glass, b, outer, last, to);
            metal(glass, a, outer, first, to);
        }
    }

    private static void metal(Lens glass, float angle, float r, int shade, Corner to) {
        float x = GameMath.cos(angle) * r, y = GameMath.sin(angle) * r;
        to.at(glass.x() + x, glass.y() + y, glass.z() - glass.near(0.013F), shade, shade, shade + 3, 0.5F - x * 1.2F, 0.5F - y * 1.2F);
    }

    private static void point(Lens glass, float angle, float r, float near, Corner to) {
        float x = GameMath.cos(angle) * r, y = GameMath.sin(angle) * r;
        // the model's +x is the eye's left
        to.at(glass.x() + x, glass.y() + y, glass.z() - near, 255, 255, 255, 0.5F - x / glass.radius() / 2F, 0.5F - y / glass.radius() / 2F);
    }
}
