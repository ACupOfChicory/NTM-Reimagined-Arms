package acup.gunfeel.gas;

import static acup.gunfeel.gas.GasServerBaseTest.enter;
import static acup.gunfeel.gas.GasServerBaseTest.game;
import static acup.gunfeel.gas.GasServerBaseTest.onFloor;
import static acup.gunfeel.gas.GasServerBaseTest.ticks;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gas.GasServerBaseTest.Clouds;
import acup.gunfeel.gas.GasServerBaseTest.Game;
import acup.gunfeel.gas.GasServerBaseTest.Mob;
import acup.gunfeel.gas.GasServerBaseTest.Port;

// The mustard a cloud leaves on the floor, once the cloud is gone
class GasFloorTickTest {
    /** A mustard grenade's floor, five blocks across, in {@code level}, the cloud gone just now. */
    private static GasFloor floorOf(Game g, Port p, Object level) {
        g.clouds = new Clouds();
        g.clouds.born(1, GasKind.MUSTARD, 0);
        ticks(g, p, 151, level);
        g.clouds = null;
        GasFloor floor = GasServerBase.floor(level);
        assertTrue(floor.size() > 15, "a floor of " + floor.size());
        return floor;
    }

    @Test
    void theFloorDriesWithNoCloudLeft() {
        Object level = new Object();
        Game g = game(level);
        Port p = new Port(g);
        GasFloor floor = floorOf(g, p, level);
        int cells = floor.size();
        ticks(g, p, 1800, level);
        assertEquals(cells, floor.size(), "half way through its time it is all there");
        ticks(g, p, 1800, level);
        assertEquals(0, floor.size(), "dry in the 180 seconds, no cloud about");
        GasServerBase.forget(level);
    }

    private static float mustard(Mob m) {
        return m.f.state == null ? 0F : m.f.state.dose[GasState.MUSTARD];
    }

    /** The HP the gas took of this one. */
    private static float hurt(Game g, Mob m) {
        float hp = 0F;
        for (String s : g.log) if (s.startsWith("hurtServer " + m.f.id + " ")) hp += Float.parseFloat(s.split(" ")[2]);
        return hp;
    }

    @Test
    void theFloorHarmsTheOneThatCameClean() {
        Object level = new Object();
        Mob clean = new Mob(100), dosed = new Mob(101), suited = new Mob(102), over = new Mob(103), beside = new Mob(104), watching = new Mob(105);
        Game g = game(level, clean, dosed, suited, over, beside, watching);
        Port p = new Port(g);
        floorOf(g, p, level);
        for (Mob m : List.of(clean, dosed, suited, over, watching)) onFloor(m.f, 0, 0);
        onFloor(beside.f, 40, 0);
        dosed.f.state = new GasState();
        dosed.f.state.dose[GasState.MUSTARD] = 0.01F;
        GasServerBase.joined(level, dosed.body, p);
        suited.f.head = "mask";
        suited.f.blistering = suited.f.hazmat = true;
        over.f.onGround = false;
        watching.f.spectator = true;
        ticks(g, p, 200, level);
        // 0.6 of the floor's 0.5 a second, a little less as it dries: as the one that had a dose in it already
        assertEquals(2.9F, mustard(clean), 0.1F);
        assertEquals(mustard(dosed) - 0.01F, mustard(clean), 1e-3F);
        assertEquals(mustard(clean) * 0.05F, mustard(suited), 1e-3F, "a full suit keeps out what it keeps out of a cloud");
        for (Mob m : List.of(over, beside, watching)) assertNull(m.f.state, "mob " + m.f.id);
        // dry, it does nothing
        ticks(g, p, 3600, level);
        Mob late = new Mob(106);
        enter(g, level, late);
        onFloor(late.f, 0, 0);
        ticks(g, p, 40, level);
        assertNull(late.f.state);
        GasServerBase.forget(level);
    }

    @Test
    void aThrowerItsOwnCloudSparesIsSparedItsFloor() {
        Object level = new Object();
        Mob thrower = new Mob(100), other = new Mob(101);
        Game g = game(level, thrower, other);
        Port p = new Port(g);
        g.clouds = new Clouds();
        g.clouds.born(1, GasKind.MUSTARD, 40);
        for (Mob m : List.of(thrower, other)) {
            onFloor(m.f, 0, 0);
            // the eyes over the gas: the floor alone
            m.f.eyeHeight = 60F;
        }
        g.spares.put(1, 100);
        ticks(g, p, 40, level);
        assertNull(thrower.f.state, "spared");
        assertTrue(mustard(other) > 0.5F, "another is not: " + mustard(other));
        g.spares.clear();
        ticks(g, p, 40, level);
        assertTrue(mustard(thrower) > 0.5F, "and no longer: " + mustard(thrower));
        GasServerBase.forget(level);
    }

    // what the floor does to a player of 20 HP with nothing on, from the cloud's end on
    @Test
    void theFloorKillsTheOneThatStaysNotTheOneThatRunsAcross() {
        Object level = new Object();
        Mob stays = new Mob(100), runs = new Mob(101);
        Game g = game(level, stays, runs);
        Port p = new Port(g);
        floorOf(g, p, level);
        onFloor(stays.f, 0, 0);
        int[] at = new int[4];
        float most = 0F;
        for (int t = 1; t <= 1200; t++) {
            // sprinting, 5.6 blocks a second, across its middle
            onFloor(runs.f, -12 + 0.28 * t, 0);
            ticks(g, p, 1, level);
            most = Math.max(most, mustard(runs));
            float[] bounds = {GasRules.MUSTARD_L1, GasRules.MUSTARD_L2, GasRules.MUSTARD_L3};
            for (int i = 0; i < 3; i++) if (at[i] == 0 && mustard(stays) >= bounds[i]) at[i] = t;
            if (at[3] == 0 && hurt(g, stays) >= 20F) at[3] = t;
        }
        String when = "doses at " + at[0] / 20F + ", " + at[1] / 20F + ", " + at[2] / 20F + " s, dead at " + at[3] / 20F + " s; the runner's dose " + most;
        assertEquals(6.9F, at[0] / 20F, 0.3F, when);
        assertEquals(17.6F, at[1] / 20F, 0.5F, when);
        assertEquals(33.1F, at[2] / 20F, 0.5F, when);
        assertEquals(49.9F, at[3] / 20F, 0.5F, when);
        assertTrue(most > 0.1F && most < 1F, when);
        assertEquals(0F, hurt(g, runs), when);
        assertNull(runs.f.state, "gone soon after");
        GasServerBase.forget(level);
    }

    @Test
    void theFloorsBoxesHoldEachCellOnce() {
        GasFloor floor = new GasFloor();
        assertTrue(floor.boxes().isEmpty());
        // across the corner of four chunks, over a step, below y 0, and a cell far away
        for (int x = -3; x <= 4; x++) for (int z = 12; z <= 20; z++) floor.mark(GasFloor.key(x, x < 0 ? -17 : -16, z), 0.5F);
        floor.mark(GasFloor.key(5000, 70, -5000), 0.5F);
        List<int[]> boxes = floor.boxes();
        assertEquals(5, boxes.size(), "four chunks and the far one");
        for (int x = -6; x <= 7; x++) for (int y = -20; y <= -12; y++) for (int z = 8; z <= 24; z++) {
            int in = 0;
            for (int[] b : boxes) if (x >= b[0] && y >= b[1] && z >= b[2] && x <= b[3] && y <= b[4] && z <= b[5]) in++;
            if (floor.at(GasFloor.key(x, y, z)) > 0F) assertEquals(1, in, x + " " + y + " " + z);
            assertTrue(in <= 1);
            if (x < -3 || x > 4 || z < 12 || z > 20) assertEquals(0, in, "none past the cells");
        }
        floor.dry(3600);
        assertTrue(floor.boxes().isEmpty());
    }

    // farmland, a path (15/16 high), soul sand and mud (14/16) hold the gas as a full block does, the mustard lies in the
    // cell above, and the feet on them are in the block's own cell
    @Test
    void theFloorIsUnderFeetALittleBelowItsCell() {
        for (float down : new float[] {0F, 1 / 16F, 2 / 16F}) assertTrue(onFloorLowerBy(down) > 0.2F, "feet " + down + " down");
        // half a block down or a whole one, nothing of the floor's is underfoot
        for (float down : new float[] {0.5F, 1F, 1 + 1 / 16F}) assertEquals(0F, onFloorLowerBy(down), "feet " + down + " down");
    }

    private static float onFloorLowerBy(float down) {
        Object level = new Object();
        Mob m = new Mob(100);
        Game g = game(level, m);
        Port p = new Port(g);
        floorOf(g, p, level);
        onFloor(m.f, 0, 0);
        m.f.y -= down;
        ticks(g, p, 20, level);
        GasServerBase.forget(level);
        return mustard(m);
    }

    @Test
    void theCellAboveIsTheOneOfItsKey() {
        for (int x : new int[] {0, -1, 1000, -33554432}) for (int z : new int[] {0, -1, -2000, 33554431}) for (int y : new int[] {-64, -2, -1, 0, 1, 319, 2046})
            assertEquals(GasFloor.key(x, y + 1, z), GasFloor.above(GasFloor.key(x, y, z)), x + " " + y + " " + z);
    }
}
