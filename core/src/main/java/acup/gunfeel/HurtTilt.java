package acup.gunfeel;

/** The view's tilt on a hurt as GameRenderer.bobHurt turns it (26.2's GunHitClient: the stand reads it) */
public final class HurtTilt {
    private HurtTilt() {
    }

    /** degrees: {@code h} the hurt time over its duration, {@code strength} the damage tilt option */
    public static float tilt(float h, double strength) {
        return (float) (GameMath.sin(h * h * h * h * GameMath.PI) * 14.0 * strength);
    }
}
