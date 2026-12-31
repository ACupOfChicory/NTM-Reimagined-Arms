package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// armPathOwnSize: a hand on its path is as big as on the grip, wherever the path takes it; only the guns that ask for it
class ArmPathOwnSizeTest {
    private static final Vector3f GRIP = new Vector3f(-.21F, -1.39F, 1.25F), DOWN = new Vector3f(0F, -1F, 0F);

    private static ArmRest rest(Vector3f at) {
        var r = new ArmRest();
        ArmMath.restArm(r, false, false, at, DOWN, at, new Vector3f(), Config.armDirLeft, Config.armReachLeft, 1F, true, 1F);
        assertTrue(r.valid);
        return r;
    }

    // the thickness the arm is drawn with
    private static float drawn(ArmRest size, Vector3f at) {
        Matrix4f m = ArmMath.pose(false, false, at, null, .5F, new Matrix4f(), DOWN, at, false, new Quaternionf(), 0F, size);
        return m.getScale(new Vector3f()).x;
    }

    @Test
    void theHandKeepsItsSizeAlongThePath() {
        Config.select("ntmarms:no_such_gun");
        var held = rest(GRIP);
        float least = Float.MAX_VALUE, most = 0F;
        for (float z = .8F; z <= 4F; z += .4F) {
            var at = new Vector3f(.6F - z / 4F, -1.2F, z);
            var there = rest(at);
            least = Math.min(least, there.s);
            most = Math.max(most, there.s);
            for (float load : new float[] {1F, .9F}) {
                ArmMath.sizeAsHeld(there, held, load);
                assertEquals(held.s * load, drawn(there, at), 1e-4F, "z=" + z);
                assertEquals(held.length / held.s, there.length / there.s, 1e-4F, "its proportions, z=" + z);
            }
        }
        // what the key is for: without it the same points give arms of very different sizes
        assertTrue(most > 1.5F * least, least + " to " + most);
    }

    @Test
    void onlyTheGunsThatAskForIt() throws Exception {
        var p = ArmReplayTest.jar();
        var guns = new TreeSet<String>();
        for (String k : p.stringPropertyNames()) if (k.indexOf(':') > 0 && k.lastIndexOf('.') > 0) guns.add(k.substring(0, k.lastIndexOf('.')));
        assertTrue(guns.size() > 50, "guns " + guns.size());
        try {
            for (String gun : guns) {
                Config.select(gun);
                String same = p.getProperty(gun + ".sameAs", gun), key = ".armPathOwnSize";
                assertEquals(Boolean.parseBoolean(p.getProperty(gun + key, p.getProperty(same + key))), Config.armPathOwnSize, gun);
            }
            Config.select("ntmarms:no_such_gun");
            assertFalse(Config.armPathOwnSize, "off by default");
        } finally {
            Config.select("ntmarms:no_such_gun");
        }
    }
}
