package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;

import org.junit.jupiter.api.Test;

// The kicks in flight are the drawn gun's: another gun drawn in its place does not take over their rest.
class KickPerGunTest {
    static final Recoil KICK = Spring.parse("5,0.05,0.25,0.2");
    static final long MS = 1_000_000L;

    static void shot(long at) {
        ModelKick.add(at, 1F, 1F, 1F, new Random(2), KICK, KICK, KICK, KICK, KICK);
    }

    static float[] pose(long at) {
        float[] sum = new float[5];
        ModelKick.at(at, sum);
        return sum;
    }

    @Test
    void theNextGunStandsStillAndItsOwnShotKicks() {
        long now = 9_000_000 * MS;
        ModelKick.gun("revolver");
        shot(now);
        float[] revolver = pose(now + 60 * MS);
        assertNotEquals(0F, revolver[0]);
        // the same gun, frame after frame
        ModelKick.gun("revolver");
        assertArrayEquals(revolver, pose(now + 60 * MS));
        ModelKick.gun("pistol");
        assertTrue(ModelKick.idle());
        assertArrayEquals(new float[5], pose(now + 60 * MS));
        // a gun drawn for the first time with a shot already made: asked first, so its kick stays
        ModelKick.gun("shotgun");
        shot(now + 60 * MS);
        ModelKick.gun("shotgun");
        assertNotEquals(0F, pose(now + 100 * MS)[0]);
        ModelKick.gun("pistol");
        assertTrue(ModelKick.idle());
    }
}
