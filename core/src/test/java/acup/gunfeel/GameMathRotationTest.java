package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Rotation boundaries remain usable without a game runtime; the version's test also checks every overload against Mth. */
class GameMathRotationTest {
    @Test
    void wrappingKeepsTheHalfTurnAndSignedZero() {
        for (int i : new int[] {-900, -540, -180, 180, 540, 900}) {
            assertEquals(-180, GameMath.wrapDegrees(i));
            assertEquals(-180F, GameMath.wrapDegrees((long) i));
            assertEquals(-180F, GameMath.wrapDegrees((float) i));
            assertEquals(-180.0, GameMath.wrapDegrees((double) i));
        }
        assertEquals(Float.floatToIntBits(-0F), Float.floatToIntBits(GameMath.wrapDegrees(-0F)));
        assertEquals(Double.doubleToLongBits(-0.0), Double.doubleToLongBits(GameMath.wrapDegrees(-0.0)));
        assertEquals(180F, GameMath.rotLerp(0.5F, 179F, -179F));
        assertEquals(180.0, GameMath.rotLerp(0.5, 179.0, -179.0));
        assertTrue(Float.isNaN(GameMath.wrapDegrees(Float.POSITIVE_INFINITY)));
        assertTrue(Double.isNaN(GameMath.wrapDegrees(Double.NaN)));
    }
}
