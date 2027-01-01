package acup.ntmarms;

/**
 * What the game draws at the bottom of the screen this frame, in GUI pixels.
 *
 * @param leftRise  from the screen's bottom to where the next row over the hearts and the armour would start (the
 *                  loader's leftHeight)
 * @param rightRise the same over the food, a mount's hearts and the air (rightHeight)
 * @param name      the width of the held item's name, shown or faded; 0 for none
 * @param nameRise  from the screen's bottom to the name's top
 */
public record BottomBars(int leftRise, int rightRise, int name, int nameRise) {
    // the experience bar's top, there with no hearts too (a mount's jump, 26.2's locator)
    private static final int BAR_TOP = 29;
    // the backdrop the game may put behind the item's name
    private static final int NAME_PAD = 2;

    /**
     * From the screen's bottom to the top of the highest of them: what stands in the middle of the screen (the ammo
     * menu's caption) ends over it. {@code named}: the held item's name is shown now.
     */
    public int top(boolean named) {
        // the loader counts a pixel between the rows into their height
        int rows = Math.max(Math.max(leftRise, rightRise) - 10, BAR_TOP);
        return named && name > 0 ? Math.max(rows, nameRise + NAME_PAD) : rows;
    }

    /** from the bottom to the name's top as the game works it out; {@code rise}: the taller of the rows, 0 where it does not look at them */
    public static int nameRise(int rise, boolean hearts) {
        return Math.max(rise, 59) - (hearts ? 0 : 14);
    }
}
