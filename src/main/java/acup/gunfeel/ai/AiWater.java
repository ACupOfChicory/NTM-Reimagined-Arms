package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import net.minecraft.world.entity.Mob;

/**
 * An AI mob in water (AiWaterBase, core): 26.2's callers with a Mob and a TacticalMap. Server thread.
 */
public final class AiWater {
    private AiWater() {
    }

    /** the stands: core's answers against the former code's (AiCheck), else null */
    static @Nullable AiN01Alike alike;

    static final double BED = AiWaterBase.BED;
    static final float FIRE = AiWaterBase.FIRE;
    static final int HURT = AiWaterBase.HURT;
    static final int SHORE = AiWaterBase.SHORE, SHORE_DOWN = AiWaterBase.SHORE_DOWN;

    /** under fire: it begins no swim (pinned down, suppressed a quarter, or hurt by a mob lately) */
    static boolean underFire(AiBot bot, long tick) {
        boolean answer = AiWaterBase.underFire(bot, tick);
        if (alike != null) alike.underFire(bot, tick, answer);
        return answer;
    }

    /** AiWaterBase.ashore: a BlockPos long, or Long.MIN_VALUE */
    static long ashore(TacticalMap map, Mob mob, long not) {
        long answer = AiWaterBase.ashore(map, EntityBody.of(mob), not);
        if (alike != null) alike.ashore(map, mob, not, answer);
        return answer;
    }

    /** afloat: in water, its eyes under, or no bed within {@link #BED} under its feet */
    public static boolean swims(Mob mob) {
        boolean answer = AiWaterBase.swims(EntityBody.of(mob));
        if (alike != null) alike.swims(mob, answer);
        return answer;
    }
}
