package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;

// The stand's long frames, and what the render thread did in them: a daemon thread looks at the render thread every
// half millisecond once its frame has run past 3 ms, and keeps its stack; a frame of over 8 ms writes its stacks out
// (hitch.tsv: the run, its time, the frame, the samples and the commonest three stacks' leaves; hitch.collapsed: every
// sample, run;frame;... as flame graphs fold). What a first explosion loads (classes, shaders, textures, sounds) shows
// as its frames' stacks. Only in the stands that call frame(); nothing runs without them.
final class HitchSampler {
    private static final long FROM_NS = 3_000_000L, LONG_NS = 8_000_000L, EVERY_NS = 500_000L;
    private static final int DEPTH = 48;

    private static volatile Thread render;
    private static volatile long frameStart;
    private static final List<StackTraceElement[]> SAMPLES = new ArrayList<>();
    private static final List<String> ROWS = new ArrayList<>(List.of("run\tt_s\tframe_ms\tsamples\ttop"));
    private static final Map<String, Integer> COLLAPSED = new HashMap<>();
    private static Path dir;
    private static String lastLabel;

    private HitchSampler() {
    }

    /** RenderFrameEvent.Pre, on the render thread: the frame before this one closed. */
    static void frame(String dirName, long now, String label, double t) {
        if (render == null) start(dirName);
        long started = frameStart;
        List<StackTraceElement[]> taken;
        synchronized (SAMPLES) {
            taken = new ArrayList<>(SAMPLES);
            SAMPLES.clear();
            frameStart = now;
        }
        // the tables written when a run ends (writing them every long frame made frames long)
        if (!label.equals(lastLabel)) {
            if (lastLabel != null) write();
            lastLabel = label;
        }
        if (started == 0 || now - started < LONG_NS) return;
        Map<String, Integer> tops = new HashMap<>();
        for (StackTraceElement[] st : taken) {
            tops.merge(leaf(st), 1, Integer::sum);
            StringBuilder c = new StringBuilder(label.replace(';', ':'));
            for (int i = Math.min(st.length, DEPTH) - 1; i >= 0; i--) c.append(';').append(name(st[i]));
            COLLAPSED.merge(c.toString(), 1, Integer::sum);
        }
        StringBuilder top = new StringBuilder();
        tops.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(3)
                .forEach(e -> top.append(top.isEmpty() ? "" : " | ").append(e.getValue()).append("× ").append(e.getKey()));
        ROWS.add(String.format(Locale.ROOT, "%s\t%.2f\t%.1f\t%d\t%s", label, t, (now - started) / 1e6, taken.size(), top));
    }

    // the stack's innermost frames that are not the JDK's waiting or locking, eight of them, leaf first
    private static String leaf(StackTraceElement[] st) {
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (StackTraceElement e : st) {
            if (n == 0 && (e.getClassName().startsWith("jdk.internal.misc.Unsafe") || e.getClassName().startsWith("java.util.concurrent.locks"))) continue;
            b.append(n == 0 ? "" : " < ").append(name(e));
            if (++n == 8) break;
        }
        return b.toString();
    }

    private static String name(StackTraceElement e) {
        String c = e.getClassName();
        return c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName();
    }

    private static synchronized void start(String dirName) {
        if (render != null) return;
        dir = Path.of(dirName);
        render = Thread.currentThread();
        Thread t = new Thread(() -> {
            while (true) {
                LockSupport.parkNanos(EVERY_NS);
                long s = frameStart;
                if (s == 0 || System.nanoTime() - s < FROM_NS) continue;
                StackTraceElement[] st = render.getStackTrace();
                synchronized (SAMPLES) {
                    // still the same frame: a stack of the next one is not this one's
                    if (frameStart == s) SAMPLES.add(st);
                }
            }
        }, "ntmgunfeel-hitch-sampler");
        t.setDaemon(true);
        t.start();
    }

    private static void write() {
        try {
            Files.write(dir.resolve("hitch.tsv"), ROWS);
            List<String> c = new ArrayList<>();
            COLLAPSED.forEach((k, v) -> c.add(k + " " + v));
            Files.write(dir.resolve("hitch.collapsed"), c);
        } catch (Exception e) {
            GunFeel.LOGGER.warn("[particlestand] hitch: {}", e.toString());
        }
    }
}
