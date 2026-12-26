package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** The column of a turret bullets meet over its plate. */
class TurretBodyTest {
    // its block at (0, 64, 0), its axis on the corner of its four cells
    private static final TurretBody CHEKHOV = TurretBody.of("turret_chekhov", 1, 64, 1);

    @Test
    void everyTurretWithHealthHasOne() throws IOException {
        int n = 0;
        for (String line : Files.readAllLines(Path.of("src/main/resources/ntmgunfeel-one-balance.tsv"))) {
            String[] c = line.split("\t");
            if (!c[0].equals("turrethp")) continue;
            assertNotNull(TurretBody.of("turret_" + c[1], 0, 0, 0), line);
            n++;
        }
        assertTrue(n >= 11, "lines: " + n);
        assertNull(TurretBody.of("turret_arty", 0, 0, 0), "a blast alone breaks the siege ones");
        assertNull(TurretBody.of("turret_of_another_mod", 0, 0, 0));
    }

    @Test
    void theGunOverAWallIsHit() {
        // level with the barrel, a block and a half up, from each side
        double[][] froms = {{-9, 1}, {11, 1}, {1, -9}, {1, 11}};
        int[] faces = {4, 5, 2, 3};
        for (int i = 0; i < 4; i++) {
            TurretBody.Entry e = CHEKHOV.enters(froms[i][0], 65.5, froms[i][1], 1, 65.5, 1);
            assertNotNull(e);
            assertEquals((10 - 0.66) / 10, e.at(), 1e-9);
            assertEquals(faces[i], e.face());
        }
        TurretBody.Entry above = CHEKHOV.enters(1, 70, 1, 1, 64, 1);
        assertNotNull(above);
        assertEquals(1, above.face());
    }

    @Test
    void whatPassesByIsNot() {
        assertNull(CHEKHOV.enters(-9, 65.9, 1, 11, 65.9, 1), "over the gun");
        assertNull(CHEKHOV.enters(-9, 65.5, 1.7, 11, 65.5, 1.7), "beside it");
        assertNull(CHEKHOV.enters(-9, 65.5, 1, -1, 65.5, 1), "short of it");
        assertNull(CHEKHOV.enters(-9, 65.5, 1, -20, 65.5, 1), "away from it");
        assertNull(CHEKHOV.enters(5, 65.5, 5, 5, 65.5, 5), "no way at all");
    }

    @Test
    void itsOwnShotsLeaveIt() {
        assertNull(CHEKHOV.enters(1, 65.5, 1, 30, 65.5, 1));
        assertNull(CHEKHOV.enters(1.5, 65.5, 1, 30, 60, 8));
    }

    @Test
    void theDistanceIsToItsNearestPoint() {
        assertEquals(0, CHEKHOV.distance(1, 65, 1));
        assertEquals(5 - 0.66, CHEKHOV.distance(6, 65, 1), 1e-9);
        assertEquals(1, CHEKHOV.distance(1, 66.81, 1), 1e-9);
    }

    @Test
    void itStandsOnItsPlate() {
        assertEquals(new TurretBody(0, 64, 0, 2, 64.5, 2), CHEKHOV.plate(64));
        assertEquals(new TurretBody(0, 64, 0, 1, 65, 1), TurretBody.of("turret_sentry", 0.5, 64, 0.5).plate(64));
    }

    @Test
    void whatABlastBrings() {
        assertEquals(25, TurretBody.weaponBlast(25, 0, 7.5));
        assertEquals(12.5, TurretBody.weaponBlast(25, 3.75, 7.5), 1e-9);
        assertEquals(0, TurretBody.weaponBlast(25, 7.6, 7.5));
        // the game's TNT, power 4, at its middle and at its edge
        assertEquals(57, TurretBody.plainBlast(0, 8), 1e-9);
        assertEquals(1, TurretBody.plainBlast(8, 8), 1e-9);
        assertEquals(0, TurretBody.plainBlast(8.1, 8));
        assertEquals(0, TurretBody.plainBlast(0, 0));
    }
}
