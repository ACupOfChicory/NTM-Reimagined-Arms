package acup.gunfeel;

/**
 * NTM's headshot by height (BulletConfig.LAMBDA_STANDARD_ENTITY_HIT): the hit point in the top two head heights of the
 * creature's box, the head's height its box's over its eyes. The fallback when the model's parts (HeadDamage, the
 * hitboxes) found nothing; 26.2's BulletServer asks it for the test log. The same operations in the same order as
 * 26.2's: the head's height a float's (the box's height less the eyes'), then widened.
 */
public final class HeadHeight {
    private HeadHeight() {
    }

    /** Version facts, read only after the preceding headshot guard has passed. */
    public interface Staff {
        boolean living(Object target);
        Object config(Object bullet);
        float multiplier(Object config);
        /** Read the precise result once, saving its head flag only when applied; reuse the staff's scratch. */
        boolean preciseApplied(Object bullet, Object target, Object at);
        /** Only asked after preciseApplied returned true. */
        boolean preciseHead();
        double atY(Object at);
        double y(Object target);
        float height(Object target);
        float eyes(Object target);
    }

    public static boolean head(Staff s, Object bullet, Object target, Object at) {
        if (!s.living(target) || at == null) return false;
        if (s.config(bullet) == null || !(s.multiplier(s.config(bullet)) > 1F)) return false;
        if (s.preciseApplied(bullet, target, at)) return s.preciseHead();
        return byHeight(s.atY(at), s.y(target), s.height(target), s.eyes(target));
    }

    /** the point's height {@code atY} is in the top two head heights of a box from {@code y}, {@code bbHeight} tall, eyes at {@code eyeHeight} */
    public static boolean byHeight(double atY, double y, float bbHeight, float eyeHeight) {
        double head = bbHeight - eyeHeight;
        return atY > y + bbHeight - head * 2.0;
    }
}
