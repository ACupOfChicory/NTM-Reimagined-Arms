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

    // The least of up to WINDOWS windows of 1000 frames, stopping at the first that allocates nothing: a one-off JIT, GC
    // or background allocation in a window under load (bravo 2026-11-22: 264 bytes once, at 5 GB free with stands
    // running) does not fail it, an allocation in every frame (at least 1000 bytes a window) still does in each.
    static final int WINDOWS = 5;

    private static long settled(Runnable frame, StringBuilder windows) {
        long least = Long.MAX_VALUE;
        for (int window = 0; window < WINDOWS; window++) {
            long bytes = allocated(frame);
            if (window > 0) windows.append('/');
            windows.append(bytes / 1000.0);
            least = Math.min(least, bytes);
            if (bytes == 0) break;
        }
        return least;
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
            long oldBytes = allocated(work.before);
            StringBuilder windows = new StringBuilder();
            // Keep the old path's single measurement; only the new path is settled.
            long newBytes = settled(work.after, windows);
            String row = work.style + " " + work.n + " " + work.gl + " " + oldBytes / 1000.0 + " " + windows;
            table.append(row).append('\n');
            if (newBytes != 0) {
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
        StringBuilder resetWindows = new StringBuilder();
        long freshBytes = allocated(fresh), resetBytes = settled(reset, resetWindows);
        table.append("GuiShapes reset+bounds vs new+bounds ").append(freshBytes / 1000.0).append(' ')
                .append(resetWindows).append('\n');
        Files.createDirectories(Path.of("build"));
        Files.writeString(Path.of("build/radial-alloc.txt"), table);
        System.out.print(table);
        assertEquals(0, resetBytes, "GuiShapes reset+bounds");
        assertTrue(resetBytes <= freshBytes);
        assertTrue(failures.isEmpty(), () -> "Allocations:\n" + failures);
    }

    // the measure itself: a one-off allocation inside the first window (as bravo's 264 bytes) settles to 0 in the next,
    // one in every frame shows in every window
    @Test
    void settledForgivesAOneOffNotEveryFrame() {
        int[] calls = {0};
        long once = settled(() -> {
            if (++calls[0] == 700) escaped = new byte[256];
        }, new StringBuilder());
        assertEquals(0, once);
        StringBuilder windows = new StringBuilder();
        long every = settled(() -> escaped = new byte[16], windows);
        assertTrue(every >= 1000 * 16, windows.toString());
        assertEquals(WINDOWS, windows.toString().split("/").length);
    }

    private record Workload(String style, int n, boolean gl, Runnable before, Runnable after) { }

    @Test
    void petalScratchIsSharedUntilFirstUseAndSurvivesReset() throws Exception {
        GuiGraphicsExtractor g = extractor();
        Field noneField = ShapeMesh.class.getDeclaredField("NONE");
        noneField.setAccessible(true);
        float[] none = (float[]) noneField.get(null);
        assertEquals(0, none.length);
        Field[] scratch = new Field[4];
        String[] names = {"petalEdge", "petalAcc", "petalOut", "petalIn"};
        for (int i = 0; i < names.length; i++) {
            scratch[i] = ShapeMesh.class.getDeclaredField(names[i]);
            scratch[i].setAccessible(true);
        }
        for (ShapeMesh mesh : new ShapeMesh[] {new ShapeMesh(), new GuiShapes(g)}) {
            assertScratch(mesh, scratch, new float[][] {none, none, none, none});
            Runnable[] shapes = {
                    () -> mesh.quad(0, 0, -1, 10, 0, -1, 10, 10, -1, 0, 10, -1),
                    () -> mesh.line(0, 0, 10, 10, 2, -1),
                    () -> mesh.sector(0, 0, 10, 20, 0, 1, -1, -1),
                    () -> mesh.ring(0, 0, 10, 20, -1, -1),
                    () -> mesh.disc(0, 0, 20, -1, -1)
            };
            for (Runnable shape : shapes) {
                shape.run();
                if (mesh instanceof GuiShapes gui) gui.bounds();
                assertScratch(mesh, scratch, new float[][] {none, none, none, none});
            }
            reset(mesh, g);
            assertScratch(mesh, scratch, new float[][] {none, none, none, none});
            float[][] previous = {none, none, none, none};
            for (float radius : new float[] {20, 200}) {
                mesh.petal(0, 0, 10, radius, 0, 1, 0, 0, -1, -1);
                float[][] grown = new float[4][];
                for (int i = 0; i < scratch.length; i++) {
                    grown[i] = (float[]) scratch[i].get(mesh);
                    assertTrue(grown[i].length > previous[i].length, scratch[i].getName());
                }
                reset(mesh, g);
                assertScratch(mesh, scratch, grown);
                previous = grown;
            }
        }
    }

    private static void reset(ShapeMesh mesh, GuiGraphicsExtractor g) {
        if (mesh instanceof GuiShapes gui) gui.reset(g);
        else mesh.reset();
    }

    private static void assertScratch(ShapeMesh mesh, Field[] fields, float[][] expected) throws Exception {
        for (int i = 0; i < fields.length; i++) {
            assertSame(expected[i], fields[i].get(mesh), fields[i].getName());
        }
    }

    @Test
    void shockHudFrameAllocations() throws Exception {
        GuiGraphicsExtractor g = extractor();
        // Match the fresh ShockHud mesh workload without allocating arc coordinates or touching the GPU.
        Runnable frame = () -> {
            GuiShapes mesh = new GuiShapes(g);
            for (int i = 0; i < 64; i++) mesh.line(i, 0, i + 1, 10, 1, -1);
            for (int i = 0; i < 4; i++) geometry(mesh);
            escaped = mesh;
            escaped = mesh.bounds();
            consumed = mesh.n;
        };
        long bytes = allocated(frame);
        System.out.println("ShockHud new GuiShapes + 64 line + 4 quad + bounds bytes/frame=" + bytes / 1000.0);
    }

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
