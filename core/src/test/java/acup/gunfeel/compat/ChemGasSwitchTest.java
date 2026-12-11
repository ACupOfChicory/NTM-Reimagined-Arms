package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gas.ChemCloudsBase;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeGrid;
import acup.gunfeel.smoke.SmokeKind;

// NTM's gas switch (Feature.NTM_GAS) checked by core itself, before the version is asked, as 26.2's ChemClouds.Reads.on
// and GasServer.Reads.spared checked it first (main 9312a48): off, the creeper's cloud, the thrower's blobs and a
// cloud's spare are nothing, and no port is read (these tests have none: a read would throw). On, the existing tests
// (ChemCloudsBaseTest, GasServerBaseTest) run the rest as before.
class ChemGasSwitchTest {
    @Test
    void offAsksNoPort() {
        Object level = new Object();
        SmokeCloud c = new SmokeCloud(1, new SmokeGrid(SmokeKind.SMOKE, 1L, 1F, 0.2F, 1F, 0F, 0F), 0, 64, 0, 0L, 1F, 0.2F, 1F) {
        };
        Feature.NTM_GAS.set(false);
        try {
            assertFalse(ChemCloudsBase.on());
            assertFalse(ChemCloudsBase.creeper(level, 0.5, 64, 0.5));
            assertEquals(-1, ChemCloudsBase.spares(level, c));
        } finally {
            Feature.NTM_GAS.set(true);
        }
    }

    @Test
    void theWholeModOffIsOffToo() {
        Feature.CORE.set(false);
        try {
            assertFalse(ChemCloudsBase.on());
            assertFalse(ChemCloudsBase.creeper(new Object(), 0.5, 64, 0.5));
        } finally {
            Feature.CORE.set(true);
        }
    }
}
