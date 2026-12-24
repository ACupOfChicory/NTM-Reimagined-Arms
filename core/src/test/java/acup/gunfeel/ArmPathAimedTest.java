package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.TreeSet;
import org.junit.jupiter.api.Test;

// armRightPathAimed = false: the right hand goes its path from the hip and is at its grip while the gun is aimed
class ArmPathAimedTest {
    // weight, point, side, shoulder's shift, contact, roll, contact's corner (ArmTimeline.pathState)
    private static final float[] PATH = {.8F, 1F, 2F, 3F, 0F, -1F, 0F, .5F, -.5F, .25F, 1F, 12F, .1F, .2F, .3F};

    @Test
    void theHandLeavesThePathAsTheGunIsAimed() {
        assertSame(PATH, ArmTimeline.unlessAimed(PATH, 0F));
        assertNull(ArmTimeline.unlessAimed(PATH, 1F));
        assertNull(ArmTimeline.unlessAimed(null, .5F));
        float[] kept = PATH.clone(), last = PATH;
        for (float aim = .01F; aim < 1F; aim += .01F) {
            float[] now = ArmTimeline.unlessAimed(PATH, aim);
            // the weight, the shoulder's shift and the contact go to nothing without a jump; where the path is does not change
            for (int j = 0; j < now.length; j++) {
                if (j == 0 || j >= 7 && j <= 10) assertEquals(PATH[j] * (1F - aim), now[j], 1e-6F, "number " + j);
                else assertEquals(PATH[j], now[j], "number " + j);
                assertEquals(last[j], now[j], .011F, "number " + j + " aim " + aim);
            }
            last = now;
        }
        assertArrayEquals(kept, PATH, "the path itself is left as it was");
    }

    @Test
    void onlyTheGunsThatAskForIt() throws Exception {
        var p = ArmReplayTest.jar();
        var off = new TreeSet<String>();
        try {
            for (String k : p.stringPropertyNames()) {
                if (!k.endsWith(".armRightPathAimed")) continue;
                String gun = k.substring(0, k.lastIndexOf('.'));
                Config.select(gun);
                assertEquals(Boolean.parseBoolean(p.getProperty(k)), Config.armRightPathAimed, gun);
                // a path that is followed smoothly only: without armPathBlend it ends at the grip in another pose
                assertTrue(Config.armPathBlend, gun);
                assertFalse(Config.armRightPath.isEmpty(), gun);
                if (!Config.armRightPathAimed) off.add(gun);
            }
            assertTrue(off.contains("hbm:gun_mas36"), off.toString());
            Config.select("gunfeel:no_such_gun");
            assertTrue(Config.armRightPathAimed, "on by default");
        } finally {
            Config.select("gunfeel:no_such_gun");
        }
    }
}
