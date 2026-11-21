package acup.gunfeel.shock.client;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import acup.gunfeel.ShapeMesh;
import acup.gunfeel.host.render.GuiCanvas;

// The shock's client drawing and numbers in core (ShockArcs.draw, ShockGlitch, ShockView) against the old code (OldShock):
// the same calls with the same arguments, the same numbers bit for bit; a frame allocates nothing.
class ShockSameTest {
    // a mesh that writes down each quad and line with its arguments (bits)
    static final class Rec extends ShapeMesh {
        int[] log = new int[4096];
        int n;

        void put(int v) {
            if (n == log.length) log = Arrays.copyOf(log, n * 2);
            log[n++] = v;
        }

        void put(float v) {
            put(Float.floatToRawIntBits(v));
        }

        @Override
        public void quad(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
            put(1);
            put(x0); put(y0); put(c0); put(x1); put(y1); put(c1); put(x2); put(y2); put(c2); put(x3); put(y3); put(c3);
        }

        @Override
        public void line(float x0, float y0, float x1, float y1, float w, int c) {
            put(2);
            put(x0); put(y0); put(x1); put(y1); put(w); put(c);
        }

        int[] calls() {
            return Arrays.copyOf(log, n);
        }
    }

    // the core's canvas: one mesh, handed out once a draw and submitted once
    static class Canvas implements GuiCanvas {
        final Rec mesh = new Rec();
        int meshes, submitted;

        @Override public ShapeMesh mesh() {
            meshes++;
            mesh.n = 0;
            return mesh;
        }

        @Override public void shapes(ShapeMesh m) {
            assertSame(mesh, m);
            submitted++;
        }

        @Override public void begin(float cx, float cy, float scale, boolean blur) { throw new AssertionError(); }
        @Override public void end() { throw new AssertionError(); }
        @Override public void icon(int choice, float x, float y, float scale) { throw new AssertionError(); }
        @Override public void text(String s, float x, float y, int argb, float scale, int left) { throw new AssertionError(); }
        @Override public void fill(int x0, int y0, int x1, int y1, int argb) { throw new AssertionError(); }
        @Override public int width(String s) { throw new AssertionError(); }
        @Override public String tr(String key) { throw new AssertionError(); }
    }

    private static final float[] SCREENS = {427, 240, 480, 270, 640, 360, 960, 540, 320, 240, 2560, 1440, 1, 1, 17, 900};

    @Test void theArcsAsBefore() {
        SplittableRandom dice = new SplittableRandom(1);
        Canvas c = new Canvas();
        Rec old = new Rec();
        int lines = 0, nothing = 0;
        for (int i = 0; i < 50_000; i++) {
            int s = dice.nextInt(SCREENS.length / 2) * 2;
            float w = SCREENS[s], h = SCREENS[s + 1];
            if (i % 7 == 0) {
                w = 1 + dice.nextInt(3000);
                h = 1 + dice.nextInt(2000);
            }
            float k = i % 11 == 0 ? dice.nextInt(3) * 0.0006F : (float) dice.nextDouble(0, 1.3);
            long ticks = i % 13 == 0 ? dice.nextLong() : dice.nextLong(0, 10_000_000);
            long started = i % 17 == 0 ? dice.nextLong() : ticks - dice.nextLong(0, 200);
            old.n = 0;
            OldShock.arcs(old, w, h, k, ticks, started);
            ShockArcs.draw(c, w, h, k, ticks, started);
            assertArrayEquals(old.calls(), c.mesh.calls(), "w " + w + " h " + h + " k " + k + " ticks " + ticks + " started " + started);
            assertEquals(i + 1, c.meshes);
            assertEquals(i + 1, c.submitted);
            for (int j = 0; j < old.n; j += old.log[j] == 1 ? 13 : 7) if (old.log[j] == 2) lines++;
            if (k <= 0.001F) nothing++;
        }
        // most draws with discharges, some without
        assertTrue(lines > 2_000_000, "lines " + lines);
        assertTrue(nothing > 2_000, "without discharges " + nothing);
    }

    @Test void theArcIsTheOldArc() {
        for (long seed = 0; seed < 20_000; seed++) {
            float w = 100 + seed % 900, h = 80 + seed % 500;
            float[] p = new float[ShockArcs.POINTS];
            Random a = new Random(seed), b = new Random(seed);
            int n = ShockArcs.arc(b, w, h, p);
            assertArrayEquals(OldShock.arc(a, w, h), Arrays.copyOf(p, n));
            assertArrayEquals(OldShock.arc(new Random(seed), w, h), ShockArcs.arc(new Random(seed), w, h));
            assertEquals(a.nextLong(), b.nextLong());
        }
    }

    private static void seed(Object o, long seed) throws ReflectiveOperationException {
        var f = o.getClass().getDeclaredField("random");
        f.setAccessible(true);
        ((Random) f.get(o)).setSeed(seed);
    }

    @Test void theGlitchNumbersAsBefore() throws ReflectiveOperationException {
        SplittableRandom dice = new SplittableRandom(2);
        float[] out = new float[ShockGlitch.FLOATS];
        int frames = 0, pictures = 0;
        for (int run = 0; run < 2000; run++) {
            ShockGlitch now = new ShockGlitch();
            seed(now, run);
            OldShock.Glitch was = new OldShock.Glitch(new Random(run));
            long t = run % 5 == 0 ? dice.nextLong(0, Long.MAX_VALUE / 2) : dice.nextLong(0, 4_000_000_000_000L);
            int w = 1 + dice.nextInt(4000), h = dice.nextInt(3000);
            float seedBefore = Float.NaN;
            for (int f = 0; f < 100; f++) {
                t += dice.nextLong(0, 35_000_000);
                float strength = (float) dice.nextDouble(0, 1);
                now.frame(t, strength, w, h, out);
                float[] old = was.frame(t, strength, w, h);
                for (int i = 0; i < old.length; i++)
                    assertEquals(Float.floatToRawIntBits(old[i]), Float.floatToRawIntBits(out[i]), "run " + run + " frame " + f + " float " + i);
                if (Float.floatToRawIntBits(out[2]) != Float.floatToRawIntBits(seedBefore)) pictures++;
                seedBefore = out[2];
                frames++;
            }
        }
        assertEquals(200_000, frames);
        // a new picture every 40 to 110 ms of about 17 ms frames
        assertTrue(pictures > 20_000 && pictures < 100_000, "pictures " + pictures);
    }

    @Test void theViewAsBefore() throws ReflectiveOperationException {
        SplittableRandom dice = new SplittableRandom(3);
        float[] s = new float[3];
        for (int run = 0; run < 3000; run++) {
            ShockView now = new ShockView();
            seed(now, run);
            OldShock.View was = new OldShock.View(new Random(run));
            for (int shock = 0; shock < 3; shock++) {
                now.start();
                was.start();
                for (int f = 0; f < 50; f++) {
                    float t = f == 0 ? 0F : (float) (run % 9 == 0 ? dice.nextDouble(0, 1e6) : dice.nextDouble(0, 20));
                    float rate = (float) dice.nextDouble(0, 360), dt = (float) dice.nextDouble(0, 0.1);
                    for (int axis = 0; axis < 2; axis++)
                        assertEquals(Float.floatToRawIntBits(was.wave(axis, t)), Float.floatToRawIntBits(now.wave(axis, t)), "wave " + axis + " t " + t);
                    assertEquals(Float.floatToRawIntBits(was.yaw(rate, t, dt)), Float.floatToRawIntBits(now.yaw(rate, t, dt)));
                    assertEquals(Float.floatToRawIntBits(was.pitch(rate, t, dt)), Float.floatToRawIntBits(now.pitch(rate, t, dt)));
                    double ts = run % 7 == 0 ? dice.nextDouble(-1e9, 1e9) : dice.nextLong(0, 10_000_000) / 20.0 + dice.nextDouble() / 20.0;
                    float a = (float) dice.nextDouble(0, 5);
                    ShockView.shake(ts, a, s);
                    float[] old = OldShock.shake(ts, a);
                    for (int i = 0; i < 3; i++)
                        assertEquals(Float.floatToRawIntBits(old[i]), Float.floatToRawIntBits(s[i]), "shake " + i + " t " + ts);
                }
            }
        }
    }

    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
    static volatile float sink;

    // bytes a call, the least of five windows (a GC or a JIT compile in one window does not count)
    static double perCall(int n, Runnable call) {
        for (int i = 0; i < 20_000; i++) call.run();
        long tid = Thread.currentThread().threadId();
        double least = Double.MAX_VALUE;
        for (int w = 0; w < 5; w++) {
            long a = THREADS.getThreadAllocatedBytes(tid);
            for (int i = 0; i < n; i++) call.run();
            least = Math.min(least, (THREADS.getThreadAllocatedBytes(tid) - a) / (double) n);
        }
        return least;
    }

    // a frame of the core's: the arcs on a kept mesh, the glitch's numbers, the view's turn and shake. Before: a new
    // GuiShapes (its two arrays), a new Random and an array per discharge each frame of the arcs
    @Test void aFrameAllocatesNothing() {
        ShapeMesh kept = new ShapeMesh();
        GuiCanvas c = new Canvas() {
            @Override public ShapeMesh mesh() {
                kept.reset();
                return kept;
            }

            @Override public void shapes(ShapeMesh m) {
            }
        };
        long[] tick = {0};
        ShockGlitch glitch = new ShockGlitch();
        ShockView view = new ShockView();
        view.start();
        float[] info = new float[ShockGlitch.FLOATS], s = new float[3];
        double bytes = perCall(10_000, () -> {
            long t = tick[0]++;
            ShockArcs.draw(c, 640, 360, 1F, t, 5);
            glitch.frame(t * 16_000_000L, 0.8F, 1920, 1080, info);
            ShockView.shake(t / 20.0, 0.6F, s);
            sink = view.yaw(45F, t / 60F, 0.016F) + view.pitch(45F, t / 60F, 0.016F) + info[4] + s[2];
        });
        long[] t2 = {0};
        double before = perCall(10_000, () -> {
            ShapeMesh m = new ShapeMesh();
            OldShock.arcs(m, 640, 360, 1F, t2[0]++, 5);
            sink = m.feather;
        });
        System.out.println("shock frame bytes: arcs before " + before + ", core now " + bytes);
        assertEquals(0, bytes, "bytes a frame");
    }

    private static ClassNode node(Class<?> c) throws IOException {
        ClassNode node = new ClassNode();
        try (var in = c.getResourceAsStream("/" + c.getName().replace('.', '/') + ".class")) {
            new ClassReader(Objects.requireNonNull(in)).accept(node, ClassReader.SKIP_FRAMES);
        }
        return node;
    }

    private static MethodNode method(ClassNode n, String name, String descStart) {
        return n.methods.stream().filter(m -> m.name.equals(name) && m.desc.startsWith(descStart)).findFirst().orElseThrow(() -> new AssertionError(name));
    }

    private static void makesNothing(MethodNode m, String what) {
        for (AbstractInsnNode i : m.instructions) {
            assertNotEquals(Opcodes.NEW, i.getOpcode(), what + ": an object made per frame");
            assertNotEquals(Opcodes.INVOKEDYNAMIC, i.getOpcode(), what + ": a lambda made per frame");
            assertNotEquals(Opcodes.NEWARRAY, i.getOpcode(), what + ": an array made per frame");
            assertNotEquals(Opcodes.ANEWARRAY, i.getOpcode(), what + ": an array made per frame");
        }
    }

    private static List<String> calls(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions)
            if (i instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        return out;
    }

    // 26.2's side: the layer, the canvas's on and shapes, the view's turn and shake make nothing a frame; the canvas's
    // mesh makes its one GuiShapes only the first time and resets it each frame
    @Test void the262SideMakesNothing() throws IOException {
        ClassNode hud = node(ShockHud.class), canvas = node(ShockCanvas.class), client = node(ShockClient.class);
        makesNothing(method(hud, "arcs", "("), "ShockHud.arcs");
        makesNothing(method(canvas, "on", "("), "ShockCanvas.on");
        makesNothing(method(canvas, "shapes", "("), "ShockCanvas.shapes");
        makesNothing(method(client, "turn", "("), "ShockClient.turn");
        makesNothing(method(client, "shake", "("), "ShockClient.shake");
        List<String> mesh = calls(method(canvas, "mesh", "("));
        assertEquals(List.of("GuiShapes.<init>", "GuiShapes.reset"), mesh);
        assertEquals(List.of("GuiShapes.submit"), calls(method(canvas, "shapes", "(")));
        int news = 0;
        for (AbstractInsnNode i : method(canvas, "mesh", "(").instructions) if (i.getOpcode() == Opcodes.NEW) news++;
        assertEquals(1, news);
        // made once: the NEW behind a null check
        boolean once = false;
        for (AbstractInsnNode i : method(canvas, "mesh", "(").instructions) if (i.getOpcode() == Opcodes.IFNONNULL) once = true;
        assertTrue(once, "ShockCanvas.mesh makes its GuiShapes once");
        assertTrue(calls(method(hud, "arcs", "(")).contains("ShockArcs.draw"));
        // the glitch's clear colour: one kept vector, not a new one each frame
        makesNothingBut(method(hud, "draw", "()"), "org/joml/Vector4f");
    }

    // draw makes the GPU's objects as before, only no vector
    private static void makesNothingBut(MethodNode m, String type) {
        for (AbstractInsnNode i : m.instructions)
            if (i instanceof org.objectweb.asm.tree.TypeInsnNode t && t.getOpcode() == Opcodes.NEW) assertNotEquals(type, t.desc, "a new " + type);
    }
}
