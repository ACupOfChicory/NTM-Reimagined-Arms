package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

/** core's legs against 26.2's AiMoveControl as it was before (its numbers copied here, Mth.DEG_TO_RAD as a float) */
class AiLegsTest {
    // ---- the old control's arithmetic, as it stood in AiMoveControl
    static final class Old {
        int jumpsHere;
        double jumpX, jumpZ;
        int lastJump = Integer.MIN_VALUE / 2;
        int turnUntil = Integer.MIN_VALUE;
        boolean stuck;

        void jumped(int age, double x, double z) {
            double dx = x - jumpX, dz = z - jumpZ;
            boolean again = age - lastJump <= 40;
            lastJump = age;
            if (jumpsHere > 0 && again && dx * dx + dz * dz <= 0.5 * 0.5) jumpsHere++;
            else {
                jumpsHere = 1;
                jumpX = x;
                jumpZ = z;
            }
            if (jumpsHere >= 3) {
                jumpsHere = 0;
                stuck = true;
                turnUntil = age + 30;
            }
        }

        static float[] steer(double x, double z, double wx, double wz, float yaw, float s) {
            double dx = wx - x, dz = wz - z, len = Math.sqrt(dx * dx + dz * dz);
            if (len < 1e-4) return null;
            double r = yaw * 0.017453292F, sin = Math.sin(r), cos = Math.cos(r), ux = dx / len, uz = dz / len;
            return new float[] {(float) ((uz * cos - ux * sin) * s), (float) ((ux * cos + uz * sin) * s)};
        }

        static float[] water(float xxa, float zza, double speedModifier) {
            double len = Math.sqrt(xxa * xxa + zza * zza);
            if (len < 1e-4) return null;
            double k = Math.min(1.0, speedModifier) / len;
            return new float[] {(float) (xxa * k), (float) (zza * k)};
        }

        /** -1 walk, 0 jump only, 1 hold (and jump), 2 hold */
        static int ladder(double dy, boolean column, boolean onGround, double maxUpStep) {
            boolean off = dy > 0 && !column && !onGround;
            if (Math.abs(dy) < (column || off ? 0.05 : 0.5)) return -1;
            if (off && dy < 0.5) return 0;
            if (!column && onGround && (dy < 0 || dy <= maxUpStep)) return -1;
            return dy > 0 ? 1 : 2;
        }

        static int advance(double y, int ny, boolean after, int afterY) {
            if (y >= ny - 0.05 && y < ny + 0.5 && after && afterY > ny) return 1;
            else if (Math.abs(y - ny) < 0.5 && after && afterY < ny) return 1;
            return 0;
        }
    }

    @Test void stuckAndTurnedAsBefore() {
        var rnd = new SplittableRandom(7);
        for (int run = 0; run < 200; run++) {
            var legs = new AiLegs();
            var old = new Old();
            int age = rnd.nextInt(1000);
            double x = rnd.nextDouble(-50, 50), z = rnd.nextDouble(-50, 50);
            for (int i = 0; i < 60; i++) {
                age += rnd.nextInt(60);
                x += rnd.nextDouble(-0.6, 0.6);
                z += rnd.nextDouble(-0.6, 0.6);
                legs.jumped(age, x, z);
                old.jumped(age, x, z);
                boolean s = old.stuck;
                old.stuck = false;
                assertEquals(s, legs.stuck(), "run " + run + " jump " + i);
                for (int d = -1; d <= 31; d += 8) assertEquals(age + d < old.turnUntil, legs.turned(age + d));
            }
        }
    }

    @Test void facingIsReadOnce() {
        var legs = new AiLegs();
        assertFalse(legs.takeFacing());
        legs.face(123.5F);
        assertTrue(legs.takeFacing());
        assertEquals(123.5F, legs.faceYaw());
        assertFalse(legs.takeFacing());
    }

    @Test void steerAndWaterBitForBit() {
        var rnd = new SplittableRandom(11);
        var legs = new AiLegs();
        for (int i = 0; i < 100_000; i++) {
            double x = rnd.nextDouble(-1e4, 1e4), z = rnd.nextDouble(-1e4, 1e4);
            double wx = x + (i % 50 == 0 ? rnd.nextDouble(-1e-4, 1e-4) : rnd.nextDouble(-20, 20)), wz = z + (i % 50 == 0 ? 0 : rnd.nextDouble(-20, 20));
            float yaw = (float) rnd.nextDouble(-720, 720), s = (float) rnd.nextDouble(0, 0.5);
            float[] o = Old.steer(x, z, wx, wz, yaw, s);
            assertEquals(o != null, legs.steer(x, z, wx, wz, yaw, s));
            if (o != null) {
                assertEquals(Float.floatToRawIntBits(o[0]), Float.floatToRawIntBits(legs.zza));
                assertEquals(Float.floatToRawIntBits(o[1]), Float.floatToRawIntBits(legs.xxa));
            }
            float xxa = i % 40 == 0 ? 0 : (float) rnd.nextDouble(-1, 1), zza = i % 40 == 0 ? 0 : (float) rnd.nextDouble(-1, 1);
            double mod = i % 7 == 0 ? 0 : rnd.nextDouble(0, 1.6);
            float[] w = Old.water(xxa, zza, mod);
            double k = AiLegs.waterScale(xxa, zza, mod);
            assertEquals(w == null, Double.isNaN(k));
            if (w != null) {
                assertEquals(Float.floatToRawIntBits(w[0]), Float.floatToRawIntBits((float) (xxa * k)));
                assertEquals(Float.floatToRawIntBits(w[1]), Float.floatToRawIntBits((float) (zza * k)));
            }
        }
    }

    @Test void ladderAsBefore() {
        var rnd = new SplittableRandom(13);
        for (int i = 0; i < 200_000; i++) {
            double dy = i % 3 == 0 ? rnd.nextInt(-4, 5) * 0.025 : rnd.nextDouble(-3, 3);
            boolean column = rnd.nextBoolean(), ground = rnd.nextBoolean();
            double step = rnd.nextBoolean() ? 0.6 : 1.0;
            int o = Old.ladder(dy, column, ground, step), n = AiLegs.ladder(dy, column, ground, step);
            int mapped = n == AiLegs.LADDER_WALK ? -1 : n == AiLegs.LADDER_JUMP ? 0 : dy > 0 ? 1 : 2;
            assertEquals(o, mapped, "dy " + dy + " column " + column + " ground " + ground);
            int ny = rnd.nextInt(-10, 10), ay = ny + rnd.nextInt(-2, 3);
            double y = ny + (i % 2 == 0 ? rnd.nextInt(-3, 12) * 0.05 : rnd.nextDouble(-1, 1));
            boolean after = rnd.nextInt(5) > 0;
            assertEquals(Old.advance(y, ny, after, ay) == 1, AiLegs.upAtRung(y, ny, after, ay) || AiLegs.downAtRung(y, ny, after, ay));
        }
        for (double d : new double[] {-1, -0.2, -0.01, 0, 0.01, 0.2, 1}) assertEquals(Math.clamp(d * 0.3, -0.05, 0.05), AiLegs.toMiddle(d));
    }
}
