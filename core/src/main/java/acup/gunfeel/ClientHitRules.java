package acup.gunfeel;

import java.util.function.BooleanSupplier;

/**
 * The rules of a player's bullet hitting what its client saw it hit, on plain numbers: the server's side is 26.2's
 * ClientHits (the bullet, the report, the checks against mistakes), the client's is HitReports.
 */
public final class ClientHitRules {
    /** the part hit: the body, the head, a limb */
    public static final byte BODY = 0, HEAD = 1, LIMB = 2;

    private ClientHitRules() {
    }

    /** ticks a bullet waits for its report: the ping ({@code latency}, ms) and five, at most a second */
    public static int patience(int latency) {
        return Math.clamp((int) Math.ceil(latency / 50.0) + 5, 5, 20);
    }

    /** ticks a bullet waits for its reports in all its life, the guard on */
    public static final int LIFE = 30;

    /**
     * The farthest the bullet can be from its start: its speed, blocks a tick ({@link BulletMotion#perTick}: NTM's
     * motion may already be that), for its life, and a margin.
     */
    public static double reach(double perTick, int expires) {
        return perTick * Math.max(1.0, (double) expires) * 2 + 16;
    }

    /** the same of an NTM whose bullets' motion is a heading ({@code speed} long, {@code motion} times that a tick) */
    public static double reach(double speed, double motion, int expires) {
        return reach(speed * motion, expires);
    }

    /** a reported age wrong for a bullet of this life */
    public static boolean badAge(float age, int expires) {
        return !Float.isFinite(age) || age < 0 || age > expires + 1;
    }

    /** the client tested the bullet's path through this tick ({@code ticks}: its age at the tick's start) */
    public static boolean testedThrough(float tested, int ticks) {
        return tested >= ticks + 1 - 1e-3;
    }

    /** a hit at this age comes by the end of this tick */
    public static boolean due(float age, int ticks) {
        return age <= ticks + 1e-3;
    }

    /** a hit at this age comes after this tick */
    public static boolean later(float age, int ticks) {
        return age > ticks + 1e-3;
    }

    /** the part at a point as the server's HeadDamage would take it from the model: {@code limb} asked only if needed */
    public static byte zone(ModelHeads.Hit head, BooleanSupplier limb) {
        if (!head.applied()) return BODY;
        if ((!head.head() || head.source().equals("height")) && limb.getAsBoolean()) return LIMB;
        return head.head() ? HEAD : BODY;
    }

    /** the part the client saw hit, as the server's hit */
    public static ModelHeads.Hit part(byte zone) {
        return switch (zone) {
            case HEAD -> new ModelHeads.Hit(true, true, "client", "клиент стрелка", 1F);
            case LIMB -> new ModelHeads.Hit(true, false, "limbs", "клиент стрелка", 1F);
            default -> new ModelHeads.Hit(true, false, "client", "клиент стрелка", 1F);
        };
    }
}
