package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.sun.management.ThreadMXBean;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import acup.gunfeel.RadialLooksSameTest.Case;
import acup.gunfeel.RadialLooksSameTest.Entries;
import acup.gunfeel.RadialLooksSameTest.RecordingCanvas;

class RadialAllocTest {
    private static final ThreadMXBean BEAN = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static volatile Object escaped;
    private static volatile int consumed;

    private static long allocated(Runnable frame) {
        assertTrue(BEAN.isThreadAllocatedMemorySupported());
        BEAN.setThreadAllocatedMemoryEnabled(true);
        for (int i = 0; i < 200; i++) frame.run();
        long thread = Thread.currentThread().threadId();
        long start = BEAN.getThreadAllocatedBytes(thread);
        for (int i = 0; i < 1000; i++) frame.run();
        return BEAN.getThreadAllocatedBytes(thread) - start;
    }

    @Test
    void settledFrames() throws Exception {
        StringBuilder table = new StringBuilder("style n GL old_bytes/frame new_bytes/frame\n");
        StringBuilder failures = new StringBuilder();
        List<Workload> workloads = new ArrayList<>();
        for (String style : new String[] {"steel", "petals", "bubbles", "ntm", "glass", "arc"}) {
            for (int n : new int[] {3, 16}) for (boolean gl : new boolean[] {false, true}) {
                float[] h = new float[n];
                h[0] = 1;
                Case c = new Case(style, n, 0, n - 1, 2000, h, 1, gl ? 1 : 0, 0xFF8C1A, false, 0,
                        RadialLooksSameTest.stats(n));
                QuietCanvas old = new QuietCanvas(false), now = new QuietCanvas(true);
                Entries oldEntries = new Entries(c, old), entries = new Entries(c, now);
                RadialLooks.Frame f = new RadialLooks.Frame();
                f.open();
                Runnable before = () -> RadialMenuOld.draw(c, old, oldEntries.items);
                Runnable after = () -> {
                    RadialLooksSameTest.setup(f, c, now, entries);
                    RadialLooks.draw(f, style, 427.5F, 240);
                };
                workloads.add(new Workload(style, n, gl, before, after));
            }
        }
        // Warm up the shared style, GL and string paths in the JVM before measuring.
        // Each measurement then warms up for 200 frames and measures exactly 1000 frames.
        for (Workload work : workloads) for (int i = 0; i < 200; i++) {
            work.before.run();
            work.after.run();
        }
        Workload first = workloads.getFirst();
        for (int i = 0; i < 1000; i++) {
            first.before.run();
            first.after.run();
        }
        for (Workload work : workloads) {
            long oldBytes = allocated(work.before), newBytes = Long.MAX_VALUE;
            StringBuilder windows = new StringBuilder();
            // A zero window tolerates one-off JVM noise but still rejects allocations in every frame.
            // Keep the old path's single measurement; only the new path gets up to three windows.
            for (int window = 0; window < 3; window++) {
                long bytes = allocated(work.after);
                if (window > 0) windows.append('/');
                windows.append(bytes / 1000.0);
                newBytes = Math.min(newBytes, bytes);
                if (bytes == 0) break;
            }
            String row = work.style + " " + work.n + " " + work.gl + " " + oldBytes / 1000.0 + " " + windows;
            table.append(row).append('\n');
            if (newBytes > oldBytes || (!work.style.equals("petals") && !work.style.equals("glass") && newBytes != 0)) {
                failures.append(row).append('\n');
            }
        }
        GuiGraphicsExtractor g = extractor();
        GuiShapes reused = new GuiShapes(g);
        Runnable reset = () -> {
            reused.reset(g);
            geometry(reused);
            escaped = reused.bounds();
        };
        Runnable fresh = () -> {
            GuiShapes mesh = new GuiShapes(g);
            geometry(mesh);
            escaped = mesh;
            escaped = mesh.bounds();
        };
        long freshBytes = allocated(fresh), resetBytes = allocated(reset);
        table.append("GuiShapes reset+bounds vs new+bounds ").append(freshBytes / 1000.0).append(' ')
                .append(resetBytes / 1000.0).append('\n');
        Files.createDirectories(Path.of("build"));
        Files.writeString(Path.of("build/radial-alloc.txt"), table);
        System.out.print(table);
        assertEquals(0, resetBytes, "GuiShapes reset+bounds");
        assertTrue(resetBytes <= freshBytes);
        assertTrue(failures.isEmpty(), () -> "Allocations:\n" + failures);
    }

    private record Workload(String style, int n, boolean gl, Runnable before, Runnable after) { }

    @Test
    void resetRestoresGeometryAndFeatherWithoutShrinking() throws Exception {
        GuiGraphicsExtractor g = extractor();
        GuiShapes mesh = new GuiShapes(g);
        mesh.ring(0, 0, 20, 60, -1, -1);
        float[] xy = mesh.xy;
        int[] col = mesh.col;
        mesh.feather = 4;
        g.pose().translate(17, -13).rotate(.33F).scale(-1.25F, 2.5F);
        mesh.reset(g);
        assertEquals(0, mesh.n);
        assertEquals(Float.MAX_VALUE, mesh.minX);
        assertEquals(Float.MAX_VALUE, mesh.minY);
        assertEquals(-Float.MAX_VALUE, mesh.maxX);
        assertEquals(-Float.MAX_VALUE, mesh.maxY);
        assertEquals(.5F, mesh.feather);
        assertSame(xy, mesh.xy);
        assertSame(col, mesh.col);
        assertEquals(new ScreenRectangle(0, 0, 0, 0), mesh.bounds());
        assertSame(mesh.bounds(), mesh.bounds());
        geometry(mesh);
        assertEquals(reference(g, mesh), mesh.bounds());
        assertSame(mesh.bounds(), mesh.bounds());
    }

    @Test
    void boundsMatchJomlWithAllFourCorners() throws Exception {
        GuiGraphicsExtractor g = extractor();
        GuiShapes mesh = new GuiShapes(g);
        Random random = new Random(261121);
        for (int i = 0; i < 10000; i++) {
            g.pose().identity().translate(random.nextFloat() * 400 - 200, random.nextFloat() * 400 - 200)
                    .rotate(random.nextFloat() * 7).scale(random.nextFloat() * 4 - 2, random.nextFloat() * 4 - 2);
            mesh.reset(g);
            mesh.quad(-random.nextFloat() * 90, -random.nextFloat() * 90, -1,
                    random.nextFloat() * 90, -random.nextFloat() * 90, -1,
                    random.nextFloat() * 90, random.nextFloat() * 90, -1,
                    -random.nextFloat() * 90, random.nextFloat() * 90, -1);
            assertEquals(reference(g, mesh), mesh.bounds(), "transform " + i);
        }
    }

    private static ScreenRectangle reference(GuiGraphicsExtractor g, GuiShapes mesh) {
        Vector2f a = g.pose().transformPosition(mesh.minX, mesh.minY, new Vector2f());
        Vector2f b = g.pose().transformPosition(mesh.maxX, mesh.maxY, new Vector2f());
        Vector2f c = g.pose().transformPosition(mesh.minX, mesh.maxY, new Vector2f());
        Vector2f d = g.pose().transformPosition(mesh.maxX, mesh.minY, new Vector2f());
        float x0 = Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x));
        float y0 = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y));
        float x1 = Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x));
        float y1 = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));
        return new ScreenRectangle((int) Math.floor(x0), (int) Math.floor(y0), (int) Math.ceil(x1 - x0) + 1,
                (int) Math.ceil(y1 - y0) + 1);
    }

    private static void geometry(GuiShapes mesh) {
        mesh.quad(-13.5F, -7.25F, -1, 18.75F, -7.25F, -1, 18.75F, 11.5F, -1, -13.5F, 11.5F, -1);
    }

    // Only pose is read: no Minecraft instance, graphics device, window or game resources.
    private static GuiGraphicsExtractor extractor() throws Exception {
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        GuiGraphicsExtractor g = (GuiGraphicsExtractor) ((sun.misc.Unsafe) field.get(null)).allocateInstance(GuiGraphicsExtractor.class);
        Field pose = GuiGraphicsExtractor.class.getDeclaredField("pose");
        pose.setAccessible(true);
        pose.set(g, new Matrix3x2fStack(8));
        return g;
    }

    // The measured canvas has no log, streams, varargs or formatting. Real 26.2 meshes escape.
    private static final class QuietCanvas extends RecordingCanvas {
        final GuiGraphicsExtractor g;
        final GuiShapes[] shapes;
        final boolean reuse;
        int next;

        QuietCanvas(boolean reuse) throws Exception {
            this.reuse = reuse;
            g = extractor();
            shapes = new GuiShapes[] {new GuiShapes(g), new GuiShapes(g)};
        }

        @Override public ShapeMesh mesh() {
            GuiShapes mesh = reuse ? shapes[next++] : new GuiShapes(g);
            if (reuse) mesh.reset(g);
            return mesh;
        }

        @Override public void shapes(ShapeMesh mesh) {
            escaped = mesh;
            escaped = ((GuiShapes) mesh).bounds();
            consumed = mesh.n;
        }

        @Override public void begin(float x, float y, float scale, boolean blur) {
            next = 0;
            g.pose().pushMatrix().translate(x, y).scale(scale);
        }

        @Override public void end() { g.pose().popMatrix(); }
        @Override public void icon(int i, float x, float y, float scale) { items.get(i).ammoStack(); }
        @Override void recordIcon(int i, float x, float y, float scale) { }
        @Override public void text(String s, float x, float y, int color, float scale, int left) { }
        @Override public void fill(int x, int y, int x1, int y1, int color) { }
        @Override public int width(String s) {
            int width = 0;
            for (int i = 0; i < s.length(); i++) width += 3 + s.charAt(i) % 7;
            return width;
        }
        @Override public String tr(String key) { return key; }
    }
}
