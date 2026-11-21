package acup.gunfeel.shock.client;

import java.util.Random;

import acup.gunfeel.GameMath;

/**
 * Client: what a shock does to the view (ShockClient turns the player and the camera by it). The view turns about on its
 * own: each way two waves, a slow one (0.35 to 0.6 a second) and a quicker one (0.9 to 1.5), random phases, new with each
 * shock; and a small shake of the camera alone, new about 25 times a second. One per client, the client's thread.
 */
public final class ShockView {
    private final Random random = new Random();
    private final float[] waves = new float[8];

    /** a new shock: new waves */
    public void start() {
        for (int i = 0; i < 2; i++) {
            waves[i * 4] = 0.35F + random.nextFloat() * 0.25F;
            waves[i * 4 + 1] = random.nextFloat() * GameMath.TWO_PI;
            waves[i * 4 + 2] = 0.9F + random.nextFloat() * 0.6F;
            waves[i * 4 + 3] = random.nextFloat() * GameMath.TWO_PI;
        }
    }

    /** -1 to 1 on {@code axis} (0 yaw, 1 pitch), {@code t} seconds into the shock: the slow wave and the quick one */
    public float wave(int axis, float t) {
        int i = axis * 4;
        return 0.7F * GameMath.sin(GameMath.TWO_PI * waves[i] * t + waves[i + 1])
                + 0.3F * GameMath.sin(GameMath.TWO_PI * waves[i + 2] * t + waves[i + 3]);
    }

    /** the view's turn this frame, degrees: yaw, at {@code rate} degrees a second at most over {@code dt} seconds */
    public float yaw(float rate, float t, float dt) {
        return rate * wave(0, t) * dt;
    }

    /** the view's turn this frame, degrees: pitch, slower than the yaw */
    public float pitch(float rate, float t, float dt) {
        return rate * 0.45F * wave(1, t) * dt;
    }

    /** the camera's shake of {@code a} degrees at most, {@code t} seconds of the client's ticks: yaw, pitch, roll into out */
    public static void shake(double t, float a, float[] out) {
        out[0] = (float) (Math.sin(t * 83.0) * 0.6 + Math.sin(t * 151.0 + 1.3) * 0.4) * a;
        out[1] = (float) (Math.sin(t * 97.0 + 2.1) * 0.6 + Math.sin(t * 173.0 + 0.4) * 0.4) * a;
        out[2] = (float) Math.sin(t * 61.0 + 0.7) * a * 0.8F;
    }
}
