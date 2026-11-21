package acup.gunfeel.shock.client;

import java.util.Random;

/**
 * Client: the numbers of the HUD's glitch for {@code shock_glitch.fsh} (ShockHud draws it). A new picture of the glitch
 * every 40 to 110 ms: its seed and the HUD's jump then (screen shares); over that a quick tremble, all times the glitch's
 * strength. One per client, the render thread's.
 */
public final class ShockGlitch {
    /** the shader's ShockInfo: time, strength, seed, aspect; shake x, shake y, width, height */
    public static final int FLOATS = 8;

    private final Random random = new Random();
    private long nextFrame;
    private float seed, shiftX, shiftY;

    /** this frame's ShockInfo into {@code out} (FLOATS long), the clock {@code now} in ns (System.nanoTime) */
    public void frame(long now, float strength, int width, int height, float[] out) {
        if (now >= nextFrame) {
            nextFrame = now + (40 + random.nextInt(70)) * 1_000_000L;
            seed = random.nextFloat() * 1000F;
            shiftX = (random.nextFloat() - 0.5F) * 0.03F;
            shiftY = (random.nextFloat() - 0.5F) * 0.02F;
        }
        float time = (now / 1_000_000L % 3_600_000L) / 1000F;
        // the shake: the frame's jump and a quick tremble on top
        float sx = (shiftX + (float) Math.sin(time * 71.0) * 0.004F) * strength;
        float sy = (shiftY + (float) Math.sin(time * 89.0 + 1.1) * 0.003F) * strength;
        out[0] = time;
        out[1] = strength;
        out[2] = seed;
        out[3] = (float) width / Math.max(1, height);
        out[4] = sx;
        out[5] = sy;
        out[6] = width;
        out[7] = height;
    }
}
