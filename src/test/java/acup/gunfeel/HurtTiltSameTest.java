package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

/** core HurtTilt against GunHitClient.tilt's old expression on the game's Mth */
class HurtTiltSameTest {
    @Test
    void tilt() {
        var random = new Random(0x7117);
        double[] strengths = { 0, .25, .5, 1, Double.NaN };
        for (int i = 0; i < 50000; i++) {
            float h = i < 2400 ? i / 2000F - .1F : random.nextFloat() * 1.4F - .2F;
            double strength = i % 3 == 0 ? strengths[random.nextInt(strengths.length)] : random.nextDouble();
            float old = (float) (Mth.sin(h * h * h * h * Mth.PI) * 14.0 * strength);
            assertEquals(Float.floatToRawIntBits(old), Float.floatToRawIntBits(HurtTilt.tilt(h, strength)), h + " " + strength);
        }
    }
}
