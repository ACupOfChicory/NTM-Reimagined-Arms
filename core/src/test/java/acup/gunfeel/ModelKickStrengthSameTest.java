package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

// 26.2's ModelRecoil.shot as it was (main d700e9a): its kick's strength and looseness from the settings, the aim and
// prone's share, against core's ModelKick.strength and loose, bit for bit
class ModelKickStrengthSameTest {
    @Test
    void strengthAsBefore() {
        SplittableRandom r = new SplittableRandom(3);
        float[] edges = {0F, -0F, 1F, 0.5F, 2F, -1F, Float.NaN, Float.MIN_VALUE, Float.MAX_VALUE};
        for (int i = 0; i < 200_000; i++) {
            float kick = i < 729 ? edges[i % 9] : (float) r.nextDouble(-1, 3), ads = i < 729 ? edges[i / 9 % 9] : (float) r.nextDouble(0, 2),
                    prone = i < 729 ? edges[i / 81 % 9] : (float) r.nextDouble(0, 1.5);
            boolean aiming = r.nextBoolean();
            float old = kick * (aiming ? ads : 1F) * prone;
            assertEquals(Float.floatToRawIntBits(old), Float.floatToRawIntBits(ModelKick.strength(kick, ads, aiming, prone)), i + "");
            assertEquals(aiming ? 0.5F : 1F, ModelKick.loose(aiming));
        }
    }
}
