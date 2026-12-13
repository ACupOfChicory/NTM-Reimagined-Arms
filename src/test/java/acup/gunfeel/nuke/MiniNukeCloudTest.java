package acup.gunfeel.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.hbm.packet.toclient.HazePayload;
import com.hbm.packet.toclient.MukePayload;

class MiniNukeCloudTest {
    @Test
    void takesOnlyTheMukePacket() {
        assertTrue(MiniNukeCloud.takes(new MukePayload(0, 64, 0, false, false)));
        assertTrue(MiniNukeCloud.takes(new MukePayload(0, 64, 0, true, true)));
        assertFalse(MiniNukeCloud.takes(new HazePayload(0, 64, 0)));
        assertFalse(MiniNukeCloud.takes(null));
        assertFalse(MiniNukeCloud.takes("muke"));
    }

    @Test
    void scaledAsNtmScalesABombByItsYield() {
        // NTM: EntityNukeTorex.statFac(yield) -> yield * 0.01; the Fat Man bomb's 175 -> 1.75
        assertEquals(1.75F, MiniNukeCloud.scale(175F), 1e-6);
        assertEquals(0.1F, MiniNukeCloud.scale(10F), 1e-6);
        assertEquals(0.08F, MiniNukeCloud.scale(8F), 1e-6);
        assertEquals(0.2F, MiniNukeCloud.scale(20F), 1e-6);
        assertEquals(5F, MiniNukeCloud.scale(10000F), 1e-6);
        assertTrue(MiniNukeCloud.scale(0F) > 0F);
    }

    @Test
    void aSmallCloudIsHotAtFirstAsABombIs() {
        // NTM: maxHeat = (int) (50 * s * s), heat = maxHeat - (maxHeat * age / maxAge)^0.6; at s 1 the same
        for (int age : new int[] {0, 100, 450, 899}) {
            double ntm = 50 - Math.pow(50.0 * age / 900, 0.6);
            assertEquals(ntm, MiniNukeCloud.heat(1, age, 900), 1e-9);
        }
        // a radius 10 blast: NTM's heat is (int) 0.5 = 0, grey from the start; here a bomb's scaled by s squared
        double s = MiniNukeCloud.scale(10F);
        int maxAge = (int) (900 * s);
        double hot = MiniNukeCloud.heat(s, 0, maxAge), end = MiniNukeCloud.heat(s, maxAge, maxAge);
        assertEquals(0.5, hot, 1e-6);
        assertTrue(end > 0 && end < hot, "cools, never to nothing or below");
        assertEquals(MiniNukeCloud.heat(1, 30, 90) * s * s, MiniNukeCloud.heat(s, 30, 90), 1e-9);
    }

    // EntityNukeTorex.simulateTick's walk of the height the puffs are born at (lastSpawnY) against its core (coreHeight,
    // 0.15 a tick more from 2 * scale), the cloud's whole life: how far over the core they are born at most
    private static double fedOverCore(int surface, double y, float size, boolean fixed) {
        double s = MiniNukeCloud.scale(size), from = y - 3, core = 2 * s, most = Double.NEGATIVE_INFINITY;
        for (int age = 0; age < (int) (900 * s); age++) {
            int to = fixed ? MiniNukeCloud.fedFrom(surface - 3, y) : Math.max(surface - 3, 1);
            from = Math.abs(to - from) < 0.5 ? to : from + 0.5 * Math.signum(to - from);
            most = Math.max(most, from - (y + core));
            core += 0.15;
        }
        return most;
    }

    @Test
    void aSmallCloudIsFedFromUnderItsBlast() {
        // a flat world (ground -60), a roof ten blocks over the blast: NTM's point goes over the core, upside down
        assertTrue(fedOverCore(-60, -59.5, 10F, false) > 20, "NTM's in a flat world: " + fedOverCore(-60, -59.5, 10F, false));
        assertTrue(fedOverCore(75, 64.5, 10F, false) > 0, "NTM's under a roof: " + fedOverCore(75, 64.5, 10F, false));
        assertTrue(fedOverCore(-60, -59.5, 10F, true) < 0);
        assertTrue(fedOverCore(75, 64.5, 10F, true) < 0);
        // on open ground and in the air over it: NTM's
        assertEquals(61, MiniNukeCloud.fedFrom(64 - 3, 64.5));
        assertEquals(61, MiniNukeCloud.fedFrom(64 - 3, 90));
        assertEquals(-63, MiniNukeCloud.fedFrom(-60 - 3, -59.5));
    }

    @Test
    void sizeFromTheBlastAtThePointThisTick() {
        Object level = new Object(), other = new Object();
        MiniNukeCloud.mark(level, 100, 64, 100, 15F, 50);
        assertEquals(15F, MiniNukeCloud.sizeAt(level, 100, 64.5, 100, 50));
        assertEquals(MiniNukeCloud.DEFAULT_SIZE, MiniNukeCloud.sizeAt(level, 100, 64.5, 100, 51), "another tick");
        assertEquals(MiniNukeCloud.DEFAULT_SIZE, MiniNukeCloud.sizeAt(level, 110, 64.5, 100, 50), "another point");
        assertEquals(MiniNukeCloud.DEFAULT_SIZE, MiniNukeCloud.sizeAt(other, 100, 64.5, 100, 50), "another level");
        MiniNukeCloud.mark(level, 0, 64, 0, 0F, 60);
        assertEquals(MiniNukeCloud.DEFAULT_SIZE, MiniNukeCloud.sizeAt(level, 0, 64, 0, 60), "no radius, no hint");
    }

    @Test
    void aTinyTotVolleyMakesOneCloud() {
        Object level = new Object();
        assertFalse(MiniNukeCloud.joinsVolley(level, 0, 64, 0, 1000));
        for (int i = 1; i < 8; i++) assertTrue(MiniNukeCloud.joinsVolley(level, i * 1.5, 64, -i, 1000 + i % 2));
        assertFalse(MiniNukeCloud.joinsVolley(level, 40, 64, 0, 1001), "far off: a cloud of its own");
        assertFalse(MiniNukeCloud.joinsVolley(level, 40, 64, 0, 1010), "a later volley");
    }

    @Test
    void shockRingFitsTheBlast() {
        // a bomb's: 150 ticks, 100 puffs a tick; a Fat Mine's (scale 0.1) shorter and thinner
        assertEquals(150, MiniNukeCloud.shockTicks(5));
        assertEquals(100, MiniNukeCloud.shockPuffs(1));
        // out to three radii (where the waste ends) at a bomb's 1.5 blocks a tick, puffs enough and big enough to read as a ring
        assertEquals(20, MiniNukeCloud.shockTicks(0.1));
        assertEquals(MiniNukeCloud.wasteRadius(10F), MiniNukeCloud.shockTicks(0.1) * 1.5, 1e-6);
        assertEquals(60, MiniNukeCloud.shockPuffs(0.1));
        assertEquals(2.5F, MiniNukeCloud.shockWidth(0.5F));
        assertEquals(1F, MiniNukeCloud.shockHeight(0.2F));
        assertEquals(5F, MiniNukeCloud.shockWidth(5F), "a bigger one keeps NTM's");
        // NTM's puff goes out at the scale times 0.25 times its motion: at the ring's 1.5 a tick
        assertEquals(1.5, MiniNukeCloud.shockMotion(0.1) * 0.1 * 0.25, 1e-9);
        assertTrue(MiniNukeCloud.shockTicks(0.08) < MiniNukeCloud.shockTicks(0.2));
        assertTrue(MiniNukeCloud.shockTicks(0.001) >= 8 && MiniNukeCloud.shockPuffs(0.001) >= 8);
    }

    @Test
    void theRingLeavesSmokeLyingAsBefore() {
        // NTM's own puffs as many a tick as before the ring: 40 at a Fat Mine's
        assertEquals(40, MiniNukeCloud.smokePuffs(0.1));
        assertEquals(100, MiniNukeCloud.smokePuffs(1));
    }
}
