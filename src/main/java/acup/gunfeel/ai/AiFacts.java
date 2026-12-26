package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import net.neoforged.fml.ModList;

/** What is so of a player now, for the conditions of an author's raids (core's Facts), read off the game. */
public final class AiFacts {
    private AiFacts() {
    }

    /** why there is no such condition (or event) here, null: there is */
    static @Nullable String missing(String name) {
        return switch (name) {
            case "quests", "quest" -> ModList.get().isLoaded("ftbquests") ? null : "needs FTB Quests, which is not installed";
            default -> null;
        };
    }
}
