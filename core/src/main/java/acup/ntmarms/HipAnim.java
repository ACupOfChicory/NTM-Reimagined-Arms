package acup.ntmarms;

import java.util.Map;

/**
 * Where a gun is held at the hip now: hipX, hipY, hipZ, and in the animations of hipAnim the place given there. A gun
 * held far from the eye is small, and an animation that takes it farther still shows a tiny hand or the arm's cut end:
 * it comes nearer for that time. It goes there and back smoothly, also when the animation is broken off.
 */
final class HipAnim {
    /** Milliseconds of the way there and of the way back. */
    static final float RAMP = 250F;
    // a key's numbers: from, to, x, y, z (NaN = as always)
    private static final int KEY = 5;

    private static String source;
    private static Map<String, float[]> keys = Map.of();
    private static String heldGun;
    private static long heldAt;
    // the share of the way there, linear in time, and where to: kept for the way back when the animation is gone
    private static float held;
    private static final float[] TO = {Float.NaN, Float.NaN, Float.NaN};
    private static final float[] HIP = new float[3];

    private HipAnim() {
    }

    /** hipX, hipY, hipZ of this moment for the gun drawn (Config selected for it); the same array each time. */
    static float[] hip() {
        HIP[0] = Config.hipX;
        HIP[1] = Config.hipY;
        HIP[2] = Config.hipZ;
        if (!Config.hipAnim.equals(source)) {
            source = Config.hipAnim;
            keys = parse(source);
        }
        if (keys.isEmpty()) {
            heldGun = null;
            return HIP;
        }
        GunAnimState anim = ArmTimeline.ANIM;
        String type = anim.playing() ? anim.type() : null;
        float[] k = type == null ? null : keys.get(type);
        float there = 0F;
        if (k != null) {
            float t = anim.millis();
            for (int j = 0; j < k.length; j += KEY) {
                float share = share(k[j], k[j + 1], t);
                if (share <= there) continue;
                there = share;
                System.arraycopy(k, j + 2, TO, 0, 3);
            }
        }
        long now = anim.now();
        String gun = Config.selectedGun();
        held = anim.previewing() || !java.util.Objects.equals(gun, heldGun) || now < heldAt ? there : toward(held, there, now - heldAt);
        heldGun = gun;
        heldAt = now;
        float w = held * held * (3F - 2F * held);
        for (int j = 0; j < 3; j++) if (w > 0F && !Float.isNaN(TO[j])) HIP[j] += (TO[j] - HIP[j]) * w;
        return HIP;
    }

    // the share of the way at t ms of the animation
    static float share(float from, float to, float t) {
        return Math.clamp(Math.min(t - from, to - t) / RAMP, 0F, 1F);
    }

    // an animation that ends or begins at once does not move the gun at once
    static float toward(float from, float to, float ms) {
        float most = ms / RAMP;
        return from + Math.clamp(to - from, -most, most);
    }

    // "INSPECT 0..2800 0.6,1,0.75; RELOAD 700..1300 ,,0.6": the place in these ms, several of an animation allowed; a
    // malformed one is left out
    static Map<String, float[]> parse(String s) {
        Map<String, float[]> out = new java.util.HashMap<>();
        for (String one : s.split(";")) {
            String[] t = one.trim().split("\\s+", 3);
            if (t.length != 3) continue;
            String[] ms = t[1].split("\\.\\.", -1), at = t[2].split(",", -1);
            if (ms.length != 2 || at.length != 3) continue;
            float[] k = new float[KEY];
            try {
                k[0] = Float.parseFloat(ms[0]);
                k[1] = Float.parseFloat(ms[1]);
                for (int j = 0; j < 3; j++) k[j + 2] = at[j].isBlank() ? Float.NaN : Float.parseFloat(at[j]);
            } catch (NumberFormatException e) {
                continue;
            }
            if (!(k[1] > k[0]) || Float.isInfinite(k[2]) || Float.isInfinite(k[3]) || Float.isInfinite(k[4])) continue;
            out.merge(t[0], k, (a, b) -> {
                float[] both = java.util.Arrays.copyOf(a, a.length + b.length);
                System.arraycopy(b, 0, both, a.length, b.length);
                return both;
            });
        }
        return out;
    }
}
