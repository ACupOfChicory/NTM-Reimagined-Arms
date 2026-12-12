package acup.gunfeel.render;

/**
 * The world's two lights on a face, put into a decal's colour as it is written. 26.2 and 1.21.1 do it in the shader
 * (minecraft_mix_light); here the decals go through the fixed pipeline without GL's lights, so that a shader pack
 * draws them with its own program (GlGpu). The lights are the same in all three games (RenderHelper here).
 */
final class Shade {
    // (0.2, 1, -0.7) and (-0.2, 1, 0.7), each of length 1
    private static final float LENGTH = (float) Math.sqrt(0.2 * 0.2 + 1 + 0.7 * 0.7), X = 0.2F / LENGTH, Y = 1F / LENGTH, Z = 0.7F / LENGTH;

    private Shade() {
    }

    static float of(float nx, float ny, float nz) {
        float a = Math.max(0F, nx * X + ny * Y - nz * Z), b = Math.max(0F, -nx * X + ny * Y + nz * Z);
        return Math.min(1F, (a + b) * 0.6F + 0.4F);
    }

    /** the colour lit, its alpha kept */
    static int lit(int argb, float nx, float ny, float nz) {
        float s = of(nx, ny, nz);
        return argb & 0xFF000000 | Math.round((argb >> 16 & 255) * s) << 16 | Math.round((argb >> 8 & 255) * s) << 8 | Math.round((argb & 255) * s);
    }
}
