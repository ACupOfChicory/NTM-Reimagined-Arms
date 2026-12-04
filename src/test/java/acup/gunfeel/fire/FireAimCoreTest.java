package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import net.minecraft.world.phys.Vec3;

/**
 * FireAim in core (Vec3d, GameMath) follows a shooter's aim and finds its bullets' lag and the gun's offset as
 * FireStream.Aim did on 26.2 (FireAimOld): shooters turning slow and fast, across ±180°, looking up and down, walking;
 * their bullets fired some ticks back with a spread, some first seen ticks out of the gun; every number the same.
 */
class FireAimCoreTest {
    private static void same(Vec3 a, Vec3d b, String at) {
        assertEquals(a.x, b.x(), 0, at + " x");
        assertEquals(a.y, b.y(), 0, at + " y");
        assertEquals(a.z, b.z(), 0, at + " z");
    }

    @Test
    void aimsAsOn262() {
        Random r = new Random(29);
        int lagsFound = 0, leads = 0;
        for (int shooter = 0; shooter < 60; shooter++) {
            var a = new FireAimOld.Aim();
            var b = new FireAim();
            float yaw = r.nextFloat() * 360 - 180, pitch = r.nextFloat() * 120 - 60, turn = 0;
            double ex = r.nextGaussian() * 100, ey = 70 + r.nextDouble(), ez = r.nextGaussian() * 100;
            long t = r.nextInt(100000);
            int trueLag = r.nextInt(5);
            float spread = r.nextInt(3) == 0 ? 0F : r.nextFloat() * 0.05F;
            double side = r.nextGaussian() * 0.3, up = -0.1 + r.nextGaussian() * 0.1, on = 0.5 + r.nextDouble();
            double mult = 0.5 + r.nextDouble() * 2;
            for (int k = 0; k < 300; k++) {
                String at = "shooter " + shooter + " tick " + k;
                if (r.nextInt(20) == 0) turn = (float) r.nextGaussian() * (r.nextBoolean() ? 2 : 25);
                yaw += turn + (float) r.nextGaussian();
                if (yaw > 180) yaw -= 360;
                if (yaw < -180) yaw += 360;
                pitch = Math.max(-90, Math.min(90, pitch + (float) r.nextGaussian() * 3));
                ex += r.nextGaussian() * 0.2;
                ez += r.nextGaussian() * 0.2;
                // now and then the same tick again (put twice), now and then a tick missed
                if (r.nextInt(10) != 0) t += r.nextInt(8) == 0 ? 2 : 1;
                // (the raw yaw, not wrapped, now and then: the player's own is not)
                float y = r.nextInt(6) == 0 ? yaw + 720 : yaw;
                a.put(t, y, pitch, new Vec3(ex, ey, ez));
                b.put(t, y, pitch, ex, ey, ez);
                assertEquals(a.n, b.n, at);
                assertEquals(a.head, b.head, at);
                double q = t - r.nextDouble() * 14;
                assertEquals(Float.floatToRawIntBits(a.yawAt(q)), Float.floatToRawIntBits(b.yawAt(q)), at + " yaw");
                assertEquals(Float.floatToRawIntBits(a.pitchAt(q)), Float.floatToRawIntBits(b.pitchAt(q)), at + " pitch");
                same(a.dir(q), b.dir(q), at + " dir");
                same(a.eye(q), b.eye(q), at + " eye");
                if (r.nextInt(3) != 0) continue;
                // a bullet: its heading the aim some ticks back, off by its spread; where first seen a tick (or more) out
                long born = t - r.nextInt(2);
                Vec3 h = a.dir(born - trueLag - r.nextDouble());
                Vec3 d = h.add(r.nextGaussian() * spread, r.nextGaussian() * spread, r.nextGaussian() * spread).normalize();
                double len = 0.4 + r.nextDouble() * 3;
                double mx = d.x * len, my = d.y * len, mz = d.z * len;
                int ticksOut = r.nextInt(5) == 0 ? 1 + r.nextInt(3) : 0;
                Vec3 e = a.eye(born - trueLag);
                Vec3 off = new Vec3(side, up, on).xRot(-pitch * (float) (Math.PI / 180)).yRot(-yaw * (float) (Math.PI / 180));
                double bx = e.x + off.x + mx * mult * (1 + ticksOut), by = e.y + off.y + my * mult * (1 + ticksOut), bz = e.z + off.z + mz * mult * (1 + ticksOut);
                double fa = a.fired(born, d.x, d.y, d.z, spread), fb = b.fired(born, d.x, d.y, d.z, spread);
                assertEquals(fa, fb, 0, at + " fired");
                assertEquals(a.lag, b.lag, 0, at + " lag");
                assertEquals(a.nLag, b.nLag, at + " lags");
                same(a.origin(fa, bx, by, bz, mx, my, mz, mult), b.origin(fb, bx, by, bz, mx, my, mz, mult), at + " origin");
                assertEquals(a.lastLead, b.lastLead, at + " lead");
                assertEquals(a.sx, b.sx, 0, at + " sx");
                assertEquals(a.sy, b.sy, 0, at + " sy");
                assertEquals(a.sz, b.sz, 0, at + " sz");
                assertEquals(a.offKnown, b.offKnown, at);
                assertEquals(a.lastFired, b.lastFired, at);
                if (a.nLag >= 3) lagsFound++;
                if (a.lastLead > 0) leads++;
            }
        }
        assertTrue(lagsFound > 500 && leads > 50, lagsFound + " " + leads);
    }
}
