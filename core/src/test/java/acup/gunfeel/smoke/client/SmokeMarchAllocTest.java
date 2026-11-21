package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import com.sun.management.ThreadMXBean;

import acup.gunfeel.host.render.ParamsWriter;
import acup.gunfeel.host.render.RecordingRenderPort;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeGrid;
import acup.gunfeel.smoke.SmokeKind;

// A frame of the march in core (cameraInBox, screenRect, copyCorner, prepare, write) makes nothing once its arrays are
// grown; the kept arrays give what fresh ones give, frame after frame, clouds coming and going.
class SmokeMarchAllocTest {
    private static final ThreadMXBean BEAN = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static volatile int sink;

    private static long allocated(Runnable frame) {
        assertTrue(BEAN.isThreadAllocatedMemorySupported());
        BEAN.setThreadAllocatedMemoryEnabled(true);
        for (int i = 0; i < 300; i++) frame.run();
        long thread = Thread.currentThread().threadId();
        long start = BEAN.getThreadAllocatedBytes(thread);
        for (int i = 0; i < 1000; i++) frame.run();
        return BEAN.getThreadAllocatedBytes(thread) - start;
    }

    // the least of 5 windows of 1000 frames: a one-off JIT or GC allocation under load does not count, one every frame does
    private static long settled(Runnable frame, StringBuilder windows) {
        long least = Long.MAX_VALUE;
        for (int w = 0; w < 5 && least > 0; w++) {
            long bytes = allocated(frame);
            windows.append(w > 0 ? "/" : "").append(bytes);
            least = Math.min(least, bytes);
        }
        return least;
    }

    private static List<SmokeAtlasSlots.Slot> slots(SplittableRandom r, int n) {
        List<SmokeAtlasSlots.Slot> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            SmokeCloud c = new SmokeCloud(i, new SmokeGrid(SmokeKind.SMOKE, r.nextLong(), 0, 1, 1, 0, 0), r.nextInt(-40, 40),
                    60 + r.nextInt(10), r.nextInt(-40, 40), 0, 0, 1, 1) {};
            c.grid.scan((x, y, z) -> false);
            c.grid.place();
            for (int s = r.nextInt(1, 20); s > 0; s--) c.grid.step();
            SmokeAtlasSlots.Slot s = new SmokeAtlasSlots.Slot(i);
            s.cloud = c;
            out.add(s);
        }
        return out;
    }

    // a params buffer that takes the bytes and keeps nothing
    private static final ParamsWriter NOWHERE = new ParamsWriter() {
        @Override public ParamsWriter vec4(float x, float y, float z, float w) {
            sink += Float.floatToRawIntBits(x) ^ Float.floatToRawIntBits(w);
            return this;
        }

        @Override public ParamsWriter mat4(org.joml.Matrix4fc m) {
            sink += Float.floatToRawIntBits(m.m00());
            return this;
        }

        @Override public void done() {
        }

        @Override public void abort() {
        }
    };

    private static final RecordingRenderPort PORT = new RecordingRenderPort() {
        @Override public ParamsWriter map(int params, int size) {
            return NOWHERE;
        }
    };

    @Test void aFrameMakesNothing() {
        SplittableRandom r = new SplittableRandom(22);
        List<SmokeAtlasSlots.Slot> many = slots(r, 9), few = many.subList(0, 3);
        Matrix4f view = new Matrix4f().rotateY(0.7F), pv = new Matrix4f().perspective(1.2F, 1.7F, 0.05F, 512F).mul(view);
        SmokeMarch.Frame f = new SmokeMarch.Frame();
        int[] rect = new int[4], corner = new int[2];
        int params = PORT.params("info");
        int[] frame = {0};
        Runnable step = () -> {
            // the clouds coming and going between frames: the arrays only grow once
            List<SmokeAtlasSlots.Slot> s = (frame[0]++ & 1) == 0 ? many : few;
            boolean in = SmokeMarch.cameraInBox(s, 0, 66, -80);
            int[] part = SmokeMarch.screenRect(s, pv, 0, 66, -80, 1920, 1080, 2, rect);
            int[] c = SmokeMarch.copyCorner(part, 1920, 1080, corner);
            SmokePlan.frame(f, view, 0, 66, -80, 1920, 960, 1080, 540, 3, in, 0.5F, 12F, true, 0, pv);
            SmokeMarch.prepare(f, s, 0, 66, -80);
            sink += SmokeMarch.write(PORT, params, f) + c[0] + (part == null ? 0 : part[2]);
        };
        StringBuilder windows = new StringBuilder();
        assertEquals(0, settled(step, windows), "bytes in 1000 frames, windows " + windows);

        // the meter sees a frame's allocations: the old way's fresh arrays
        StringBuilder control = new StringBuilder();
        long fresh = settled(() -> {
            int[] part = SmokeMarch.screenRect(many, pv, 0, 66, -80, 1920, 1080, 2);
            sink += SmokeMarch.copyCorner(part, 1920, 1080)[0] + SmokeMarch.groups(boxes(many), 0, 66, -80).length;
        }, control);
        assertTrue(fresh >= 1000 * 100, "the fresh arrays: " + control);
    }

    private static double[][] boxes(List<SmokeAtlasSlots.Slot> slots) {
        double[][] b = new double[slots.size()][];
        for (int i = 0; i < b.length; i++) b[i] = SmokeMarch.worldBox(slots.get(i).cloud());
        return b;
    }

    // the kept arrays read as fresh ones over frames of 0..16 clouds in any order, the camera anywhere
    @Test void keptArraysAsFreshOnes() {
        SplittableRandom r = new SplittableRandom(23);
        List<SmokeAtlasSlots.Slot> pool = slots(r, 24);
        SmokeMarch.Frame kept = new SmokeMarch.Frame();
        int[] rect = new int[4], corner = new int[2];
        double[] box = new double[6];
        int[] cells = new int[6];
        RecordingRenderPort a = new RecordingRenderPort(), b = new RecordingRenderPort();
        int pa = a.params("info"), pb = b.params("info");
        int nulls = 0, groupsSeen = 0;
        for (int frame = 0; frame < 3000; frame++) {
            List<SmokeAtlasSlots.Slot> s = new ArrayList<>(pool);
            java.util.Collections.shuffle(s, new java.util.Random(r.nextLong()));
            s = s.subList(0, r.nextInt(17));
            double cx = r.nextDouble(-60, 60), cy = r.nextDouble(55, 80), cz = r.nextDouble(-60, 60);
            Matrix4f view = new Matrix4f().rotateXYZ(r.nextFloat() * 6.3F, r.nextFloat() * 6.3F, 0);
            Matrix4f pv = new Matrix4f().perspective(0.8F + r.nextFloat(), 1.7F, 0.05F, 512F).mul(view);
            int w = 320 + r.nextInt(1600), h = 240 + r.nextInt(900), div = 1 + r.nextInt(4);

            for (SmokeAtlasSlots.Slot x : s) {
                assertArrayEquals(SmokeMarch.worldBox(x.cloud()), SmokeMarch.worldBox(x.cloud(), box));
                assertArrayEquals(SmokeMarch.cells(x.cloud()), SmokeMarch.cells(x.cloud(), cells));
                assertArrayEquals(x.cloud().grid.box(), x.cloud().grid.box(cells));
            }
            int[] fresh = SmokeMarch.screenRect(s, pv, cx, cy, cz, w, h, div);
            int[] reused = SmokeMarch.screenRect(s, pv, cx, cy, cz, w, h, div, rect);
            assertArrayEquals(fresh, reused, "frame " + frame);
            if (fresh == null) nulls++;
            else assertSame(rect, reused);
            assertArrayEquals(SmokeMarch.copyCorner(fresh, w, h), SmokeMarch.copyCorner(reused, w, h, corner));

            // a fresh frame each time against the kept one
            SmokeMarch.Frame once = new SmokeMarch.Frame();
            SmokePlan.frame(once, view, cx, cy, cz, w, w / div, h, h / div, 3, false, 0.3F, 7F, false, 0, pv);
            SmokePlan.frame(kept, view, cx, cy, cz, w, w / div, h, h / div, 3, false, 0.3F, 7F, false, 0, pv);
            int ga = SmokeMarch.write(a, pa, once, s), gb = SmokeMarch.write(b, pb, kept, s);
            assertEquals(ga, gb);
            assertArrayEquals(a.mapped, b.mapped, "SmokeInfo's bytes, frame " + frame);
            if (ga > 1) groupsSeen++;
        }
        assertTrue(nulls > 50 && groupsSeen > 300, "nulls " + nulls + ", frames with groups > 1 " + groupsSeen);
    }

    // SmokeMarch.groups before the kept arrays (main 9d6cfad), copied as it was
    static int[][] oldGroups(double[][] boxes, double cx, double cy, double cz) {
        int n = boxes.length;
        int[] root = new int[n];
        for (int i = 0; i < n; i++) root[i] = i;
        for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) if (oldMeet(boxes[i], boxes[j])) {
            int a = oldFind(root, i), b = oldFind(root, j);
            if (a != b) root[Math.max(a, b)] = Math.min(a, b);
        }
        List<List<Integer>> by = new ArrayList<>();
        int[] slot = new int[n];
        java.util.Arrays.fill(slot, -1);
        for (int i = 0; i < n; i++) {
            int r = oldFind(root, i);
            if (slot[r] < 0) {
                slot[r] = by.size();
                by.add(new ArrayList<>());
            }
            by.get(slot[r]).add(i);
        }
        int[][] out = new int[by.size()][];
        for (int g = 0; g < out.length; g++) out[g] = by.get(g).stream().mapToInt(Integer::intValue).toArray();
        double[] far = new double[out.length];
        for (int g = 0; g < out.length; g++) {
            double[] u = SmokeMarch.union(boxes, out[g]);
            double x = (u[0] + u[3]) * 0.5 - cx, y = (u[1] + u[4]) * 0.5 - cy, z = (u[2] + u[5]) * 0.5 - cz;
            far[g] = x * x + y * y + z * z;
        }
        Integer[] idx = new Integer[out.length];
        for (int g = 0; g < idx.length; g++) idx[g] = g;
        java.util.Arrays.sort(idx, java.util.Comparator.comparingDouble((Integer g) -> -far[g]));
        int[][] sorted = new int[out.length][];
        for (int g = 0; g < idx.length; g++) sorted[g] = out[idx[g]];
        return sorted;
    }

    private static boolean oldMeet(double[] a, double[] b) {
        for (int k = 0; k < 3; k++) if (a[k] > b[k + 3] + SmokeMarch.MEET || b[k] > a[k + 3] + SmokeMarch.MEET) return false;
        return true;
    }

    private static int oldFind(int[] root, int i) {
        while (root[i] != i) i = root[i] = root[root[i]];
        return i;
    }

    // groups as before, ties in distance among them: boxes on a lattice round the camera, many as far as each other
    @Test void groupsAsBeforeWithTies() {
        SplittableRandom r = new SplittableRandom(24);
        int ties = 0;
        for (int run = 0; run < 5000; run++) {
            int n = r.nextInt(1, 17);
            double[][] boxes = new double[n][];
            for (int i = 0; i < n; i++) {
                double x = 8 * r.nextInt(-3, 4), y = 8 * r.nextInt(-1, 2), z = 8 * r.nextInt(-3, 4), size = 2 + r.nextInt(3) * 2;
                boxes[i] = new double[] {x - size / 2, y - size / 2, z - size / 2, x + size / 2, y + size / 2, z + size / 2};
            }
            int[][] was = oldGroups(boxes, 0, 0, 0), now = SmokeMarch.groups(boxes, 0, 0, 0);
            assertEquals(was.length, now.length);
            for (int g = 0; g < was.length; g++) assertArrayEquals(was[g], now[g], "run " + run + ", group " + g);
            java.util.Set<Double> fars = new java.util.HashSet<>();
            for (int[] g : was) {
                double[] u = SmokeMarch.union(boxes, g);
                fars.add((u[0] + u[3]) * (u[0] + u[3]) + (u[1] + u[4]) * (u[1] + u[4]) + (u[2] + u[5]) * (u[2] + u[5]));
            }
            if (fars.size() < was.length) ties++;
        }
        assertTrue(ties > 1000, "runs with ties " + ties);
    }
}
