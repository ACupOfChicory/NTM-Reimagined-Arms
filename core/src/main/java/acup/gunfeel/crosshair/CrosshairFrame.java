package acup.gunfeel.crosshair;

public final class CrosshairFrame {
    private final CrosshairGap.Gap gap;
    private long lastNanos;
    private Object drawnItem;
    public int lastGap, took, drawn;
    public CrosshairStyle lastStyle;
    public float lastSpread;
    private int line, shadow;

    public interface Fill {
        int width();
        int height();
        void fill(int x0, int y0, int x1, int y1, int color);
    }

    public CrosshairFrame(CrosshairGap.Gap gap) {
        this.gap = gap;
    }

    public boolean resetNeeded(Object item, long now) {
        return item != drawnItem || now - lastNanos > 500_000_000L;
    }

    public void resetGap() {
        gap.reset();
    }

    public void start(Object item, long now) {
        drawnItem = item;
        lastNanos = now;
    }

    public double elapsed(long now) {
        double dt = (now - lastNanos) / 1e9;
        lastNanos = now;
        return dt;
    }

    public int step(CrosshairStyle style, float spread, double dt) {
        int g = gap.step(style.base, Float.isNaN(spread) ? 0 : CrosshairGap.inaccuracy(spread), dt);
        lastGap = g;
        lastStyle = style;
        lastSpread = spread;
        return g;
    }

    public boolean lines(float aim) {
        float fade = 1F - Math.min(Math.max(aim, 0F), 1F);
        if (fade <= 0F) return false;
        line = (int) ((CrosshairGap.COLOR >>> 24) * fade) << 24 | CrosshairGap.COLOR & 0xFFFFFF;
        shadow = (int) ((CrosshairGap.SHADOW >>> 24) * fade) << 24;
        drawn++;
        return true;
    }

    public int take(int previous) {
        took = previous;
        return ++took;
    }

    public void draw(CrosshairStyle style, int gap, Fill out) {
        int x = CrosshairGap.centre(out.width()), y = CrosshairGap.centre(out.height());
        for (int[] r : style.rects(x + 1, y + 1, gap)) out.fill(r[0], r[1], r[2], r[3], shadow);
        for (int[] r : style.rects(x, y, gap)) out.fill(r[0], r[1], r[2], r[3], line);
    }

    public static final class StyleCache {
        private Object styledItem;
        private long styledAt;
        public CrosshairStyle styled;

        public boolean miss(Object item, long now) {
            // the class looked up once a second at most (the gun editor may change the kick preset)
            if (item != styledItem || now - styledAt > 1_000_000_000L) {
                styledItem = item;
                styledAt = now;
                return true;
            }
            return false;
        }
    }
}
