package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;

/** What 1.7.10's side of the water works out by itself. */
class WaterClientTest {
    @Test
    void theHeightInTheCellIs262s() {
        assertEquals(8F / 9F, LevelFluids.ownHeight(0), "a source");
        assertEquals(1F / 9F, LevelFluids.ownHeight(7), "the last of a stream");
        assertEquals(8F / 9F, LevelFluids.ownHeight(8), "a falling one");
        assertEquals(8F / 9F, LevelFluids.ownHeight(12));
    }

    @Test
    void aSunkRoundLiesAsItFlew() {
        Vec3d way = SunkBullets.level(3, -4);
        assertEquals(0.6, way.x(), 1e-9);
        assertEquals(0, way.y());
        assertEquals(-0.8, way.z(), 1e-9);
        assertNull(SunkBullets.level(0.005, 0.005), "sinking straight down: the way it had is kept");
        // NTM's yaw = atan2(dx, dz)
        Vec3d yaw = SunkBullets.heading((float) Math.toDegrees(Math.atan2(3, -4)));
        assertEquals(way.x(), yaw.x(), 1e-6);
        assertEquals(way.z(), yaw.z(), 1e-6);
    }

    @Test
    void aPopSwellsAndGoes() {
        assertEquals(1F, WaterParticle.popSize(0));
        assertEquals(1F, WaterParticle.popAlpha(0));
        assertEquals(1F, WaterParticle.popAlpha(0.5F));
        assertEquals(1.6F, WaterParticle.popSize(1), 1e-6);
        assertEquals(0F, WaterParticle.popAlpha(1));
    }
}
