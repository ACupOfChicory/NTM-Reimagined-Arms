package acup.gunfeel.smoke;

/**
 * Inside a cloud the player does not see out: the smoke's density at the camera, eased over a few frames, and how much
 * the world's fog closes in (to a block and a half), its colour, and the grey layer over the screen where the volume is
 * not drawn. One a client. The version (26.2: SmokeFog) finds the camera, reads the light there and sets the fog.
 */
public class SmokeFogBase {
    protected float density, shown;
    protected int rgb = 0xB4B6B8;
    protected long frameStamp;
    /** the light where the camera is, 0 to 1 (the version reads it when there is smoke there) */
    public float light = 1F;

    /**
     * How lit smoke in a cell is, 0..1, from the brighter of its block and sky light ({@code raw}, 0..15, the sky
     * darkened at night): the vanilla curve of light level to brightness, with no dimension ambient light.
     */
    public static float brightness(int raw) {
        float b = Math.clamp(raw / 15F, 0F, 1F);
        return b / (4F - 3F * b);
    }

    /** The smoke density at the camera, eased over a few frames (0 = clear, 0.7 = dense smoke). */
    public final float atCamera() {
        return shown;
    }

    /**
     * The smoke at a point: the clouds' smoke there added up, and the colour of the one with most kept; a cloud still
     * catching up is not the server's yet.
     */
    public final <C extends SmokeCloud> float at(SmokeCloudSet<C> all, long time, double x, double y, double z) {
        float d = 0F;
        SmokeCloud densest = null;
        float most = 0F;
        for (C c : all.clouds()) {
            if (!c.grid.occupied() || c.catchingUp(time) || !c.holds(x, y, z)) continue;
            // a thin gas (phosgene's few per cent a block) hardly fogs the eye: by its opacity against smoke's
            float v = c.density(x, y, z) * Math.min(1F, c.kind().look() / SmokeKind.SMOKE.look());
            d += v;
            if (v > most) {
                most = v;
                densest = c;
            }
        }
        if (densest != null) rgb = densest.kind().rgb();
        return d;
    }

    /** The frame's density d taken: in fast, out a little slower (the eye adjusts) */
    public final void ease(float d, float frameSeconds) {
        density = d;
        float rate = d > shown ? 12F : 6F;
        shown += (density - shown) * Math.min(1F, rate * Math.max(0.001F, frameSeconds));
        if (shown < 0.002F) shown = 0F;
        frameStamp++;
    }

    /** how much the fog closes in: none below 0.05, all of it from 0.45 */
    public final float amount() {
        return Math.clamp((shown - 0.05F) / 0.4F, 0F, 1F);
    }

    /** a fog distance v closed in towards to by k, never further than it was */
    public static float close(float v, float to, float k) {
        return Math.min(v, lerp(v, to, k));
    }

    /** the light on the smoke's colour */
    public final float lit() {
        return 0.15F + 0.85F * light;
    }

    /** a fog colour channel now (0 to 1) towards the smoke's channel at shift (16 red, 8 green, 0 blue), lit l, by k */
    public final float channel(float now, int shift, float l, float k) {
        return lerp(now, (rgb >> shift & 255) / 255F * l, k);
    }

    /** whether the screen layer is to be drawn at all (the version also asks whether the volume is drawn) */
    public final boolean layerShown() {
        return shown > 0.05F;
    }

    /** the screen layer's colour, ARGB */
    public final int layerArgb() {
        float a = Math.clamp((shown - 0.05F) / 0.35F, 0F, 1F) * 0.97F;
        float l = 0.15F + 0.85F * light;
        int r = Math.round((rgb >> 16 & 255) * l), gr = Math.round((rgb >> 8 & 255) * l), b = Math.round((rgb & 255) * l);
        return Math.round(a * 255) << 24 | r << 16 | gr << 8 | b;
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
