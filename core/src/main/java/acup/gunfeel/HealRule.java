package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Healing in a fight between people. A player hurt by another player, a turret or a mine is in the fight for a while
 * ({@code heal fight} of the balance's numbers); until it is over whatever gives health back little by little gives no
 * more than {@code heal regen_max} HP a second, all of it together. Against mobs and out of the fight nothing here holds.
 *
 * <p>Times are the game's ticks. The server's thread alone.
 */
final class HealRule {
    /** the allowance not used is kept up to this, HP: a heart of Regeneration I comes whole */
    static final float KEPT = 1F;

    private final int fightTicks;
    private final double aTick;

    private static final class One {
        long hurt, counted;
        double left;
    }

    private final Map<UUID, One> all = new HashMap<>();

    HealRule(HurtNumbers numbers) {
        fightTicks = (int) Math.round(number(numbers, "fight", 15) * 20);
        aTick = number(numbers, "regen_max", 0.4) / 20;
    }

    private static double number(HurtNumbers numbers, String id, double def) {
        double[] v = numbers.row("heal", id);
        return v == null || v.length == 0 ? def : v[0];
    }

    /** the loss puts its target into the fight; one's own folly, mobs, the world and burning do not, nor does a syringe that heals */
    static boolean fights(HurtDoorBase.Loss loss) {
        HurtWhat what = loss.what();
        return switch (loss.by()) {
            case PLAYER -> what == null || what.of() != HurtWhat.Of.BLADE || !what.name().startsWith("syringe_");
            case TURRET -> true;
            case THING -> what != null && what.of() == HurtWhat.Of.ONCE;
            default -> false;
        };
    }

    void struck(UUID who, long now) {
        One one = all.get(who);
        if (one == null || !lasts(one, now)) {
            all.put(who, one = new One());
            one.counted = now;
        }
        one.hurt = now;
    }

    boolean fighting(UUID who, long now) {
        One one = all.get(who);
        return one != null && lasts(one, now);
    }

    private boolean lasts(One one, long now) {
        return now >= one.hurt && now - one.hurt < fightTicks;
    }

    /** how much of {@code hp} given back little by little {@code who} gets now: all of it out of the fight */
    float restored(UUID who, long now, float hp) {
        if (!(hp > 0F)) return 0F;
        One one = all.get(who);
        if (one == null || !lasts(one, now)) return hp;
        one.left = Math.min(KEPT, one.left + (now - one.counted) * aTick);
        one.counted = now;
        float got = (float) Math.min(hp, one.left);
        one.left -= got;
        return got;
    }

    /** died and came back: the fight is over */
    void forget(UUID who) {
        all.remove(who);
    }

    void sweep(long now) {
        all.values().removeIf(one -> !lasts(one, now));
    }

    void clear() {
        all.clear();
    }
}
