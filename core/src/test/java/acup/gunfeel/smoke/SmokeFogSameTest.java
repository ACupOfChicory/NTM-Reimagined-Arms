package acup.gunfeel.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gas.GasKind;

// P10a: 26.2's SmokeFog as it was (main e37bd6f, word for word but its @Hook lines, on stand-ins of the game's types
// with the same names and members) against 26.2's SmokeFog now on core's SmokeFogBase (its text word for word, on the
// same stand-ins), through long runs of frames over clouds of smoke, white phosphorus and gases: the density eased,
// every fog distance, the fog's colour and the screen layer, floats by bits
class SmokeFogSameTest {
    // the game's types as SmokeFog reads them
    static final class Vec3 {
        double x, y, z;
    }

    static final class Camera {
        final Vec3 p = new Vec3();

        Vec3 position() {
            return p;
        }
    }

    static final class Level {
        long time;

        long getGameTime() {
            return time;
        }
    }

    static final class Minecraft {
        static final Minecraft I = new Minecraft();
        Level level;

        static Minecraft getInstance() {
            return I;
        }
    }

    record BlockPos(int x, int y, int z) {
        static BlockPos containing(Vec3 p) {
            return new BlockPos((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z));
        }
    }

    // the light: any value of the block's, 0 to 1
    static final class SmokeLight {
        static float brightness(Level level, BlockPos at) {
            return ((at.x() * 31 + at.y() * 17 + at.z() * 7 + (int) level.time) & 15) / 15F;
        }
    }

    static final class SmokeClouds extends SmokeCloudSet<SmokeClouds.Cloud> {
        static final class Cloud extends SmokeCloud {
            Cloud(int id, SmokeKind kind, long seed, long born, int x, int y, int z) {
                super(id, new SmokeGrid(kind, seed, 1F, 0.2F, 1F, 0F, 0F), x, y, z, born, 1F, 0.2F, 1F);
            }
        }

        SmokeClouds() {
            super(c -> (x, y, z) -> y < SmokeGrid.OY);
        }

        Cloud born(int id, SmokeKind kind, long born, int x, int y, int z) {
            Cloud c = new Cloud(id, kind, 7L * id, born, x, y, z);
            c.grid.scan(masks.apply(c));
            c.grid.place();
            insert(c, null);
            return c;
        }
    }

    static final class SmokeClient {
        static SmokeClouds current;

        static SmokeClouds current() {
            return current;
        }
    }

    static final class SmokeRender {
        static boolean volume;

        static boolean drawingVolume() {
            return volume;
        }
    }

    static final class FogData {
        float environmentalStart, environmentalEnd, renderDistanceStart, renderDistanceEnd, skyEnd, cloudEnd;

        float[] all() {
            return new float[] {environmentalStart, environmentalEnd, renderDistanceStart, renderDistanceEnd, skyEnd, cloudEnd};
        }
    }

    static final class ViewportEvent {
        static final class RenderFog {
            final FogData f = new FogData();

            FogData getFogData() {
                return f;
            }
        }

        static final class ComputeFogColor {
            float r, g, b;

            float getRed() {
                return r;
            }

            float getGreen() {
                return g;
            }

            float getBlue() {
                return b;
            }

            void setRed(float v) {
                r = v;
            }

            void setGreen(float v) {
                g = v;
            }

            void setBlue(float v) {
                b = v;
            }
        }
    }

    static final class DeltaTracker {
    }

    static final class GuiGraphicsExtractor {
        int w = 1920, h = 1080, fills, x0, y0, x1, y1, color;

        int guiWidth() {
            return w;
        }

        int guiHeight() {
            return h;
        }

        void fill(int x0, int y0, int x1, int y1, int color) {
            fills++;
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.color = color;
        }

        long[] seen() {
            return new long[] {fills, x0, y0, x1, y1, color};
        }
    }

    static final class Old {
        private static float density, shown;
        private static int rgb = 0xB4B6B8;
        private static long frameStamp;
        private static float light = 1F;

        private Old() {
        }

        /** The smoke density at the camera, eased over a few frames (0 = clear, 0.7 = dense smoke). */
        public static float atCamera() {
            return shown;
        }

        // once a frame: the density where the camera is
        public static void frame(Camera camera, float frameSeconds) {
            SmokeClouds all = SmokeClient.current();
            float d = 0F;
            var level = Minecraft.getInstance().level;
            if (all != null && !all.isEmpty() && level != null) {
                Vec3 p = camera.position();
                // one pass over the clouds: their smoke added up, and the colour of the one with most; a cloud still
                // catching up is not the server's yet
                SmokeClouds.Cloud densest = null;
                float most = 0F;
                long time = level.getGameTime();
                for (SmokeClouds.Cloud c : all.clouds()) {
                    if (!c.grid.occupied() || c.catchingUp(time) || !c.holds(p.x, p.y, p.z)) continue;
                    // a thin gas (phosgene's few per cent a block) hardly fogs the eye: by its opacity against smoke's
                    float v = c.density(p.x, p.y, p.z) * Math.min(1F, c.kind().look() / acup.gunfeel.smoke.SmokeKind.SMOKE.look());
                    d += v;
                    if (v > most) {
                        most = v;
                        densest = c;
                    }
                }
                if (densest != null) rgb = densest.kind().rgb();
                if (d > 0F) light = SmokeLight.brightness(level, BlockPos.containing(p));
            }
            density = d;
            // in fast, out a little slower (the eye adjusts)
            float rate = d > shown ? 12F : 6F;
            shown += (density - shown) * Math.min(1F, rate * Math.max(0.001F, frameSeconds));
            if (shown < 0.002F) shown = 0F;
            frameStamp++;
        }

        // how much the fog closes in: none below 0.05, all of it from 0.45
        private static float amount() {
            return Math.clamp((shown - 0.05F) / 0.4F, 0F, 1F);
        }

        public static void fog(ViewportEvent.RenderFog e) {
            float k = amount();
            if (k <= 0F) return;
            FogData f = e.getFogData();
            float end = lerp(f.environmentalEnd, 1.5F, k);
            f.environmentalStart = Math.min(f.environmentalStart, lerp(f.environmentalStart, 0F, k));
            f.environmentalEnd = Math.min(f.environmentalEnd, end);
            f.renderDistanceStart = Math.min(f.renderDistanceStart, lerp(f.renderDistanceStart, 0F, k));
            f.renderDistanceEnd = Math.min(f.renderDistanceEnd, lerp(f.renderDistanceEnd, 1.5F, k));
            f.skyEnd = Math.min(f.skyEnd, lerp(f.skyEnd, 1.5F, k));
            f.cloudEnd = Math.min(f.cloudEnd, lerp(f.cloudEnd, 1.5F, k));
        }

        public static void color(ViewportEvent.ComputeFogColor e) {
            float k = amount();
            if (k <= 0F) return;
            float l = 0.15F + 0.85F * light;
            e.setRed(lerp(e.getRed(), (rgb >> 16 & 255) / 255F * l, k));
            e.setGreen(lerp(e.getGreen(), (rgb >> 8 & 255) / 255F * l, k));
            e.setBlue(lerp(e.getBlue(), (rgb & 255) / 255F * l, k));
        }

        /** Whether the grey screen layer is needed: the volume is not drawn now. */
        static boolean layerNeeded() {
            return !SmokeRender.drawingVolume();
        }

        public static void layer(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (shown <= 0.05F || !layerNeeded()) return;
            float a = Math.clamp((shown - 0.05F) / 0.35F, 0F, 1F) * 0.97F;
            float l = 0.15F + 0.85F * light;
            int r = Math.round((rgb >> 16 & 255) * l), gr = Math.round((rgb >> 8 & 255) * l), b = Math.round((rgb & 255) * l);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(a * 255) << 24 | r << 16 | gr << 8 | b);
        }

        private static float lerp(float a, float b, float t) {
            return a + (b - a) * t;
        }
    }

    static final class Now {
        private static final SmokeFogBase F = new SmokeFogBase();

        private Now() {
        }

        /** The smoke density at the camera, eased over a few frames (0 = clear, 0.7 = dense smoke). */
        public static float atCamera() {
            return F.atCamera();
        }

        // once a frame: the density where the camera is
        public static void frame(Camera camera, float frameSeconds) {
            SmokeClouds all = SmokeClient.current();
            float d = 0F;
            var level = Minecraft.getInstance().level;
            if (all != null && !all.isEmpty() && level != null) {
                Vec3 p = camera.position();
                d = F.at(all, level.getGameTime(), p.x, p.y, p.z);
                if (d > 0F) F.light = SmokeLight.brightness(level, BlockPos.containing(p));
            }
            F.ease(d, frameSeconds);
        }

        public static void fog(ViewportEvent.RenderFog e) {
            float k = F.amount();
            if (k <= 0F) return;
            FogData f = e.getFogData();
            f.environmentalStart = SmokeFogBase.close(f.environmentalStart, 0F, k);
            f.environmentalEnd = SmokeFogBase.close(f.environmentalEnd, 1.5F, k);
            f.renderDistanceStart = SmokeFogBase.close(f.renderDistanceStart, 0F, k);
            f.renderDistanceEnd = SmokeFogBase.close(f.renderDistanceEnd, 1.5F, k);
            f.skyEnd = SmokeFogBase.close(f.skyEnd, 1.5F, k);
            f.cloudEnd = SmokeFogBase.close(f.cloudEnd, 1.5F, k);
        }

        public static void color(ViewportEvent.ComputeFogColor e) {
            float k = F.amount();
            if (k <= 0F) return;
            float l = F.lit();
            e.setRed(F.channel(e.getRed(), 16, l, k));
            e.setGreen(F.channel(e.getGreen(), 8, l, k));
            e.setBlue(F.channel(e.getBlue(), 0, l, k));
        }

        /** Whether the grey screen layer is needed: the volume is not drawn now. */
        static boolean layerNeeded() {
            return !SmokeRender.drawingVolume();
        }

        public static void layer(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (!F.layerShown() || !layerNeeded()) return;
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), F.layerArgb());
        }
    }

    static float f(SplittableRandom r, double lo, double hi) {
        return (float) (lo + r.nextDouble() * (hi - lo));
    }

    // no kind of the game's looks thicker than smoke; one that does, as the weight's bound (1) is to hold for it
    static final SmokeKind THICK = new SmokeKind(90, "thick", 380F, 40, 5, 24F, 3.5F, 0.7F, 0.08F, 0F, 0.001F, 400, 0.968F, 0x302820, 7F);

    static SmokeClouds clouds(SplittableRandom r, int n, long now) {
        SmokeClouds all = new SmokeClouds();
        SmokeKind[] kinds = {SmokeKind.SMOKE, SmokeKind.WP, SmokeKind.WP_SHELL, GasKind.CHLORINE.smoke(), GasKind.values()[r.nextInt(GasKind.values().length)].smoke(),
                acup.gunfeel.gas.NtmGas.values()[r.nextInt(acup.gunfeel.gas.NtmGas.values().length)].smoke(), THICK};
        for (int id = 1; id <= n; id++) {
            // a few blocks apart: some overlap; 120 ticks old, born up to 159 ticks ago: some still catching up
            SmokeClouds.Cloud c = all.born(id, kinds[r.nextInt(kinds.length)], now - 60 - r.nextInt(100), r.nextInt(5), SmokeGrid.OY, r.nextInt(5));
            // fed a few times as a grenade does, then let spread
            for (int s = 0; s < 120; s++) {
                if (s < 60 && s % 3 == 0) c.grid.feed(SmokeGrid.OX, SmokeGrid.OY, SmokeGrid.OZ, f(r, -1, 1), f(r, -1, 1), 1F + r.nextInt(3));
                c.grid.step();
            }
        }
        return all;
    }

    static int bits(float v) {
        return Float.floatToRawIntBits(v);
    }

    @Test
    void fogAsBefore() {
        SplittableRandom r = new SplittableRandom(10);
        Camera camera = new Camera();
        Level level = new Level();
        int dense = 0, layers = 0, fogged = 0, gasDensest = 0, behind = 0;
        try {
            for (int run = 0; run < 60; run++) {
                level.time = 1000 + r.nextInt(100);
                SmokeClouds all = r.nextInt(10) == 0 ? null : clouds(r, r.nextInt(10) == 0 ? 0 : 1 + r.nextInt(4), level.time);
                for (int frame = 0; frame < 2000; frame++) {
                    String at = "run " + run + " frame " + frame;
                    SmokeClient.current = r.nextInt(200) == 0 ? null : all;
                    Minecraft.I.level = r.nextInt(200) == 0 ? null : level;
                    if (r.nextInt(50) == 0) level.time += r.nextInt(10);
                    // in the boxes mostly, sometimes outside them
                    boolean near = r.nextInt(5) != 0;
                    camera.p.x = near ? f(r, SmokeGrid.OX - 4, SmokeGrid.OX + 8) : f(r, -3, SmokeGrid.SX + 6);
                    camera.p.y = near ? f(r, SmokeGrid.OY, SmokeGrid.OY + 5) : f(r, -1, SmokeGrid.SY + 1);
                    camera.p.z = near ? f(r, SmokeGrid.OZ - 4, SmokeGrid.OZ + 8) : f(r, -3, SmokeGrid.SZ + 6);
                    float seconds = switch (r.nextInt(8)) {
                        case 0 -> 0F;
                        case 1 -> f(r, 0, 0.002);
                        case 2 -> f(r, 0.1, 0.5);
                        default -> f(r, 0.004, 0.05);
                    };
                    Old.frame(camera, seconds);
                    Now.frame(camera, seconds);
                    assertEquals(bits(Old.atCamera()), bits(Now.atCamera()), at + " atCamera");
                    assertEquals(bits(Old.density), bits(Now.F.density), at + " density");
                    assertEquals(Old.rgb, Now.F.rgb, at + " rgb");
                    assertEquals(bits(Old.light), bits(Now.F.light), at + " light");
                    assertEquals(Old.frameStamp, Now.F.frameStamp, at + " frameStamp");
                    if (Old.density > 0.3F) dense++;
                    if (all != null && all.clouds().stream().anyMatch(c -> c.catchingUp(level.time))) behind++;
                    if (Old.density > 0F && Old.rgb != SmokeKind.SMOKE.rgb()) gasDensest++;
                    ViewportEvent.RenderFog a = new ViewportEvent.RenderFog(), b = new ViewportEvent.RenderFog();
                    float[] dist = {f(r, -8, 30), f(r, 0, 300), f(r, -8, 30), f(r, 0, 300), f(r, 0, 300), f(r, 0, 400)};
                    if (r.nextInt(10) == 0) dist[r.nextInt(6)] = r.nextBoolean() ? 1.5F : 0F;
                    for (ViewportEvent.RenderFog e : new ViewportEvent.RenderFog[] {a, b}) {
                        FogData d = e.getFogData();
                        d.environmentalStart = dist[0];
                        d.environmentalEnd = dist[1];
                        d.renderDistanceStart = dist[2];
                        d.renderDistanceEnd = dist[3];
                        d.skyEnd = dist[4];
                        d.cloudEnd = dist[5];
                    }
                    Old.fog(a);
                    Now.fog(b);
                    float[] fa = a.f.all(), fb = b.f.all();
                    for (int i = 0; i < 6; i++) assertEquals(bits(fa[i]), bits(fb[i]), at + " fog " + i);
                    if (!Arrays.equals(fa, dist)) fogged++;
                    ViewportEvent.ComputeFogColor ca = new ViewportEvent.ComputeFogColor(), cb = new ViewportEvent.ComputeFogColor();
                    ca.r = cb.r = f(r, 0, 1);
                    ca.g = cb.g = f(r, 0, 1);
                    ca.b = cb.b = f(r, 0, 1);
                    Old.color(ca);
                    Now.color(cb);
                    assertEquals(bits(ca.r), bits(cb.r), at + " red");
                    assertEquals(bits(ca.g), bits(cb.g), at + " green");
                    assertEquals(bits(ca.b), bits(cb.b), at + " blue");
                    SmokeRender.volume = r.nextInt(3) == 0;
                    GuiGraphicsExtractor ga = new GuiGraphicsExtractor(), gb = new GuiGraphicsExtractor();
                    Old.layer(ga, new DeltaTracker());
                    Now.layer(gb, new DeltaTracker());
                    assertTrue(Arrays.equals(ga.seen(), gb.seen()), at + " layer " + Arrays.toString(ga.seen()) + " " + Arrays.toString(gb.seen()));
                    if (ga.fills > 0) layers++;
                }
            }
        } finally {
            SmokeClient.current = null;
            Minecraft.I.level = null;
        }
        System.out.println("SmokeFogSameTest: dense frames " + dense + ", fog closed " + fogged + ", layers " + layers + ", a gas's colour " + gasDensest + ", a cloud behind " + behind);
        assertTrue(dense > 700 && fogged > 3000 && layers > 2000 && gasDensest > 500 && behind > 10000, dense + " " + fogged + " " + layers + " " + gasDensest + " " + behind);
    }

    // the edges the long runs hardly land on, by the old text's numbers: a density eased to just 0.002 stays, 0.05
    // draws no layer and closes no fog, and a density equal to the shown eases nowhere
    @Test
    void edgesAsBefore() {
        SmokeFogBase f = new SmokeFogBase();
        f.ease(0.002F, 0.5F);
        assertEquals(0.002F, f.atCamera());
        f.ease(0.0019F, 0.5F);
        assertEquals(0F, f.atCamera());
        f.ease(0.05F, 0.5F);
        assertEquals(0.05F, f.atCamera());
        assertTrue(!f.layerShown());
        assertEquals(0F, f.amount());
        f.ease(0.04F, 0.5F);
        assertTrue(!f.layerShown());
        assertEquals(0F, f.amount());
        f.ease(0.0500001F, 0.5F);
        assertTrue(f.layerShown());
    }

    // bytes for 1000 frames each, interpreted, by stage: the frame with no clouds, the frame in smoke, fog, colour, the
    // layer (drawn); new nowhere more
    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("SmokeFogSameTest: bytes for 1000 frames interpreted (clear, in smoke, fog, colour, layer): old "
                + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            Scene a = new Scene();
            a.stages(0);
            a.stages(1);
            System.out.println(a.stages(0));
            System.out.println(a.stages(1));
        }
    }

    // ns a frame (frame in smoke, fog, colour, layer), old and new in turns, the median of 11 rounds: interpreted and
    // with C2 (printed; echo's bound, 10 %, is read off the line, a timing being no test)
    @Test
    void frameTime() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        for (String mode : new String[] {"-Xint", "-XX:+UseSerialGC"}) {
            Process pr = new ProcessBuilder(java, mode, "-cp", System.getProperty("java.class.path"), Time.class.getName(), mode.equals("-Xint") ? "200" : "100000")
                    .redirectErrorStream(true).start();
            String out = new String(pr.getInputStream().readAllBytes());
            assertEquals(0, pr.waitFor(), out);
            String[] line = out.trim().split("\n");
            System.out.println("SmokeFogSameTest: ns a frame " + (mode.equals("-Xint") ? "interpreted" : "C2") + ": " + line[line.length - 1]);
        }
    }

    static final class Time {
        public static void main(String[] args) {
            int n = Integer.parseInt(args[0]);
            Scene a = new Scene();
            long[][] t = new long[2][11];
            for (int round = -3; round < 11; round++) {
                for (int side = 0; side < 2; side++) {
                    long t0 = System.nanoTime();
                    for (int k = 0; k < n; k++) a.frame(side, k);
                    long dt = System.nanoTime() - t0;
                    if (round >= 0) t[side][round] = dt / n;
                }
            }
            Arrays.sort(t[0]);
            Arrays.sort(t[1]);
            System.out.println("old " + t[0][5] + " new " + t[1][5] + String.format(java.util.Locale.ROOT, " (%+.1f %%)", 100.0 * (t[1][5] - t[0][5]) / t[0][5]));
        }
    }

    // a still scene: four clouds, the camera at points in and around them, the events made before
    static final class Scene {
        final SmokeClouds all;
        final Level level = new Level();
        final Camera camera = new Camera();
        final double[] at = new double[3 * 64];
        final ViewportEvent.RenderFog fog = new ViewportEvent.RenderFog();
        final ViewportEvent.ComputeFogColor color = new ViewportEvent.ComputeFogColor();
        final GuiGraphicsExtractor g = new GuiGraphicsExtractor();
        final DeltaTracker delta = new DeltaTracker();

        Scene() {
            SplittableRandom r = new SplittableRandom(3);
            level.time = 1000;
            all = clouds(r, 4, level.time);
            for (int i = 0; i < 64; i++) {
                at[3 * i] = f(r, SmokeGrid.OX - 2, SmokeGrid.OX + 6);
                at[3 * i + 1] = f(r, SmokeGrid.OY, SmokeGrid.OY + 3);
                at[3 * i + 2] = f(r, SmokeGrid.OZ - 2, SmokeGrid.OZ + 6);
            }
            Minecraft.I.level = level;
            SmokeRender.volume = false;
        }

        void place(int k) {
            int i = k & 63;
            camera.p.x = at[3 * i];
            camera.p.y = at[3 * i + 1];
            camera.p.z = at[3 * i + 2];
        }

        void frame(int side, int k) {
            SmokeClient.current = all;
            place(k);
            FogData d = fog.f;
            d.environmentalStart = d.renderDistanceStart = 0F;
            d.environmentalEnd = d.renderDistanceEnd = d.skyEnd = d.cloudEnd = 192F;
            color.r = color.g = color.b = 0.6F;
            if (side == 0) {
                Old.frame(camera, 0.016F);
                Old.fog(fog);
                Old.color(color);
                Old.layer(g, delta);
            } else {
                Now.frame(camera, 0.016F);
                Now.fog(fog);
                Now.color(color);
                Now.layer(g, delta);
            }
        }

        String stages(int side) {
            var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long tid = Thread.currentThread().getId();
            // the eased density up first, so that fog, colour and the layer all do their work
            for (int k = 0; k < 200; k++) frame(side, k);
            StringBuilder out = new StringBuilder();
            for (int stage = 0; stage < 5; stage++) {
                SmokeClient.current = stage == 0 ? null : all;
                long b0 = bean.getThreadAllocatedBytes(tid);
                for (int k = 0; k < 1000; k++) {
                    if (stage <= 1) {
                        place(k);
                        if (side == 0) Old.frame(camera, 0F);
                        else Now.frame(camera, 0F);
                    } else if (stage == 2) {
                        if (side == 0) Old.fog(fog);
                        else Now.fog(fog);
                    } else if (stage == 3) {
                        if (side == 0) Old.color(color);
                        else Now.color(color);
                    } else {
                        if (side == 0) Old.layer(g, delta);
                        else Now.layer(g, delta);
                    }
                }
                out.append(stage == 0 ? "" : " ").append(bean.getThreadAllocatedBytes(tid) - b0);
            }
            if (g.fills == 0) throw new IllegalStateException("no layer drawn");
            return out.toString();
        }
    }
}
