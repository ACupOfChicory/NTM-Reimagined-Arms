package acup.ntmarms.ai.pack;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jspecify.annotations.Nullable;

/**
 * What another mod (or a script mod's bridge) hears of the raids, told in one place (AiRaids): one about to come, which
 * it may forbid, one that came, one that is over. Nobody listens by default. Server thread.
 */
public interface RaidEvents {
    /** false: it does not come (its cooldown is not spent); player and level: the version's own */
    default boolean coming(BotRaid raid, Object player, Object level) {
        return true;
    }

    /** mobs: the version's own, each an AI mob by now */
    default void came(BotRaid raid, Object player, List<?> mobs) {
    }

    /** player: null when not in the game */
    default void over(String raid, @Nullable Object player, RaidBook.Over how) {
    }

    List<RaidEvents> LISTENERS = new CopyOnWriteArrayList<>();

    static boolean mayCome(BotRaid raid, Object player, Object level) {
        for (RaidEvents e : LISTENERS) if (!e.coming(raid, player, level)) return false;
        return true;
    }
}
