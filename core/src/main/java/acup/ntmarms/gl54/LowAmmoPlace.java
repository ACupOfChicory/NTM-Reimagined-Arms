package acup.ntmarms.gl54;

/**
 * Where the GL-54's LOW AMMO stands in the corner HUD, in GUI pixels. Under the gun's picture as long as the hotbar does
 * not reach it. In a narrow window (427 wide: 1280 x 720 at scale 3) the hotbar would lie over it: there it goes over the
 * gun's picture, and over whatever of the game's bars and the held item's name is higher still.
 */
public final class LowAmmoPlace {
    /** a line of the game's font with its shadow */
    public static final int LINE = 9;
    /** the hotbar's right end from the screen's middle, the frame of the last slot with it */
    public static final int HOTBAR = 92;
    /** the same with the second hand's slot on the right (its owner's main hand is the left), with the attack indicator there */
    public static final int OFFHAND = 120, INDICATOR = 115;
    // half of the hotbar's and the bars' width; the hotbar's height with the chosen slot's frame, or the second hand's slot
    private static final int HALF = 91, HOTBAR_TOP = 23;
    // the experience bar's top, there with no hearts too (a mount's jump, 26.2's locator)
    private static final int BAR_TOP = 29;
    // the backdrop the game may put behind the item's name
    private static final int NAME_PAD = 2;

    private LowAmmoPlace() {
    }

    /**
     * What the game draws at the bottom of the screen this frame.
     *
     * @param right     the hotbar's right end from the middle ({@link #HOTBAR}, {@link #OFFHAND}, {@link #INDICATOR})
     * @param leftRise  from the screen's bottom to where the next row over the hearts and the armour would start (the
     *                  loader's leftHeight)
     * @param rightRise the same over the food, a mount's hearts and the air (rightHeight)
     * @param name      the width of the held item's name, shown or faded: the line is not to jump as it fades; 0 for none
     * @param nameRise  from the screen's bottom to the name's top
     */
    public record Bars(int width, int height, int right, int leftRise, int rightRise, int name, int nameRise) {
        /**
         * From the screen's bottom to the top of the highest of them: what stands in the middle of the screen (the ammo
         * menu's caption) ends over it. {@code named}: the held item's name is shown now.
         */
        public int top(boolean named) {
            int rows = Math.max(Math.max(leftRise, rightRise) - 10, BAR_TOP);
            return named && name > 0 ? Math.max(rows, nameRise + NAME_PAD) : rows;
        }
    }

    /** from the bottom to the name's top as the game works it out; {@code rise}: the taller of the rows, 0 where it does not look at them */
    public static int nameRise(int rise, boolean hearts) {
        return Math.max(rise, 59) - (hearts ? 0 : 14);
    }

    /**
     * The line's top. {@code x0} to {@code x1}: its width; {@code under}: its place under the gun's picture; {@code over}:
     * the lowest one over it.
     */
    public static int y(int x0, int x1, int under, int over, Bars b) {
        int mid = b.width / 2;
        if (!hit(x0, x1, under, mid - HALF, mid + b.right, b.height - HOTBAR_TOP, b.height)) return under;
        int y = over;
        // the loader counts a pixel between the rows into their height
        int left = b.height - Math.max(b.leftRise - 10, BAR_TOP), right = b.height - Math.max(b.rightRise - 10, BAR_TOP);
        if (hit(x0, x1, y, mid - HALF, mid, left, b.height)) y = left - 1 - LINE;
        if (hit(x0, x1, y, mid, mid + HALF, right, b.height)) y = right - 1 - LINE;
        int name = b.height - b.nameRise, half = b.name / 2 + 1 + NAME_PAD;
        // over the name, not under it: the rows are there
        if (b.name > 0 && hit(x0, x1, y, mid - half, mid + half, name - NAME_PAD, name + LINE + NAME_PAD)) y = name - NAME_PAD - 1 - LINE;
        return y;
    }

    private static boolean hit(int x0, int x1, int y, int bx0, int bx1, int by0, int by1) {
        return x0 < bx1 && bx0 < x1 && y < by1 && by0 < y + LINE;
    }
}
