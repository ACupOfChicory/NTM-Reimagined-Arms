package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

// AiBotsBase.distance: the game's Entity.distanceTo (javap 26.2: each axis's difference made a float, the floats
// squared and summed, Mth.sqrt(float) as the double root made a float), not the double distance.
class AiBotsDistanceTest {
    private static Body at(double x, double y, double z) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "x" -> x;
            case "y" -> y;
            case "z" -> z;
            default -> throw new AssertionError(m.getName());
        });
    }

    @Test
    void theGamesFloatDistance() {
        java.util.Random r = new java.util.Random(3);
        int differ = 0;
        for (int i = 0; i < 10000; i++) {
            double ax = r.nextDouble() * 6e4 - 3e4, ay = r.nextDouble() * 300, az = r.nextDouble() * 6e4 - 3e4;
            double bx = ax + r.nextGaussian() * 30, by = ay + r.nextGaussian() * 5, bz = az + r.nextGaussian() * 30;
            float f = (float) (ax - bx), g = (float) (ay - by), h = (float) (az - bz);
            float game = (float) Math.sqrt(f * f + g * g + h * h);
            float core = AiBotsBase.distance(at(ax, ay, az), at(bx, by, bz));
            assertEquals(Float.floatToRawIntBits(game), Float.floatToRawIntBits(core), "at " + i);
            if ((float) Math.sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by) + (az - bz) * (az - bz)) != core) differ++;
        }
        // the float's sums are not the double's: the game's own arithmetic, not an equal one
        assertEquals(true, differ > 0, "some differ from the double distance");
    }
}
