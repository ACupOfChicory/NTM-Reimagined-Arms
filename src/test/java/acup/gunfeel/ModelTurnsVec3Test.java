package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import java.util.stream.IntStream;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

// H2: the old turn of ModelHits (Old, main's word for word) on the game's own Mth and Vec3 against core's ModelTurns and
// ModelHits' own unturn, bit for bit; wrapDegrees over every float there is.
@SuppressWarnings("all")
class ModelTurnsVec3Test {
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
    static long bits(double d) {
        return Double.doubleToLongBits(d);
    }

    // all 2^32 floats, NaN as NaN
    @Test
    @Tag("slow")
    void wrapDegreesOfEveryFloatAsTheGames() {
        long bad = IntStream.range(0, 4096).parallel().mapToLong(c -> {
            long n = 0;
            for (int i = 0, at = c << 20; i < 1 << 20; i++) {
                float f = Float.intBitsToFloat(at + i);
                if (Float.floatToIntBits(Mth.wrapDegrees(f)) != Float.floatToIntBits(ModelTurns.wrapDegrees(f))) n++;
            }
            return n;
        }).sum();
        assertEquals(0, bad);
    }

    @Test
    void anglesOnTheGamesMthAsBefore() {
        Random r = new Random(41);
        for (int k = 0; k < 300000; k++) {
            int t = r.nextInt(6);
            float[] f = new float[5];
            for (int i = 0; i < 5; i++) f[i] = r.nextInt(8) == 0 ? Float.intBitsToFloat(r.nextInt()) : r.nextFloat(-800F, 800F);
            boolean client = r.nextBoolean();
            long now = r.nextInt(100000), tick = now - r.nextInt(400) + 100;
            assertEquals(bits(Old.turnAngle(Old.Turn.values()[t], client, f[0], f[1], now, f[2], f[3], f[4], tick)),
                    bits(ModelTurns.turnAngle(ModelTurns.Turn.values()[t], client, f[0], f[1], now, f[2], f[3], f[4], tick)));
        }
    }

    static double num(Random r) {
        return switch (r.nextInt(8)) {
            case 0 -> 0.0;
            case 1 -> -0.0;
            default -> r.nextGaussian() * 3;
        };
    }

    @Test
    void pointsOnTheGamesVec3AsBefore() throws Exception {
        var unturn = ModelHits.class.getDeclaredMethod("unturn", Vec3.class, double.class);
        unturn.setAccessible(true);
        var world = ModelHits.class.getDeclaredMethod("world", ModelBox.class, double.class, double.class, Vec3.class);
        world.setAccessible(true);
        Random r = new Random(42);
        for (int k = 0; k < 100000; k++) {
            double angle = r.nextGaussian() * 4, cos = Math.cos(angle), sin = Math.sin(angle);
            Vec3 p = new Vec3(num(r), num(r), num(r)), q = new Vec3(num(r), num(r), num(r));
            ModelBox b = new ModelBox("p", num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), num(r), r.nextLong());
            Vec3 o = Old.unturn(q, angle), n = (Vec3) unturn.invoke(null, q, angle);
            assertEquals(bits(o.x), bits(n.x));
            assertEquals(bits(o.y), bits(n.y));
            assertEquals(bits(o.z), bits(n.z));
            ModelBox a = Old.world(b, cos, sin, p), c = (ModelBox) world.invoke(null, b, cos, sin, p);
            double[] x = {a.x(), a.y(), a.z(), a.ux(), a.uy(), a.uz(), a.vx(), a.vy(), a.vz(), a.wx(), a.wy(), a.wz()};
            double[] y = {c.x(), c.y(), c.z(), c.ux(), c.uy(), c.uz(), c.vx(), c.vy(), c.vz(), c.wx(), c.wy(), c.wz()};
            for (int i = 0; i < 12; i++) assertEquals(bits(x[i]), bits(y[i]), i + "");
        }
    }
}
