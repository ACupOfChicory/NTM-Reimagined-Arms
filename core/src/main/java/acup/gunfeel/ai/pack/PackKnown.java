package acup.gunfeel.ai.pack;

import org.jspecify.annotations.Nullable;

/** What the game has, asked while an author's files are read: a wrong id is told of then, not when a raid is due. */
public interface PackKnown {
    /** an item of this id */
    boolean item(String id);

    /** why this is no gun an AI mob can fire (or not with this round, by the balance's name), null: it is one */
    @Nullable String gun(String id, @Nullable String ammo);

    /** why no AI mob can be made of this type, null: it can */
    @Nullable String mob(String id);

    /** why this version (or the mods there are) has no such condition, event or action, null: it has */
    default @Nullable String condition(String name) {
        return null;
    }

    default @Nullable String event(String name) {
        return null;
    }

    default @Nullable String action(String name) {
        return null;
    }

    /** why this version cannot tell that a mob appeared in this way (BotTakeover.WAYS), null: it can */
    default @Nullable String spawned(String way) {
        return null;
    }

    /** everything is there (core's own tests) */
    PackKnown ALL = new PackKnown() {
        @Override public boolean item(String id) { return true; }
        @Override public @Nullable String gun(String id, @Nullable String ammo) { return null; }
        @Override public @Nullable String mob(String id) { return null; }
    };
}
