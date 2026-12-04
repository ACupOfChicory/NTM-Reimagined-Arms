package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/**
 * FireCubes.write (its colours from tables worked out once where they can be) writes the buffer it wrote before (WRITE
 * below, as it was), byte for byte: the frame the same to the pixel.
 */
class FireCubesWriteTest {
    private static final int CAP = 3000;

    // FireCubes.write as it was (the reference)
    private static long WRITE(FireCubes c, ByteBuffer glow, ByteBuffer dark, double cx, double cy, double cz, float fx, float fy, float fz, float near) {
        float ox = (float) (c.ax - cx), oy = (float) (c.ay - cy), oz = (float) (c.az - cz);
        int nGlow = 0, nDark = 0;
        int glowRoom = glow.remaining() / FireCubes.STRIDE, darkRoom = dark.remaining() / FireCubes.STRIDE;
        long glowAt = MemoryUtil.memAddress(glow), darkAt = MemoryUtil.memAddress(dark);
        float near2 = near * near, last = FireCubes.LUT_N - 1;
        for (int i = 0; i < c.count; i++) {
            float px = c.x[i] + ox, py = c.y[i] + oy, pz = c.z[i] + oz;
            if (px * fx + py * fy + pz * fz < -0.06F) continue;
            int ramp = c.type[i];
            float[] lut = FireCubes.LUT[ramp];
            float h = c.held[i], at, fade = 1F;
            if (h == 0F) at = Math.min(1F, c.age[i] / c.life[i]);
            else if (h < 0F && c.rise[i] == 0F) {
                at = -h + (0.6F + h) * Math.min(1F, c.age[i] / c.life[i]);
                fade = Math.min(1F, (c.life[i] - c.age[i]) / 0.4F);
            } else at = Math.abs(h);
            int k4 = (int) (at * last + 0.5F) << 2;
            float a = lut[k4 + 3] * fade;
            float d2 = px * px + py * py + pz * pz;
            if (d2 < near2) a *= Math.max(0F, (float) Math.sqrt(d2) / near * 2F - 1F);
            if (a <= 0.004F) continue;
            int rgba;
            long to;
            if (ramp == FireCubes.BLACK) {
                if (nDark >= darkRoom) continue;
                rgba = FireCubes.unit(lut[k4]) | FireCubes.unit(lut[k4 + 1]) << 8 | FireCubes.unit(lut[k4 + 2]) << 16 | FireCubes.unit(a) << 24;
                to = darkAt + (long) nDark++ * FireCubes.STRIDE;
            } else {
                if (nGlow >= glowRoom) continue;
                float d = c.day[i], k = a * (FireCubes.GLOW - FireCubes.DAY_DIM * d);
                rgba = FireCubes.unit(lut[k4] * k) | FireCubes.unit(lut[k4 + 1] * k) << 8 | FireCubes.unit(lut[k4 + 2] * k) << 16 | FireCubes.unit(a * d) << 24;
                to = glowAt + (long) nGlow++ * FireCubes.STRIDE;
            }
            // (12-04: the size's code in the centre's lowest bits, x's three, y's three, z's two)
            int code = c.size[i] & 255;
            MemoryUtil.memPutInt(to, Float.floatToRawIntBits(px) & ~7 | code & 7);
            MemoryUtil.memPutInt(to + 4, Float.floatToRawIntBits(py) & ~7 | code >> 3 & 7);
            MemoryUtil.memPutInt(to + 8, Float.floatToRawIntBits(pz) & ~3 | code >> 6 & 3);
            MemoryUtil.memPutInt(to + 12, rgba);
        }
        return (long) nDark << 32 | nGlow;
    }

    // the same new cubes into both: all ramps; burning, the stream's core (held above 0), falling drops and lying lumps
    // (held below 0, rise above 0 or 0); short lives (so cubes die mid-pass), near the eye, behind it, far
    private static void spawn(Random r, int n, FireCubes... into) {
        for (int k = 0; k < n; k++) {
            double wx = 100 + r.nextGaussian() * 4, wy = 64 + r.nextDouble() * 3, wz = -50 + r.nextGaussian() * 4;
            if (r.nextInt(20) == 0) {
                wx = 100 + r.nextGaussian() * 0.2;
                wy = 65.6 + r.nextGaussian() * 0.2;
                wz = -50 + r.nextGaussian() * 0.2;
            }
            float sx = (float) r.nextGaussian(), sy = r.nextFloat() * 2, sz = (float) r.nextGaussian();
            float life = r.nextInt(4) == 0 ? 0.02F + r.nextFloat() * 0.05F : 0.3F + r.nextFloat() * 1.5F;
            int ramp = r.nextInt(5), kind = r.nextInt(6);
            float hold = kind == 0 ? 0.1F + r.nextFloat() * 0.8F : kind == 1 ? -(0.1F + r.nextFloat() * 0.5F) : 0F;
            float up = kind == 1 && r.nextBoolean() ? 0F : r.nextFloat() * 9.8F;
            float day = r.nextInt(3) == 0 ? 0F : r.nextInt(2) == 0 ? 1F : r.nextFloat(), seed = r.nextFloat() * 10;
            for (FireCubes c : into) c.spawn(wx, wy, wz, sx, sy, sz, life, 64.0, ramp, seed, up, day, hold);
        }
    }

    @Test
    void writeIsAsItWas() {
        Random r = new Random(4);
        FireCubes a = new FireCubes(CAP), b = new FireCubes(CAP);
        spawn(r, 2000, a, b);
        a.step(0.03F, 1F);
        b.step(0.03F, 1F);
        ByteBuffer ga = ByteBuffer.allocateDirect(CAP * FireCubes.STRIDE).order(ByteOrder.nativeOrder()), da = ByteBuffer.allocateDirect(CAP * FireCubes.STRIDE)
                .order(ByteOrder.nativeOrder());
        ByteBuffer gb = ByteBuffer.allocateDirect(CAP * FireCubes.STRIDE).order(ByteOrder.nativeOrder()), db = ByteBuffer.allocateDirect(CAP * FireCubes.STRIDE)
                .order(ByteOrder.nativeOrder());
        // over frames (lumps landing and fading, cubes dying), the eye moving among them, near and far, day 0, 1 and between
        for (int f = 0; f < 150; f++) {
            if (f % 10 == 0) spawn(r, 300, a, b);
            a.step(0.02F, 1F + f * 0.02F);
            b.step(0.02F, 1F + f * 0.02F);
            double cx = 100.2 + Math.sin(f * 0.1) * 2, cz = -50.3 + Math.cos(f * 0.1) * 2;
            float fx = (float) Math.sin(f * 0.21), fz = (float) Math.cos(f * 0.21);
            for (java.nio.ByteBuffer z : new java.nio.ByteBuffer[] {ga, da, gb, db}) MemoryUtil.memSet(MemoryUtil.memAddress(z), 0x5A, z.capacity());
            int darkRoom = f % 3 == 0 ? 40 : CAP;
            da.limit(darkRoom * FireCubes.STRIDE);
            db.limit(darkRoom * FireCubes.STRIDE);
            assertEquals(WRITE(a, ga, da, cx, 65.62, cz, fx, 0F, fz, CpuCubes.NEAR), CpuCubes.write(b, gb, db, cx, 65.62, cz, fx, 0F, fz, CpuCubes.NEAR), "frame " + f);
            da.limit(da.capacity());
            db.limit(db.capacity());
            assertEquals(ga, gb, "frame " + f + ": glow's bytes");
            assertEquals(da, db, "frame " + f + ": dark's bytes");
        }
    }
}
