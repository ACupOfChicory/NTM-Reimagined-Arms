package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.SplittableRandom;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import com.mojang.blaze3d.vertex.VertexConsumer;

// A4a: ArmLayers.Clip as it was (29a9e2e, word for word but flush's arguments) against core's ArmLayerClip under the
// version's Clip: every call sent on with its arguments, by bits, in order, and in, out and the log's box
class ArmLayerClipSameTest {
    static final class Old implements VertexConsumer {
        static final float KEEP = 64F;
        static final int COLOR = 1, UV = 2, OVERLAY = 4, LIGHT = 8, NORMAL = 16;
        final int per;
        // x y z u v nx ny nz, then color, overlay, light, what was set
        float[] f = new float[8 * 64];
        int[] i = new int[4 * 64];
        int count = -1;
        int in, out;

        Old(int per) {
            this.per = per;
        }

        private VertexConsumer start(float x, float y, float z) {
            count++;
            if (count * 8 + 8 > f.length) {
                f = java.util.Arrays.copyOf(f, f.length * 2);
                i = java.util.Arrays.copyOf(i, i.length * 2);
            }
            int b = count * 8;
            f[b] = x;
            f[b + 1] = y;
            f[b + 2] = z;
            for (int k = 3; k < 8; k++) f[b + k] = 0F;
            int c = count * 4;
            i[c] = -1;
            i[c + 1] = 0;
            i[c + 2] = 0;
            i[c + 3] = 0;
            return this;
        }

        private void set(int what) {
            if (count >= 0) i[count * 4 + 3] |= what;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return start(x, y, z);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | b & 255);
        }

        @Override
        public VertexConsumer setColor(int argb) {
            if (count < 0) return this;
            i[count * 4] = argb;
            set(COLOR);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (count < 0) return this;
            f[count * 8 + 3] = u;
            f[count * 8 + 4] = v;
            set(UV);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (count < 0) return this;
            i[count * 4 + 1] = u & 0xFFFF | v << 16;
            set(OVERLAY);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (count < 0) return this;
            i[count * 4 + 2] = u & 0xFFFF | v << 16;
            set(LIGHT);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (count < 0) return this;
            f[count * 8 + 5] = x;
            f[count * 8 + 6] = y;
            f[count * 8 + 7] = z;
            set(NORMAL);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            start(x, y, z);
            int b = count * 8, c = count * 4;
            f[b + 3] = u;
            f[b + 4] = v;
            f[b + 5] = nx;
            f[b + 6] = ny;
            f[b + 7] = nz;
            i[c] = color;
            i[c + 1] = overlay;
            i[c + 2] = light;
            i[c + 3] = COLOR | UV | OVERLAY | LIGHT | NORMAL;
        }

        // the test log: what was sent on, in the arm's pixels (the arm box: x -3..1 or -2..1 on the right, -1..3 or
        // -1..2 on the left, y from the cut to 10, z -2..2)
        private boolean log;
        private Matrix4f toArm;
        private boolean right;
        final float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        // flush(to, cut, type) with the cut's fields and TestLog.frames() as arguments
        void flush(VertexConsumer to, Matrix4f cutToArm, float cutY, boolean cutRight, boolean frames) {
            log = frames;
            toArm = cutToArm;
            right = cutRight;
            int total = count + 1;
            in = total;
            Vector4f p = new Vector4f();
            float[] side = new float[per];
            float[] poly = new float[8 * (per + 2)];
            int[] polyI = new int[4 * (per + 2)];
            for (int s = 0; s + per <= total; s += per) {
                boolean far = false, all = true, none = true;
                for (int k = 0; k < per; k++) {
                    int b = (s + k) * 8;
                    cutToArm.transform(p.set(f[b], f[b + 1], f[b + 2], 1F));
                    if (Math.abs(p.x) > KEEP || Math.abs(p.y) > KEEP || Math.abs(p.z) > KEEP) far = true;
                    side[k] = Float.isNaN(cutY) ? 1F : p.y - cutY;
                    if (side[k] < 0F) all = false;
                    else none = false;
                }
                if (far || none) continue;
                if (all) {
                    for (int k = 0; k < per; k++) emit(to, f, i, s + k, p);
                    out += per;
                    continue;
                }
                // Sutherland-Hodgman against the cut plane, then back to this topology
                int m = 0;
                for (int k = 0; k < per; k++) {
                    int a = s + k, b = s + (k + 1) % per;
                    float da = side[k], db = side[(k + 1) % per];
                    if (da >= 0F) copy(a, poly, polyI, m++);
                    if ((da >= 0F) != (db >= 0F)) lerp(a, b, da / (da - db), poly, polyI, m++);
                }
                if (m < 3) continue;
                if (per == 4) {
                    for (int k = 1; k + 1 < m; k += 2) {
                        int last = Math.min(k + 2, m - 1);
                        emit(to, poly, polyI, 0, p);
                        emit(to, poly, polyI, k, p);
                        emit(to, poly, polyI, k + 1, p);
                        emit(to, poly, polyI, last, p);
                        out += 4;
                    }
                } else {
                    for (int k = 1; k + 1 < m; k++) {
                        emit(to, poly, polyI, 0, p);
                        emit(to, poly, polyI, k, p);
                        emit(to, poly, polyI, k + 1, p);
                        out += 3;
                    }
                }
            }
            // (the TestLog line: in, out, box, compared as they are)
        }

        private void copy(int from, float[] pf, int[] pi, int to) {
            System.arraycopy(f, from * 8, pf, to * 8, 8);
            System.arraycopy(i, from * 4, pi, to * 4, 4);
        }

        private void lerp(int a, int b, float t, float[] pf, int[] pi, int to) {
            for (int k = 0; k < 8; k++) pf[to * 8 + k] = f[a * 8 + k] + (f[b * 8 + k] - f[a * 8 + k]) * t;
            int ca = i[a * 4], cb = i[b * 4];
            int color = 0;
            for (int sh = 0; sh < 32; sh += 8) {
                int va = ca >>> sh & 255, vb = cb >>> sh & 255;
                color |= Math.round(va + (vb - va) * t) << sh;
            }
            pi[to * 4] = color;
            // overlay and light from the end that is kept
            int near = t < 0.5F ? a : b;
            pi[to * 4 + 1] = i[near * 4 + 1];
            pi[to * 4 + 2] = i[near * 4 + 2];
            pi[to * 4 + 3] = i[a * 4 + 3] & i[b * 4 + 3];
        }

        private void emit(VertexConsumer to, float[] pf, int[] pi, int v, Vector4f p) {
            int b = v * 8, c = v * 4, what = pi[c + 3];
            if (log) {
                toArm.transform(p.set(pf[b], pf[b + 1], pf[b + 2], 1F));
                // arm frame -> the arm part's pixels (the part sits at x -5 / 5, y 2)
                float x = p.x * 16F + (right ? 5F : -5F), y = p.y * 16F - 2F, z = p.z * 16F;
                box[0] = Math.min(box[0], x);
                box[1] = Math.min(box[1], y);
                box[2] = Math.min(box[2], z);
                box[3] = Math.max(box[3], x);
                box[4] = Math.max(box[4], y);
                box[5] = Math.max(box[5], z);
            }
            if (what == (COLOR | UV | OVERLAY | LIGHT | NORMAL)) {
                to.addVertex(pf[b], pf[b + 1], pf[b + 2], pi[c], pf[b + 3], pf[b + 4], pi[c + 1], pi[c + 2], pf[b + 5], pf[b + 6], pf[b + 7]);
                return;
            }
            VertexConsumer w = to.addVertex(pf[b], pf[b + 1], pf[b + 2]);
            if ((what & COLOR) != 0) w.setColor(pi[c]);
            if ((what & UV) != 0) w.setUv(pf[b + 3], pf[b + 4]);
            if ((what & OVERLAY) != 0) w.setUv1(pi[c + 1] & 0xFFFF, pi[c + 1] >>> 16);
            if ((what & LIGHT) != 0) w.setUv2(pi[c + 2] & 0xFFFF, pi[c + 2] >>> 16);
            if ((what & NORMAL) != 0) w.setNormal(pf[b + 5], pf[b + 6], pf[b + 7]);
        }
    }

    // the calls sent on, as numbers: an op, then its arguments (floats by their bits)
    static final class Rec implements VertexConsumer, ArmLayerClip.Out {
        long[] a = new long[1024];
        int n;

        void put(long v) {
            if (n == a.length) a = Arrays.copyOf(a, n * 2);
            a[n++] = v;
        }

        void put(float v) {
            put((long) Float.floatToRawIntBits(v));
        }

        long[] done() {
            return Arrays.copyOf(a, n);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            vertex(x, y, z);
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            full(x, y, z, color, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int al) {
            put(100);
            put(r);
            put(g);
            put(b);
            put(al);
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            color(argb);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            overlay(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            light(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            normal(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            put(101);
            put(width);
            return this;
        }

        @Override
        public void full(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            put(1);
            put(x);
            put(y);
            put(z);
            put(color);
            put(u);
            put(v);
            put(overlay);
            put(light);
            put(nx);
            put(ny);
            put(nz);
        }

        @Override
        public void vertex(float x, float y, float z) {
            put(2);
            put(x);
            put(y);
            put(z);
        }

        @Override
        public void color(int argb) {
            put(3);
            put(argb);
        }

        @Override
        public void uv(float u, float v) {
            put(4);
            put(u);
            put(v);
        }

        @Override
        public void overlay(int u, int v) {
            put(5);
            put(u);
            put(v);
        }

        @Override
        public void light(int u, int v) {
            put(6);
            put(u);
            put(v);
        }

        @Override
        public void normal(float x, float y, float z) {
            put(7);
            put(x);
            put(y);
            put(z);
        }
    }

    // one case: the arm's frame, its cut, and what a layer draws (all from the seed)
    static final class Case {
        final long seed;
        final int per;
        final Matrix4f toArm;
        final float cutY;
        final boolean right;

        Case(long seed) {
            this.seed = seed;
            SplittableRandom r = new SplittableRandom(seed);
            per = r.nextBoolean() ? 4 : 3;
            right = r.nextBoolean();
            toArm = r.nextInt(3) == 0 ? new Matrix4f()
                    : new Matrix4f().translate(f(r, 2), f(r, 2), f(r, 2)).rotateXYZ(f(r, 4), f(r, 4), f(r, 4)).scale(0.5F + (float) r.nextDouble() * 2F);
            int c = r.nextInt(6);
            cutY = c == 0 ? Float.NaN : c == 1 ? 0F : c == 2 ? 0.25F : f(r, 1);
        }

        static float f(SplittableRandom r, double s) {
            return (float) ((r.nextDouble() * 2 - 1) * s);
        }

        // a coordinate: near the arm, at or just past KEEP, on the cut (with the identity), around it by a quarter
        // (t = 0.5 exactly), far
        float coord(SplittableRandom r, boolean isY) {
            switch (r.nextInt(12)) {
                case 0: return r.nextBoolean() ? 64F : -64F;
                case 1: return r.nextBoolean() ? Math.nextUp(64F) : -Math.nextUp(64F);
                case 2: return isY && !Float.isNaN(cutY) ? cutY : 0F;
                case 3: return isY && !Float.isNaN(cutY) ? cutY + 0.25F : 0.25F;
                case 4: return isY && !Float.isNaN(cutY) ? cutY - 0.25F : -0.25F;
                case 5: return f(r, 200);
                default: return f(r, 1.5);
            }
        }

        int channel(SplittableRandom r) {
            int k = r.nextInt(5);
            return k == 0 ? 0 : k == 1 ? 255 : k == 2 ? 1 : r.nextInt(256);
        }

        int color(SplittableRandom r) {
            return channel(r) << 24 | channel(r) << 16 | channel(r) << 8 | channel(r);
        }

        void draw(VertexConsumer to) {
            SplittableRandom r = new SplittableRandom(seed ^ 0x5DEECE66DL);
            // setters before the first vertex: not kept
            if (r.nextInt(4) == 0) to.setColor(color(r)).setUv(1F, 2F).setUv1(3, 4).setUv2(5, 6).setNormal(0F, 1F, 0F);
            int vertices = r.nextInt(8) == 0 ? 64 + r.nextInt(200) : r.nextInt(24);
            for (int v = 0; v < vertices; v++) {
                float x = coord(r, false), y = coord(r, true), z = coord(r, false);
                if (r.nextInt(3) == 0) {
                    to.addVertex(x, y, z, color(r), f(r, 2), f(r, 2), r.nextInt(16) | r.nextInt(16) << 16, r.nextInt(), f(r, 1), f(r, 1), f(r, 1));
                    continue;
                }
                VertexConsumer w = to.addVertex(x, y, z);
                int setters = r.nextInt(8);
                for (int s = 0; s < setters; s++) {
                    switch (r.nextInt(8)) {
                        case 0: w.setColor(color(r)); break;
                        case 1: w.setColor(r.nextInt(512) - 128, r.nextInt(256), r.nextInt(256), r.nextInt(256)); break;
                        case 2: w.setUv(f(r, 2), f(r, 2)); break;
                        case 3: w.setUv1(r.nextInt(70000) - 2000, r.nextInt(70000) - 2000); break;
                        case 4: w.setUv2(r.nextInt(), r.nextInt()); break;
                        case 5: w.setNormal(f(r, 1), f(r, 1), f(r, 1)); break;
                        case 6: w.setLineWidth(2F); break;
                        default: w.setColor(color(r)).setUv(f(r, 2), f(r, 2)).setUv1(1, 2).setUv2(3, 4).setNormal(0F, 0F, 1F);
                    }
                }
            }
        }
    }

    @Test
    void clipAsBefore() {
        int sent = 0, cut = 0, big = 0;
        for (long seed = 0; seed < 60000; seed++) {
            Case c = new Case(seed);
            for (boolean log : new boolean[] {false, true}) {
                Old old = new Old(c.per);
                c.draw(old);
                Rec ro = new Rec();
                old.flush(ro, c.toArm, c.cutY, c.right, log);
                ArmLayers.Clip now = new ArmLayers.Clip(c.per);
                c.draw(now);
                Rec rn = new Rec();
                if (log) now.flush(rn, c.toArm, c.cutY, c.right, true);
                else now.flush(rn, new ArmLayers.Cut(c.toArm, c.cutY, c.right), null);
                String at = "seed " + seed + " log " + log;
                assertArrayEquals(ro.done(), rn.done(), at);
                assertEquals(old.in, now.in, at);
                assertEquals(old.out, now.out, at);
                if (log) {
                    for (int k = 0; k < 6; k++) assertEquals(Float.floatToRawIntBits(old.box[k]), Float.floatToRawIntBits(now.box[k]), at + " box " + k);
                    sent += old.out;
                    if (old.out != old.in && old.out > 0) cut++;
                    if (old.in > 63) big++;
                }
            }
        }
        // the cases reach what they are for
        assertTrue(sent > 100000 && cut > 2000 && big > 3000, sent + " " + cut + " " + big);
    }

    @Test
    void farAsBefore() {
        SplittableRandom r = new SplittableRandom(7);
        for (int k = 0; k < 200000; k++) {
            Matrix4f toArm = new Matrix4f().translate(Case.f(r, 70), Case.f(r, 70), Case.f(r, 70)).rotateXYZ(Case.f(r, 4), Case.f(r, 4), Case.f(r, 4));
            Matrix4f pose = r.nextBoolean() ? new Matrix4f() : new Matrix4f().translate(Case.f(r, 30), Case.f(r, 30), Case.f(r, 30)).scale(Case.f(r, 3));
            float x = Case.f(r, 70), y = Case.f(r, 70), z = Case.f(r, 70);
            if (k % 5 == 0) {
                toArm.identity();
                pose.identity();
                x = k % 2 == 0 ? 64F : Math.nextUp(64F);
            }
            // 29a9e2e's ArmLayers.far
            Vector4f at = new Vector4f(x, y, z, 1F);
            pose.transform(at);
            toArm.transform(at);
            boolean was = !(Math.abs(at.x) <= Old.KEEP && Math.abs(at.y) <= Old.KEEP && Math.abs(at.z) <= Old.KEEP);
            assertEquals(was, ArmLayerClip.far(toArm, pose, x, y, z), "k " + k);
        }
    }

    // a layer's frame for the measures: a sleeve over 1.5 blocks of the arm, cut at 0.25 (its shoulder end clipped),
    // over 64 vertices (the buffer grows once)
    static void sleeve(VertexConsumer to) {
        for (int q = 0; q < 24; q++) {
            float x = (q % 4) * 0.25F - 0.5F, y = (q / 4) * 0.25F - 0.25F;
            to.addVertex(x, y, 0.1F, -1, 0F, y, 0, 0xF000F0, 0F, 0F, 1F);
            to.addVertex(x + 0.25F, y, 0.1F, -1, 1F, y, 0, 0xF000F0, 0F, 0F, 1F);
            to.addVertex(x + 0.25F, y + 0.3F, 0.1F).setColor(-1).setUv(1F, y).setUv2(240, 240).setNormal(0F, 0F, 1F);
            to.addVertex(x, y + 0.3F, 0.1F, 0xFF808080, 0F, y, 0, 0xF000F0, 0F, 0F, 1F);
        }
    }

    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("ArmLayerClipSameTest: bytes for 1000 each interpreted (made, drawn, flush, flush with the log, flush x1000 of"
                + " nothing: Out's adapter): old " + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            ArmLayerClipSameTest x = new ArmLayerClipSameTest();
            x.stages(0);
            x.stages(1);
            System.out.println(x.stages(0));
            System.out.println(x.stages(1));
        }
    }

    // side 0: 29a9e2e's Clip; 1: the version's Clip on core's (the Cut is the arm's, made before either)
    String stages(int side) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();
        int m = 1000;
        Matrix4f toArm = new Matrix4f().rotateX(0.3F);
        ArmLayers.Cut cut = new ArmLayers.Cut(toArm, 0.25F, true);
        Old[] olds = new Old[m];
        ArmLayers.Clip[] nows = new ArmLayers.Clip[m];
        Rec to = new Rec();
        to.a = new long[1 << 16];
        StringBuilder out = new StringBuilder();
        for (int stage = 0; stage < 5; stage++) {
            long b0 = bean.getThreadAllocatedBytes(tid);
            for (int i = 0; i < m; i++) {
                to.n = 0;
                if (stage == 0) {
                    if (side == 0) olds[i] = new Old(4);
                    else nows[i] = new ArmLayers.Clip(4);
                } else if (stage == 1) {
                    if (side == 0) sleeve(olds[i]);
                    else sleeve(nows[i]);
                } else if (stage == 2 || stage == 3) {
                    if (side == 0) olds[i].flush(to, toArm, 0.25F, true, stage == 3);
                    else if (stage == 2) nows[i].flush(to, cut, null);
                    else nows[i].flush(to, toArm, 0.25F, true, true);
                } else {
                    // a flush of nothing a thousand times on one Clip: what a flush costs beyond its work
                    if (i > 0) break;
                    for (int k = 0; k < 1000; k++) {
                        if (side == 0) {
                            olds[0].count = -1;
                            olds[0].flush(to, toArm, 0.25F, true, false);
                        } else {
                            nows[0].count = -1;
                            nows[0].flush(to, cut, null);
                        }
                    }
                }
            }
            long b1 = bean.getThreadAllocatedBytes(tid);
            out.append(stage == 0 ? "" : " ").append(b1 - b0);
        }
        return out.toString();
    }

    // ns a flush of the sleeve, old and new in turns, the median of 11 rounds: interpreted and with C2 (printed; echo's
    // bound, 10 %, is read off the line, a timing being no test)
    @Test
    void flushTime() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        for (String mode : new String[] {"-Xint", "-XX:+UseSerialGC"}) {
            Process pr = new ProcessBuilder(java, mode, "-cp", System.getProperty("java.class.path"), Time.class.getName(), mode.equals("-Xint") ? "300" : "200000")
                    .redirectErrorStream(true).start();
            String out = new String(pr.getInputStream().readAllBytes());
            assertEquals(0, pr.waitFor(), out);
            String[] line = out.trim().split("\n");
            System.out.println("ArmLayerClipSameTest: ns a flush " + (mode.equals("-Xint") ? "interpreted" : "C2") + ": " + line[line.length - 1]);
        }
    }

    static final class Time {
        public static void main(String[] args) {
            int n = Integer.parseInt(args[0]);
            Matrix4f toArm = new Matrix4f().rotateX(0.3F);
            ArmLayers.Cut cut = new ArmLayers.Cut(toArm, 0.25F, true);
            Old old = new Old(4);
            sleeve(old);
            ArmLayers.Clip now = new ArmLayers.Clip(4);
            sleeve(now);
            Rec to = new Rec();
            to.a = new long[1 << 16];
            long[][] t = new long[2][11];
            for (int round = -3; round < 11; round++) {
                for (int side = 0; side < 2; side++) {
                    long t0 = System.nanoTime();
                    for (int k = 0; k < n; k++) {
                        to.n = 0;
                        if (side == 0) old.flush(to, toArm, 0.25F, true, false);
                        else now.flush(to, cut, null);
                    }
                    long dt = System.nanoTime() - t0;
                    if (round >= 0) t[side][round] = dt / n;
                }
            }
            Arrays.sort(t[0]);
            Arrays.sort(t[1]);
            System.out.println("old " + t[0][5] + " new " + t[1][5] + String.format(java.util.Locale.ROOT, " (%+.1f %%)", 100.0 * (t[1][5] - t[0][5]) / t[0][5]));
        }
    }
}
