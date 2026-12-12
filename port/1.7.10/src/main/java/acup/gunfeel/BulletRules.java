package acup.gunfeel;

import net.minecraft.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * What bullets do to the blocks and creatures they hit, besides NTM's damage (26.2: BulletRules, the same file and the
 * same rules; the answers are core's, by the state's and the type's numbers). The rules' file is looked at again a second
 * on, by the game's ticks (BulletEvents).
 */
public final class BulletRules extends BulletRulesBase {
    private BulletRules() {
    }

    public static @Nullable Break breakRule(int state) {
        return BulletRulesBase.breakRule(state);
    }

    public static Materials.Verdict material(int state) {
        return BulletRulesBase.material(state);
    }

    public static boolean through(int state) {
        return BulletRulesBase.through(state);
    }

    public static boolean ricochet(int state) {
        return BulletRulesBase.ricochet(state);
    }

    public static @Nullable String path(int state) {
        return BulletRulesBase.path(state);
    }

    public static String[] hole(int state) {
        return BulletRulesBase.hole(state);
    }

    public static Decals.Set decal(int state) {
        return BulletRulesBase.decal(state);
    }

    public static Effect hit(int state) {
        return BulletRulesBase.hit(state);
    }

    /** "entity" (hit) or "kill" by the creature's type */
    public static Effect entity(String kind, Entity e) {
        return entity(kind, EntityBody.of(e));
    }
}
