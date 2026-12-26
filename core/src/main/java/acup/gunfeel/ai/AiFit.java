package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

/**
 * Which mobs the AI can drive: those that walk on the ground on a person's feet, for it takes cover, looks over walls
 * and goes through doors as one of a person's size does. The rest are refused, in words an author of a pack reads.
 */
public final class AiFit {
    /** blocks: a doorway's height, a doorway's width with a little to spare, the height of the lowest eyes the cover is read for */
    public static final double TALLEST = 2.0, WIDEST = 0.9, LOWEST = 1.5;

    private AiFit() {
    }

    /** why one of this size cannot, or null */
    public static @Nullable String size(double width, double height) {
        // (a mob's size is a float's: 1.99 of a skeleton is not over 2)
        if (height > TALLEST + 1e-3) return "is taller than 2 blocks: it does not fit where a person does";
        if (width > WIDEST + 1e-3) return "is wider than " + WIDEST + " of a block: it does not fit where a person does";
        if (height < LOWEST - 1e-3) return "is lower than " + LOWEST + " blocks: it is not a person's size";
        return null;
    }

    /** why this one cannot, or null: its size as it is now, whether it is young, whether it walks on the ground */
    public static @Nullable String why(double width, double height, boolean baby, boolean walks) {
        if (baby) return "is a baby";
        if (!walks) return "does not walk on the ground";
        return size(width, height);
    }
}
