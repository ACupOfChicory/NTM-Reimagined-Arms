package acup.gunfeel.gas;

import static acup.gunfeel.gas.GasServerBaseTest.game;
import static acup.gunfeel.gas.GasServerBaseTest.ticks;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gas.GasServerBaseTest.Clouds;
import acup.gunfeel.gas.GasServerBaseTest.Game;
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
}
