package acup.gunfeel.shock.client;

import java.util.Random;

import acup.gunfeel.ShapeMesh;
import net.minecraft.util.Mth;

// The shock's client code before its numbers went to core, copied line for line (main aaa9d59): ShockHud.arcs with
// ShockArcs.arc, ShockHud.draw's glitch numbers, ShockClient's waves, turn and shake. GuiShapes there is the mesh here.
final class OldShock {
    private OldShock() {
    }

    // ShockHud.arcs from the mesh on (new GuiShapes(g) ... s.submit(g))
    static void arcs(ShapeMesh s, float w, float h, float k, long ticks, long started) {
        float d = Math.min(w, h) * ShockArcs.VIGNETTE_DEPTH;
        int e = ShapeMesh.argb(ShockArcs.EDGE, ShockArcs.vignette(k)), o = ShockArcs.EDGE & 0xFFFFFF;
        s.quad(0, 0, e, w, 0, e, w - d, d, o, d, d, o);
        s.quad(w, h, e, 0, h, e, d, h - d, o, w - d, h - d, o);
        s.quad(0, h, e, 0, 0, e, d, d, o, d, h - d, o);
        s.quad(w, 0, e, w, h, e, w - d, h - d, o, w - d, d, o);
        Random r = new Random(ticks / ShockArcs.FRAME_TICKS * 0x9E3779B97F4A7C15L + started);
        for (int i = ShockArcs.arcs(k); i > 0; i--) {
            float[] p = arc(r, w, h);
            float a = k * p[p.length - 1];
            int glow = ShapeMesh.argb(ShockArcs.GLOW, 0.35F * a), core = ShapeMesh.argb(ShockArcs.CORE, 0.9F * a);
            for (int j = 0; j + 3 < p.length - 1; j += 2) {
                s.line(p[j], p[j + 1], p[j + 2], p[j + 3], 3F, glow);
                s.line(p[j], p[j + 1], p[j + 2], p[j + 3], 1F, core);
            }
        }
    }

    static float[] arc(Random r, float w, float h) {
        int side = r.nextInt(4);
        float t = 0.05F + r.nextFloat() * 0.9F;
        float x = side == 0 || side == 1 ? t * w : side == 2 ? 0F : w;
        float y = side == 2 || side == 3 ? t * h : side == 0 ? 0F : h;
        double a = (side == 0 ? Math.PI / 2 : side == 1 ? -Math.PI / 2 : side == 2 ? 0 : Math.PI) + (r.nextFloat() - 0.5F) * 1.2F;
        float len = (ShockArcs.LENGTH_MIN + r.nextFloat() * (ShockArcs.LENGTH_MAX - ShockArcs.LENGTH_MIN)) * Math.min(w, h);
        int n = 5 + r.nextInt(4);
        float[] p = new float[(n + 1) * 2 + 1];
        p[0] = x;
        p[1] = y;
        for (int i = 1; i <= n; i++) {
            a += (r.nextFloat() - 0.5F) * 0.5F;
            double j = a + (r.nextFloat() - 0.5F) * 1.4F;
            x = Math.clamp(x + (float) Math.cos(j) * len / n, 0F, w);
            y = Math.clamp(y + (float) Math.sin(j) * len / n, 0F, h);
            p[i * 2] = x;
            p[i * 2 + 1] = y;
        }
        p[p.length - 1] = 0.5F + r.nextFloat() * 0.5F;
        return p;
    }

    // ShockHud.draw's numbers, as the two putVec4 got them
    static final class Glitch {
        private final Random random;
        private long nextFrame;
        private float seed, shiftX, shiftY;

        Glitch(Random r) {
            random = r;
        }

        float[] frame(long now, float strength, int width, int height) {
            if (now >= nextFrame) {
                nextFrame = now + (40 + random.nextInt(70)) * 1_000_000L;
                seed = random.nextFloat() * 1000F;
                shiftX = (random.nextFloat() - 0.5F) * 0.03F;
                shiftY = (random.nextFloat() - 0.5F) * 0.02F;
            }
            float time = (now / 1_000_000L % 3_600_000L) / 1000F;
            float sx = (shiftX + (float) Math.sin(time * 71.0) * 0.004F) * strength;
            float sy = (shiftY + (float) Math.sin(time * 89.0 + 1.1) * 0.003F) * strength;
            return new float[] {time, strength, seed, (float) width / Math.max(1, height), sx, sy, width, height};
        }
    }

    // ShockClient's waves (start), the turn's yaw and pitch
    static final class View {
        private final Random random;
        private final float[] waves = new float[8];

        View(Random r) {
            random = r;
        }

        void start() {
            for (int i = 0; i < 2; i++) {
                waves[i * 4] = 0.35F + random.nextFloat() * 0.25F;
                waves[i * 4 + 1] = random.nextFloat() * Mth.TWO_PI;
                waves[i * 4 + 2] = 0.9F + random.nextFloat() * 0.6F;
                waves[i * 4 + 3] = random.nextFloat() * Mth.TWO_PI;
            }
        }

        float wave(int axis, float t) {
            int i = axis * 4;
            return 0.7F * Mth.sin(Mth.TWO_PI * waves[i] * t + waves[i + 1]) + 0.3F * Mth.sin(Mth.TWO_PI * waves[i + 2] * t + waves[i + 3]);
        }

        float yaw(float rate, float t, float dt) {
            return rate * wave(0, t) * dt;
        }

        float pitch(float rate, float t, float dt) {
            return rate * 0.45F * wave(1, t) * dt;
        }
    }

    // ShockClient.shake: yaw, pitch, roll
    static float[] shake(double t, float a) {
        float y = (float) (Math.sin(t * 83.0) * 0.6 + Math.sin(t * 151.0 + 1.3) * 0.4) * a;
        float x = (float) (Math.sin(t * 97.0 + 2.1) * 0.6 + Math.sin(t * 173.0 + 0.4) * 0.4) * a;
        float r = (float) Math.sin(t * 61.0 + 0.7) * a * 0.8F;
        return new float[] {y, x, r};
    }
}
