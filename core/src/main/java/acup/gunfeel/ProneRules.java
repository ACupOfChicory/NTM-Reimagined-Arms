package acup.gunfeel;

public final class ProneRules {
    private ProneRules() {}
    /** Lying down is allowed (the server's file, or its copy on a connected client). */
    public static boolean enabled(boolean feature) {
        return feature && ReaimTimes.flag("prone", true);
    }

    public static boolean withoutGun() {
        return ReaimTimes.flag("proneWithoutGun", true);
    }

    public static float maxUp() {
        return Math.clamp(ReaimTimes.number("proneMaxUp", 45F), 0F, 90F);
    }

    public static float maxDown() {
        return Math.clamp(ReaimTimes.number("proneMaxDown", 30F), 0F, 90F);
    }

    static float factor(boolean lying, float key) {
        if (!lying || Float.isNaN(key)) return 1F;
        return Math.clamp(key, 0F, 1F);
    }

    public static float cameraRecoil(float f) {
        return f < 1F && ReaimTimes.number("cameraScaleMin", 0F) > 0F ? Math.max(0.5F, f) : f;
    }

}
