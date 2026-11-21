package acup.gunfeel.ai;

import acup.gunfeel.EntityBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/**
 * A path's step costs more across the line of fire of one of its own (FireLinesBase, core): 26.2's callers with a
 * ServerLevel and a Mob; the friends' eyes by AiLean's staff.
 */
public final class FireLines {
    static final float CROSS = FireLinesBase.CROSS;

    private FireLines() {
    }

    /** its own side's lines of fire, taken anew before each search (FireLinesBase.of) */
    static PathSearch.Cost of(ServerLevel level, Mob mob) {
        return FireLinesBase.of(AiLean.STAFF, level, EntityBody.of(mob));
    }

    /** it stands in a line of fire of one of its own now (the stands) */
    static boolean standsIn(ServerLevel level, Mob mob) {
        return FireLinesBase.standsIn(AiLean.STAFF, level, EntityBody.of(mob));
    }
}
