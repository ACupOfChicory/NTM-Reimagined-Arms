package acup.gunfeel;

import java.util.Arrays;
import java.util.List;

/**
 * Which of NTM's spent casings get their body drawn this frame (CasingCull): those in view within FAR blocks (nearer at
 * the low quality steps), at most
 * `max` of them, the nearest (-1 no limit). Places are relative to the camera, as the casing's pose holds them (floats).
 * Where a casing lies and whether a place is in view is the game's (Staff). I a casing as NTM keeps it.
 */
public final class CasingLimits<I> {
    /** past this a casing (a tenth of a block) is under a pixel */
    public static final double FAR = 48;

    public interface Staff<I> {
        /** false: a casing the game cannot read (NTM's casings are drawn as they are) */
        boolean known(I casing);
        float x(I casing);
        float y(I casing);
        float z(I casing);
        /** a casing's box at this place, relative to the camera, is in view */
        boolean inView(float x, float y, float z);
    }

    private final Staff<I> w;
    // FAR² at the quality step of the frame
    private double far2 = FAR * FAR;
    private double limit2;
    private int left;
    private int drawn, alive;
    private double[] d2 = new double[256];

    public CasingLimits(Staff<I> staff) {
        this.w = staff;
    }

    /**
     * The frame's limit, before NTM's casings go to the renderer: false when one of them cannot be read (then nothing
     * of this frame is kept and every body is drawn)
     */
    public boolean begin(List<? extends I> instances, int max) {
        far();
        int n = 0;
        if (d2.length < instances.size()) d2 = new double[instances.size() * 2];
        if (max >= 0 && instances.size() > max) {
            for (I o : instances) {
                if (!w.known(o)) return false;
                float x = w.x(o), y = w.y(o), z = w.z(o);
                double d = distance2(x, y, z);
                if (d <= far2 && w.inView(x, y, z)) d2[n++] = d;
            }
        }
        set(n, max, instances.size());
        return true;
    }

    /**
     * The same for casings NTM keeps in arrays, not one object each: their places three floats a casing, all of them
     * readable (Staff.known, x, y, z are not asked)
     */
    public void begin(float[] places, int size, int max) {
        far();
        int n = 0;
        if (d2.length < size) d2 = new double[size * 2];
        if (max >= 0 && size > max) {
            for (int i = 0; i < size; i++) {
                float x = places[i * 3], y = places[i * 3 + 1], z = places[i * 3 + 2];
                double d = distance2(x, y, z);
                if (d <= far2 && w.inView(x, y, z)) d2[n++] = d;
            }
        }
        set(n, max, size);
    }

    private void far() {
        double far = QualityTable.CASING_FAR.now();
        far2 = far * far;
    }

    private void set(int n, int max, int size) {
        limit2 = Math.min(far2, nearest(d2, n, max));
        left = max < 0 ? Integer.MAX_VALUE : max;
        alive = size;
        drawn = 0;
    }

    /** whether a casing's body at this place is drawn (counted when it is) */
    public boolean body(float x, float y, float z) {
        if (distance2(x, y, z) > limit2 || left <= 0 || !w.inView(x, y, z)) return false;
        left--;
        drawn++;
        return true;
    }

    /** bodies drawn in the last frame, of how many (the stands' count) */
    public int drawn() {
        return drawn;
    }

    public int alive() {
        return alive;
    }

    public static double distance2(float x, float y, float z) {
        return (double) x * x + (double) y * y + (double) z * z;
    }

    /**
     * the squared distance within which the nearest max of these n lie: all of them with max below 0 or no more than
     * max of them, none with max 0
     */
    public static double nearest(double[] d2, int n, int max) {
        if (max < 0 || n <= max) return Double.MAX_VALUE;
        if (max == 0) return -1;
        double[] s = Arrays.copyOf(d2, n);
        Arrays.sort(s);
        return s[max - 1];
    }
}
