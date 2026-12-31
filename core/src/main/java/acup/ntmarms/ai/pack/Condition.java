package acup.ntmarms.ai.pack;

import org.jspecify.annotations.Nullable;

/** One condition of a raid as read from its file: whether it is so, what it wants and what is so, in words. */
public interface Condition {
    boolean test(Facts f);

    /** the name and what is wanted: "health: 10 or more" */
    String wanted();

    String now(Facts f);

    /** what it costs to ask: the cheap are asked first (0: a number at hand, {@link Conditions#BAGS}, {@link Conditions#PLACE}, {@link Conditions#OUTSIDE}) */
    int cost();

    /** a kind of condition by its name (Conditions.register): reads its field; null: a mistake, told by the reader */
    interface Type {
        @Nullable Condition read(PackReader r, String key);
    }
}
