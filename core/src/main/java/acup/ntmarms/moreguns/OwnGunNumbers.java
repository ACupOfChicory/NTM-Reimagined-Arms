package acup.ntmarms.moreguns;

/** What the mod's own three guns do, where NTM's own numbers count, and what their configs say. */
public final class OwnGunNumbers {
    public static final float MANDRAKE_DAMAGE = 6F, SELF_CHARGER_DAMAGE = 17F, NAUSEATOR_DAMAGE = 10.5F;
    /** how long each lasts, in NTM's wear */
    public static final float MANDRAKE_LASTS = 2000F, SELF_CHARGER_LASTS = 430F, NAUSEATOR_LASTS = 1200F;
    public static final float MANDRAKE_SPREAD = 0.045F, MANDRAKE_HIP = 0.03F, SELF_CHARGER_SPREAD = 0.008F, SELF_CHARGER_HIP = 0.015F;
    public static final int MANDRAKE_HOLDS = 28, NAUSEATOR_HOLDS = 16;

    /** the plasma and the lump as they fly */
    public static final float PLASMA_SPEED = 5F, LUMP_SPEED = 1.6F;
    public static final int PLASMA_LIFE = 40, LUMP_LIFE = 200, LUMP_LOADS = 8;
    public static final double LUMP_FALL = 0.045;

    /** the balance's names of the two blows, and NTM's damage of them where its own numbers count */
    public static final String BUTT = "mandrake_butt", BAYONET = "plasma_bayonet";
    public static final float BUTT_DAMAGE = 10F, BAYONET_DAMAGE = 20F;
    public static final double REACH = 3D;

    /** a lump's burst: how far, how long the sickness lasts, how much of the blow is left at its edge, how it pushes */
    public static final float LUMP_REACH = 2.5F;
    public static final int SICK_TICKS = 120;
    public static final double LUMP_EDGE = 0.5, LUMP_PUSH = 0.25;
    /** in its first ticks a lump goes through the one who threw it */
    private static final int LEAVES = 3;

    private OwnGunNumbers() {
    }

    /** a lump that has met its own thrower {@code age} ticks after the shot does not burst */
    public static boolean leaves(boolean thrower, int age) {
        return thrower && age < LEAVES;
    }

    /** the wear of a shot of the Self-Charger over the plasma's own: the compressor's stronger one costs as much again */
    public static float pressedWear(float worn, float shot, float lasts) {
        return Math.min(worn + shot, lasts);
    }

    /** the camera's kick, up or aside, {@code by} being what is random of it */
    public static float kick(float by, boolean gravity) {
        return (gravity ? OwnGunParts.GRAVITY_KICK : 1F) * by;
    }
}
