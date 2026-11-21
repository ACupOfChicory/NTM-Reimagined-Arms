package acup.gunfeel.ai;

import acup.gunfeel.EntityBody;
import net.minecraft.world.entity.Mob;

/**
 * An AI mob in water (AiWaterBase, core): 26.2's callers with a Mob and a TacticalMap. Server thread.
 */
public final class AiWater {
    private AiWater() {
    }

    static final double BED = AiWaterBase.BED;
    static final float FIRE = AiWaterBase.FIRE;
    static final int HURT = AiWaterBase.HURT;
    static final int SHORE = AiWaterBase.SHORE, SHORE_DOWN = AiWaterBase.SHORE_DOWN;

    /** under fire: it begins no swim (pinned down, suppressed a quarter, or hurt by a mob lately) */
    static boolean underFire(AiBot bot, long tick) {
        return AiWaterBase.underFire(bot, tick);
    }

    /** AiWaterBase.ashore: a BlockPos long, or Long.MIN_VALUE */
    static long ashore(TacticalMap map, Mob mob, long not) {
        return AiWaterBase.ashore(map, EntityBody.of(mob), not);
    }

    /** afloat: in water, its eyes under, or no bed within {@link #BED} under its feet */
    public static boolean swims(Mob mob) {
        return AiWaterBase.swims(EntityBody.of(mob));
    }
}
