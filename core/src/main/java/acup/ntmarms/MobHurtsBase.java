package acup.ntmarms;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.host.Body;

/**
 * A mob hurt under the one balance (MobHurtRule), as the version asks it: what comes of a hurt with what the owner's set
 * adds, what its least share leaves after all the armour, whose the hurts are that name nobody, and the health a mob is
 * given. There while the door (HurtDoorBase) is open.
 */
class MobHurtsBase {
    MobHurtsBase() {
    }

    /** A hurt that has come: {@code damage} of it now; {@code least}: a share of that gets through whatever the armour ({@link #left}). */
    record Came(float damage, boolean least) {
    }

    /** {@code hurt} of {@code damage} with {@code what} comes to a mob of the type {@code victim} */
    static Came comes(HurtDoorRule.Reads reads, Object hurt, HurtWhat what, String victim, float damage) {
        Body owner = reads.owner(hurt);
        if (owner != null) {
            double times = MobHurtRule.boost(HurtNumbers.get(), what, reads.worn(owner), reads.shocked(owner));
            if (times != 1) damage = (float) (damage * times);
        }
        return new Came(damage, MobHurtRule.floored(victim, what, owner != null));
    }

    /**
     * What is left of a hurt that came as {@code came} with a least share, {@code now} of it past all the armour. Of one
     * within the half second of the one before it only what is above that one counts, NTM's as well: {@code blocked} by a
     * shield and {@code spent} by that half second are gone.
     */
    static float left(float came, float blocked, float spent, float now) {
        float fresh = came - blocked - spent;
        return fresh > 0F ? Math.max(now, (float) HurtRule.mob(HurtNumbers.get(), fresh, now)) : now;
    }

    // ---------------------------------------------------------------- hurts that name nobody

    /** NTM's UFO's rocket does its harm by a shock wave whose source names nobody: under the balance it is the UFO's blow */
    static void ufoRocket(Runnable impact) {
        if (HurtDoorBase.on()) by("entity_ufo", impact);
        else impact.run();
    }

    private static void by(String mob, Runnable hurt) {
        HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.mob(mob), true), hurt);
    }

    /** a RAD Beast's pulse is the balance's, and not NTM's bare numbers */
    public static boolean pulses() {
        return HurtDoorBase.on();
    }

    /** the share of a RAD Beast's pulse that reaches what it does or does not see: walls stop two thirds of it */
    static double reach(boolean sees) {
        return sees ? 1 : MobHurtRule.WALL;
    }

    /** {@code hurt} is a RAD Beast's blow: its source is NTM's radiation, which names nobody and goes past the door */
    public static void pulse(Runnable hurt) {
        by("entity_radiation_blaze", hurt);
    }

    /** the most radiation a pulse of {@code share} leaves where the beast is */
    public static double mostRad(double share) {
        return MobHurtRule.MOST_RAD * share;
    }

    // ---------------------------------------------------------------- the health

    /** the balance has a health of its own for a mob of {@code type} */
    static boolean keeps(String type) {
        return MobHurtRule.keeps(HurtNumbers.get(), type);
    }

    /** what the balance adds to the health of a mob of {@code type}, in shares of it, {@code near} players near it; 0 with the door shut */
    static double more(String type, java.util.function.IntSupplier near) {
        return (HurtDoorBase.on() ? MobHurtRule.health(HurtNumbers.get(), type, near.getAsInt()) : 1) - 1;
    }

    /** a mob that {@code had} the balance's share, or none, is to have {@code more} */
    static boolean changes(@Nullable Double had, double more) {
        return had == null ? more != 0 : had != more;
    }

    // the server's own numbers those in the world were looked up by; the server's thread alone
    private static String tuned = "";

    /** the server's files gave the balance other numbers since the last time: those already in the world are to be looked up too */
    static boolean retuned() {
        String now = HurtNumbers.tuned();
        if (now.equals(tuned)) return false;
        tuned = now;
        return true;
    }
}
