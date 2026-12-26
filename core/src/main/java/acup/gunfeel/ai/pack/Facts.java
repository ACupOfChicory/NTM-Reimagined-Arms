package acup.gunfeel.ai.pack;

import org.jspecify.annotations.Nullable;

/**
 * What is so of one player now, asked by the names of the conditions (Conditions has them): the version answers each
 * live, only when its condition is asked. A condition of another mod's own reads the player and the level itself.
 */
public interface Facts {
    /** raining, can_see_sky … */
    boolean flag(String condition);

    /** health, day …; NaN: there is none of it now (no bed), which is in no range */
    double number(String condition);

    /** whether this id (#…: a tag of them) is so: of dimension the player's own, of wears one worn, of advancements one done */
    boolean is(String condition, String id);

    /** how many of this id: has the items carried, kills the mobs killed; null: all of them together */
    double count(String condition, @Nullable String id);

    /** what is so in words, where one thing is (the player's dimension, what is worn); null: the asker lists what it asked of */
    @Nullable String now(String condition);

    /** the version's player and level, for a condition of another mod's */
    Object player();

    Object level();
}
