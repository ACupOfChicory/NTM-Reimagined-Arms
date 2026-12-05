package acup.gunfeel.crosshair;

// HEAD's gap and frame arithmetic; game values are inputs at their old boundaries.
final class CrosshairFrameOld {
    public static final float MAX_SPREAD = 20F, SPEED = 20F, SHOT_JUMP = 2.0F, PIXELS_PER_INACCURACY = 0.8F;
    // TaCZ's bullets leave as vanilla's arrows do: off by a triangular share of 0.0172275 × inaccuracy on each axis, its
    // spread (standard deviation) that over √6. NTM's bullets: off by a normal share of the spread on each axis.
    public static final double INACCURACY_SPREAD = 0.0172275 / Math.sqrt(6);
    // TaCZ's colour: a pale yellow at 0.9, the shadow black at a half
    private static final int SHADOW = 0x80000000, COLOR = 0xE6FFFFCC;

    /** the gap and the jump; NaN before the first frame */
    public static final class Gap {
        double gap = Double.NaN, jump;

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
        void reset() {
            gap = Double.NaN;
            jump = 0;
        }

        /** a shot whose upward kick is {@code kick} degrees */
        public void shot(float kick) {
            jump = Math.min(Math.max(jump + Math.max(1F, Math.abs(kick) * 5F) * SHOT_JUMP, 0), MAX_SPREAD);
        }
    }

    final Gap GAP = new Gap();
    long lastNanos;
    Object drawnItem;
    int lastGap, took, drawn;
    CrosshairStyle lastStyle;
    float lastSpread;

    static double inaccuracy(float spread) { return spread / INACCURACY_SPREAD; }
    static int centre(int size) { return (size - 1) / 2; }

    static final class StyleCacheOld {
        private Object styledItem;
        private long styledAt;
        CrosshairStyle styled;

        boolean miss(Object item, long now) {
            // the class looked up once a second at most (the gun editor may change the kick preset)
            if (item != styledItem || now - styledAt > 1_000_000_000L) {
                styledItem = item;
                styledAt = now;
                return true;
            }
            return false;
        }
    }

    boolean render(Object item, long now, CrosshairStyle style, float spread, boolean none, float aim, CrosshairFrame.Fill g) {
        // another gun, or none drawn for a while: from scratch, no jump kept from before
        if (item != drawnItem || now - lastNanos > 500_000_000L) {
            GAP.reset();
            drawnItem = item;
            lastNanos = now;
        }
        double dt = (now - lastNanos) / 1e9;
        lastNanos = now;
        int gap = GAP.step(style.base, Float.isNaN(spread) ? 0 : inaccuracy(spread), dt);
        lastGap = gap;
        lastStyle = style;
        lastSpread = spread;
        took++;
        if (none) return true;
        float fade = 1F - Math.min(Math.max(aim, 0F), 1F);
        if (fade <= 0F) return true;
        int line = (int) ((COLOR >>> 24) * fade) << 24 | COLOR & 0xFFFFFF, shadow = (int) ((SHADOW >>> 24) * fade) << 24;
        drawn++;
        int x = centre(g.width()), y = centre(g.height());
        for (int[] r : style.rects(x + 1, y + 1, gap)) g.fill(r[0], r[1], r[2], r[3], shadow);
        for (int[] r : style.rects(x, y, gap)) g.fill(r[0], r[1], r[2], r[3], line);
        return true;
    }
}
