package acup.ntmarms.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// A nuclear creeper's blast with the mob griefing off lays no ground waste, as NTM's own changes no block then; its
// cloud, its blast with the griefing on and every weapon's blast are as they were
class MiniNukeGriefTest {
    private static final double X = 10, Y = 64.5, Z = -7;

    /** NTM's creeper going off: the hint of its blast's radius, then its muke; {the waste's size, the cloud's}. */
    private static float[] creeper(Object level, boolean griefs, boolean charged, long time) {
        float[] out = new float[2];
        MiniNukeCloudBase.mobBlast(griefs, () -> {
            // charged, the 50 of its MK5; else the radius of ExplosionNukeSmall's PARAMS_MEDIUM or PARAMS_SAFE
            MiniNukeCloudBase.mark(level, X, Y, Z, charged ? 50F : griefs ? 15F : 0F, time);
            out[0] = MiniNukeCloudBase.mukeWaste(level, X, Y, Z, false, time);
            out[1] = MiniNukeCloudBase.mukeCloud(level, X, Y, Z, false, time);
        });
        return out;
    }

    @Test
    void aCreepersBlastSparesTheGroundWithTheGriefingOff() {
        Object level = new Object();
        assertTrue(Float.isNaN(creeper(level, false, false, 100)[0]), "a creeper");
        assertTrue(Float.isNaN(creeper(level, false, true, 200)[0]), "a charged one");
        assertEquals(15F, creeper(level, true, false, 300)[0], "a creeper, the griefing on");
        assertEquals(50F, creeper(level, true, true, 400)[0], "a charged one, the griefing on");
    }

    @Test
    void itsCloudStays() {
        Object level = new Object();
        assertEquals(MiniNukeCloudBase.DEFAULT_SIZE, creeper(level, false, false, 100)[1]);
        assertEquals(50F, creeper(level, false, true, 200)[1]);
        assertEquals(15F, creeper(level, true, false, 300)[1]);
        assertEquals(50F, creeper(level, true, true, 400)[1]);
    }

    @Test
    void aWeaponsBlastRightAfterAtTheSamePlaceIsLaid() {
        Object level = new Object();
        creeper(level, false, true, 100);
        MiniNukeCloudBase.mark(level, X, Y, Z, 35F, 100);
        assertEquals(35F, MiniNukeCloudBase.mukeWaste(level, X, Y, Z, false, 100));
        // a creeper's blast that failed leaves nothing behind either
        assertThrows(IllegalStateException.class, () -> MiniNukeCloudBase.mobBlast(false, () -> {
            throw new IllegalStateException();
        }));
        assertEquals(35F, MiniNukeCloudBase.mukeWaste(level, X, Y, Z, false, 100));
    }
}
