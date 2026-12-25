package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.TreeSet;
import org.junit.jupiter.api.Test;

// armRightPathAimed, armLeftPathAimed = false: in a shot the hand goes its path from the hip and is at its grip while the gun is aimed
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
                boolean right = k.endsWith(".armRightPathAimed");
                if (!right && !k.endsWith(".armLeftPathAimed")) continue;
                String gun = k.substring(0, k.lastIndexOf('.'));
                Config.select(gun);
                boolean aimed = right ? Config.armRightPathAimed : Config.armLeftPathAimed;
                assertEquals(Boolean.parseBoolean(p.getProperty(k)), aimed, gun);
                // a path that is followed smoothly only: without armPathBlend it ends at the grip in another pose
                assertTrue(Config.armPathBlend, gun);
                assertFalse((right ? Config.armRightPath : Config.armLeftPath).isEmpty(), gun);
                if (!aimed) off.add(gun + (right ? " right" : " left"));
            }
            assertTrue(off.containsAll(java.util.List.of("hbm:gun_mas36 right", "hbm:gun_g3 left",
                    "hbm:gun_star_f left", "hbm:gun_uzi left")), off.toString());
            Config.select("gunfeel:no_such_gun");
            assertTrue(Config.armRightPathAimed && Config.armLeftPathAimed, "on by default");
        } finally {
            Config.select("gunfeel:no_such_gun");
        }
    }
}
