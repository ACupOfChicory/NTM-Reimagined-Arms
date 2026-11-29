package acup.gunfeel.crosshair;

public final class CrosshairGap {
    private CrosshairGap() {
    }

    public static final float MAX_SPREAD = 20F, SPEED = 20F, SHOT_JUMP = 2.0F, PIXELS_PER_INACCURACY = 0.8F;
    // TaCZ's bullets leave as vanilla's arrows do: off by a triangular share of 0.0172275 × inaccuracy on each axis, its
    // spread (standard deviation) that over √6. NTM's bullets: off by a normal share of the spread on each axis.
    public static final double INACCURACY_SPREAD = 0.0172275 / Math.sqrt(6);
    // TaCZ's colour: a pale yellow at 0.9, the shadow black at a half
    public static final int SHADOW = 0x80000000, COLOR = 0xE6FFFFCC;

    /** the gap and the jump; NaN before the first frame */
    public static class Gap {
        public double gap = Double.NaN, jump;

        /**
         * a frame {@code dt} seconds on, the spread as TaCZ's inaccuracy; the gap in whole GUI pixels, at least 1. The
         * jump dies away as e^(-20 t) and the gap follows the base and spread plus the jump at the same rate: worked out
         * exactly over the frame (the gap's lead u goes as (u + 20·jump·t)·e^(-20 t)), so the same at any frame rate
         */
        public int step(int base, double inaccuracy, double dt) {
            dt = Math.min(Math.max(dt, 0), 0.1);
            double k = Math.exp(-SPEED * dt);
            double target = base + Math.min(Math.max(inaccuracy * PIXELS_PER_INACCURACY, 0), MAX_SPREAD);
            if (!Double.isFinite(gap)) gap = target + jump;
            gap = target + (gap - target + SPEED * jump * dt) * k;
            jump *= k;
            if (jump < 0.05) jump = 0;
            return (int) Math.max(1, Math.round(gap));
        }

        /** from scratch: no gap to ease from, no jump */
        public void reset() {
            gap = Double.NaN;
            jump = 0;
        }

        /** a shot whose upward kick is {@code kick} degrees */
        public void shot(float kick) {
            jump = Math.min(Math.max(jump + Math.max(1F, Math.abs(kick) * 5F) * SHOT_JUMP, 0), MAX_SPREAD);
        }
    }
    /** the spread as TaCZ's inaccuracy for the same scatter */
    public static double inaccuracy(float spread) {
        return spread / INACCURACY_SPREAD;
    }

    /** the GUI pixel the crosshair stands on: vanilla's, the left (upper) of the two middle ones */
    public static int centre(int size) {
        return (size - 1) / 2;
    }
}
