package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

// H2: 26.2's ModelHits' turn before (Old, main's word for word, on stand-ins of Mth and Vec3) against core's ModelTurns,
// bit for bit; what it allocates interpreted (-Xint) no more. On the game's own Mth and Vec3: 26.2's ModelTurnsVec3Test.
@SuppressWarnings({"unused", "all"})
class ModelTurnsSameTest {
    record Vec3(double x, double y, double z) {
        Vec3 add(Vec3 o) {
            return new Vec3(x + o.x, y + o.y, z + o.z);
        }
    }

    static final class Mth {
        static float wrapDegrees(float v) {
            float f = v % 360F;
            if (f >= 180F) f -= 360F;
            if (f < -180F) f += 360F;
            return f;
        }
    }

    static final class Old {
    enum Turn { BODY, YAW, YAW_BACK, WORM, FIXED, SPIN }
    static double turnAngle(Turn turn, boolean client, float body, float yRotNow, long now, float yaw, float bodyYaw, float yRot, long tick) {
        return switch(turn) {
            case BODY -> turnAngle(client, body, yaw, bodyYaw);
            // taken at the drawn yRot: turned by yRot alone, as the body is (the client's body is not sent)
            case YAW -> turnAngle(client, yRotNow, yaw, yRot);
            case YAW_BACK -> -turnAngle(client, yRotNow, yaw, yRot);
            // the worm's bodies on the client and the server go each their own way: by yRot alone
            case WORM -> -Math.toRadians(Mth.wrapDegrees(yRotNow - yRot));
            case FIXED -> 0;
            case SPIN -> -Math.toRadians(Mth.wrapDegrees((float)(5 * Math.floorMod(now - tick, 72L))));
        };
    }

    static double turnAngle(boolean client, float currentYaw, float capturedYaw, float anchorYaw) {
        return Math.toRadians(Mth.wrapDegrees(currentYaw - (client ? anchorYaw : capturedYaw)));
    }

    static ModelBox world(ModelBox box,double cos,double sin,Vec3 position) {
        var origin=unturn(new Vec3(box.x(),box.y(),box.z()),cos,sin).add(position);
        var u=unturn(new Vec3(box.ux(),box.uy(),box.uz()),cos,sin);var v=unturn(new Vec3(box.vx(),box.vy(),box.vz()),cos,sin);var w=unturn(new Vec3(box.wx(),box.wy(),box.wz()),cos,sin);
        return new ModelBox(box.part(),origin.x,origin.y,origin.z,u.x,u.y,u.z,v.x,v.y,v.z,w.x,w.y,w.z,box.mesh());
    }
    static Vec3 unturn(Vec3 p, double angle) {
        return unturn(p, Math.cos(angle), Math.sin(angle));
    }
    // Для многих частей одной позы cos и sin считаются один раз.
    static Vec3 unturn(Vec3 p, double cos, double sin) {
        return new Vec3(cos * p.x + sin * p.z, p.y, -sin * p.x + cos * p.z);
    }
    }
    static final float[] ODD = {0F, -0F, 90F, -90F, 180F, -180F, Math.nextUp(180F), Math.nextDown(180F), Math.nextUp(-180F),
            Math.nextDown(-180F), 359F, 360F, -360F, 540F, -540F, 720F, 1e-30F, 1e9F, -1e9F, Float.MAX_VALUE, Float.NaN,
            Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};

    static float yaw(Random r) {
        return switch (r.nextInt(6)) {
            case 0 -> ODD[r.nextInt(ODD.length)];
            case 1 -> Float.intBitsToFloat(r.nextInt());
            case 2 -> r.nextInt(-720, 721);
            default -> r.nextFloat(-800F, 800F);
        };
    }

    static long tick(Random r) {
        return r.nextInt(8) == 0 ? r.nextLong() : r.nextInt(200000);
    }

    static double num(Random r) {
        return switch (r.nextInt(8)) {
            case 0 -> 0.0;
            case 1 -> -0.0;
            case 2 -> r.nextInt(50) == 0 ? Double.NaN : 1e300 * r.nextGaussian();
            default -> r.nextGaussian() * 3;
        };
    }

    static ModelBox box(Random r) {
        return new ModelBox("part" + r.nextInt(3), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), r.nextLong());
    }

    static void same(String what, double a, double b) {
        assertEquals(Double.doubleToLongBits(a), Double.doubleToLongBits(b), () -> what + ": " + a + " != " + b);
    }

    static void same(String what, ModelBox a, ModelBox b) {
        assertEquals(a.part(), b.part());
        assertEquals(a.mesh(), b.mesh());
        double[] x = {a.x(), a.y(), a.z(), a.ux(), a.uy(), a.uz(), a.vx(), a.vy(), a.vz(), a.wx(), a.wy(), a.wz()};
        double[] y = {b.x(), b.y(), b.z(), b.ux(), b.uy(), b.uz(), b.vx(), b.vy(), b.vz(), b.wx(), b.wy(), b.wz()};
        for (int i = 0; i < 12; i++) same(what + " " + i, x[i], y[i]);
    }

    @Test
    void anglesAsBefore() {
        Random r = new Random(31);
        Old.Turn[] old = Old.Turn.values();
        ModelTurns.Turn[] now = ModelTurns.Turn.values();
        assertEquals(old.length, now.length);
        for (int i = 0; i < old.length; i++) assertEquals(old[i].name(), now[i].name());
        int turned = 0, nan = 0;
        int[] seen = new int[old.length];
        for (int k = 0; k < 600000; k++) {
            int t = r.nextInt(old.length);
            boolean client = r.nextBoolean();
            float body = yaw(r), yRotNow = yaw(r), y = yaw(r), bodyYaw = yaw(r), yRot = yaw(r);
            long time = tick(r), at = r.nextBoolean() ? time - r.nextInt(300) + 100 : tick(r);
            double a = Old.turnAngle(old[t], client, body, yRotNow, time, y, bodyYaw, yRot, at);
            same(old[t] + " " + client, a, ModelTurns.turnAngle(now[t], client, body, yRotNow, time, y, bodyYaw, yRot, at));
            same("plain", Old.turnAngle(client, body, y, bodyYaw), ModelTurns.turnAngle(client, body, y, bodyYaw));
            if (a != 0) seen[t]++;
            if (Double.isNaN(a)) nan++;
        }
        for (int t = 0; t < seen.length; t++) assertTrue(old[t] == Old.Turn.FIXED ? seen[t] == 0 : seen[t] > 50000, old[t] + " " + seen[t]);
        assertTrue(nan > 1000, "nan " + nan);
    }

    @Test
    void boxesAsBefore() {
        Random r = new Random(32);
        for (int k = 0; k < 200000; k++) {
            double angle = r.nextInt(20) == 0 ? num(r) : r.nextGaussian() * 4, cos = Math.cos(angle), sin = Math.sin(angle);
            Vec3 p = new Vec3(num(r), num(r), num(r)), q = new Vec3(num(r), num(r), num(r));
            ModelBox b = box(r);
            same("world", Old.world(b, cos, sin, p), ModelTurns.world(b, cos, sin, p.x, p.y, p.z));
            Vec3 u = Old.unturn(q, cos, sin), v = Old.unturn(q, angle);
            same("unturn x", u.x, ModelTurns.unturnX(q.x, q.z, cos, sin));
            same("unturn z", u.z, ModelTurns.unturnZ(q.x, q.z, cos, sin));
            same("unturn angle x", v.x, ModelTurns.unturnX(q.x, q.z, Math.cos(angle), Math.sin(angle)));
        }
    }

    @Test
    void allocatesNoMore() throws Exception {
        String jvm = java.nio.file.Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process p = new ProcessBuilder(jvm, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName()).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        assertEquals(0, p.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] n = line[line.length - 1].split(" ");
        System.out.println("ModelTurnsSameTest: bytes interpreted (angles, world), old new: " + line[line.length - 1]);
        for (int i = 0; i < 4; i += 2) assertTrue(Long.parseLong(n[i + 1]) <= Long.parseLong(n[i]), out);
    }

    static final class Alloc {
        static final com.sun.management.ThreadMXBean BEAN = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();

        static long at() {
            return BEAN.getThreadAllocatedBytes(Thread.currentThread().getId());
        }

        public static void main(String[] args) {
            run();
            long[] n = run();
            System.out.println(n[0] + " " + n[1] + " " + n[2] + " " + n[3]);
        }

        static long[] run() {
            Random r = new Random(33);
            long[] n = new long[4];
            for (int k = 0; k < 20000; k++) {
                int t = r.nextInt(6);
                float a = yaw(r), b = yaw(r), c = yaw(r);
                ModelBox x = box(r);
                Vec3 p = new Vec3(num(r), num(r), num(r));
                double cos = Math.cos(a), sin = Math.sin(a);
                long s = at();
                Old.turnAngle(Old.Turn.values()[t], true, a, b, k, c, a, b, 3);
                n[0] += at() - s;
                s = at();
                ModelTurns.turnAngle(ModelTurns.Turn.values()[t], true, a, b, k, c, a, b, 3);
                n[1] += at() - s;
                s = at();
                Old.world(x, cos, sin, p);
                n[2] += at() - s;
                s = at();
                ModelTurns.world(x, cos, sin, p.x, p.y, p.z);
                n[3] += at() - s;
            }
            return n;
        }
    }
}
