package acup.gunfeel.crosshair;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class CrosshairFrameTest {
    static final class Drawing implements CrosshairFrame.Fill {
        int width, height;
        final List<Integer> log = new ArrayList<>();
        @Override public int width() { log.add(-1); return width; }
        @Override public int height() { log.add(-2); return height; }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) {
            log.add(x0); log.add(y0); log.add(x1); log.add(y1); log.add(color);
        }
    }

    @Test
    @Timeout(10)
    void frameSequencesMatchHead() {
        Random random = new Random(810253);
        float[] floats = {0F, -0F, 0.02F, 1F, -1F, 10F, Float.NaN, Float.intBitsToFloat(0x7fa12345), Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};
        long[] durations = {0, -1, 1, 16_666_667L, 100_000_000L, 500_000_000L, 500_000_001L, Long.MAX_VALUE};
        Object[] items = {new Object(), new Object(), new Object()};
        for (int run = 0; run < 15; run++) {
            CrosshairFrameOld old = new CrosshairFrameOld();
            CrosshairGap.Gap gap = new CrosshairGap.Gap();
            CrosshairFrame frame = new CrosshairFrame(gap);
            long now = 0;
            Drawing a = new Drawing(), b = new Drawing();
            for (int i = 0; i < 700; i++) {
                float kick = floats[random.nextInt(floats.length)];
                if (kick != 0F) { old.GAP.shot(kick); gap.shot(kick); }
                now += durations[random.nextInt(durations.length)];
                Object item = items[random.nextInt(items.length)];
                CrosshairStyle style = CrosshairStyle.values()[random.nextInt(5)];
                float spread = floats[random.nextInt(floats.length)], aim = floats[random.nextInt(floats.length)];
                boolean none = random.nextInt(5) == 0;
                a.width = b.width = random.nextInt(2000);
                a.height = b.height = random.nextInt(2000);
                old.render(item, now, style, spread, none, aim, a);
                if (frame.resetNeeded(item, now)) { frame.resetGap(); frame.start(item, now); }
                int g = frame.step(style, spread, frame.elapsed(now));
                frame.take(frame.took);
                if (!none && frame.lines(aim)) frame.draw(style, g, b);
                assertEquals(a.log, b.log, "run " + run + " frame " + i);
                assertEquals(old.lastGap, frame.lastGap);
                assertEquals(old.lastStyle, frame.lastStyle);
                assertEquals(Float.floatToIntBits(old.lastSpread), Float.floatToIntBits(frame.lastSpread));
                assertEquals(Double.doubleToLongBits(old.GAP.gap), Double.doubleToLongBits(gap.gap));
                assertEquals(Double.doubleToLongBits(old.GAP.jump), Double.doubleToLongBits(gap.jump));
                assertEquals(old.took, frame.took); assertEquals(old.drawn, frame.drawn);
                a.log.clear(); b.log.clear();
            }
        }
    }

    @Test
    void gapAcceptsTheOldNanAndNegativeTimeInputs() {
        CrosshairFrameOld.Gap a = new CrosshairFrameOld.Gap();
        CrosshairGap.Gap b = new CrosshairGap.Gap();
        double[] edges = {Double.NaN, Double.NEGATIVE_INFINITY, -1, -0.0, 0, 0.1, Double.POSITIVE_INFINITY};
        for (double dt : edges) for (double spread : edges) {
            assertEquals(a.step(4, spread, dt), b.step(4, spread, dt));
            assertEquals(Double.doubleToLongBits(a.gap), Double.doubleToLongBits(b.gap));
            assertEquals(Double.doubleToLongBits(a.jump), Double.doubleToLongBits(b.jump));
        }
    }

    @Test
    void cacheUsesIdentityAndTheStrictOneSecondBoundary() {
        CrosshairFrame.StyleCache cache = new CrosshairFrame.StyleCache();
        CrosshairFrameOld.StyleCacheOld old = new CrosshairFrameOld.StyleCacheOld();
        Object[] keys = {new String("same"), new String("same"), null};
        long now = 0;
        Random random = new Random(98234);
        long[] jumps = {0, 1, 1_000_000_000L, 1_000_000_001L, -1, Long.MAX_VALUE};
        for (int i = 0; i < 5000; i++) {
            Object item = keys[random.nextInt(keys.length)];
            now += jumps[random.nextInt(jumps.length)];
            boolean miss = old.miss(item, now);
            assertEquals(miss, cache.miss(item, now));
            if (miss) old.styled = cache.styled = random.nextBoolean() ? null : CrosshairStyle.values()[random.nextInt(5)];
            assertEquals(old.styled, cache.styled);
        }
    }
}
