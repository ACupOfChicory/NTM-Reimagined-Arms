package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** The turrets' names against the balance's table and against what the door asks it for. */
class TurretNamesTest {
    private static final HurtNumbers N = HurtNumbers.get();

    @Test
    void everyTurretOfTheTableIsKnown() throws IOException {
        int lines = 0;
        for (String line : Files.readAllLines(Path.of("src/main/resources/ntmgunfeel-one-balance.tsv"))) {
            String[] c = line.split("\t");
            boolean shot = c[0].equals("turret");
            if (!shot && !c[0].equals("turrethp")) continue;
            assertTrue(TurretNames.known("turret_" + c[1]), line);
            if (!shot) assertEquals(c[1], TurretNames.block("turret_" + c[1]), line);
            if (shot) assertEquals(c[2], TurretNames.round("turret_" + c[1], c[2]), line);
            lines++;
        }
        assertTrue(lines > 30, "lines: " + lines);
    }

    @Test
    void theDoorNamesThemTheSame() {
        String[][] shots = {{"turret_sentry_damaged", "p9_fmj"}, {"turret_jeremy", "shell_w9"}, {"turret_fritz", "flame_diesel"}, {"turret_howard_damaged", null},
                {"turret_tauon", "tau_uranium"}, {"turret_maxwell", null}, {"turret_richard", "rocket_he"}, {"turret_arty", "arty_he"}};
        for (String[] s : shots) {
            HurtWhat what = HurtWhat.turret(TurretNames.shot(s[0], s[1]), false);
            assertEquals(TurretNames.plain(s[0]), what.name(), s[0]);
            assertEquals(TurretNames.round(s[0], s[1]), what.ammo(), s[0]);
        }
    }

    @Test
    void jeremysNuclearShellHasItsLine() {
        assertNull(TurretRule.of("turret_jeremy", "shell_w9"), "the old table's gap");
        HurtWhat what = HurtWhat.turret(TurretNames.shot("turret_jeremy", "shell_w9"), true);
        assertNotNull(N.turret(what.name(), what.ammo(), null).blast());
        assertTrue(N.missing().stream().noneMatch(m -> m.contains("shell_w9")));
    }

    @Test
    void theSiegeShellsAreNamedByTheirItems() {
        String[][] shells = {{"turret_arty", "ammo_arty", "arty"}, {"turret_arty", "ammo_arty_he", "arty_he"}, {"turret_arty", "ammo_arty_mini_nuke", "arty_mini_nuke"},
                {"turret_arty", "ammo_arty_mini_nuke_multi", "arty_mini_nuke"}, {"turret_arty", "ammo_arty_phosphorus_multi", "arty_phosphorus"},
                {"turret_himars", "ammo_himars_standard_tb", "himars_standard_tb"}, {"turret_himars", "ammo_himars_single", "himars_single"}};
        for (String[] s : shells) {
            HurtWhat what = HurtWhat.turret(TurretNames.shot(s[0], s[1]), true);
            assertEquals(s[2], what.ammo(), s[1]);
            HurtNumbers.Shot shell = N.turret(what.name(), what.ammo(), null);
            assertTrue(shell.blastShare(1) < 0.01, s[1] + " at the edge of its blast");
            assertTrue(N.missing().stream().noneMatch(m -> m.contains(" with " + s[2])), s[1]);
        }
    }

    @Test
    void theCrateIsNoShell() {
        assertEquals("turret_arty.arty_nuke", TurretNames.siege("turret_arty", "ammo_arty_nuke"));
        assertNull(TurretNames.siege("turret_arty", "ammo_arty_cargo"));
        assertNull(TurretNames.siege("turret_other", "ammo_arty_he"));
        assertEquals("turret_arty.arty_mini_nuke", TurretNames.siege("turret_arty", "ammo_arty_mini_nuke_multi"));
        assertEquals("turret_himars.himars_single_tb", TurretNames.siege("turret_himars", "himars_single_tb"));
    }

    @Test
    void whatIsNotNtmsHasNoName() {
        assertNull(TurretNames.shot("turret_of_another_mod", "p9_fmj"));
        assertNull(TurretNames.shot(null, "p9_fmj"));
        assertEquals("turret_himars.-", TurretNames.shot("turret_himars", ""));
    }

    @Test
    void theMaxwellIsWholeWithOneOverdriveAndNoMore() {
        // NTM's damage a tick: a quarter for the base and each speed upgrade, ten for a level of Overdrive
        float bare = 0.25F, one = 0.25F * 11, best = 0.25F * 271;
        double hp = N.turret("maxwell", "-", null).hit().hp(), full = N.turret("maxwell", "-", null).hit().ntm();
        assertEquals(hp / 10, hp * TurretNames.counted(N, "turret_maxwell", bare) / full, 1e-6);
        assertEquals(hp, hp * TurretNames.counted(N, "turret_maxwell", one) / full, 1e-6);
        assertEquals(hp, hp * TurretNames.counted(N, "turret_maxwell", best) / full, 1e-6);
        assertEquals(99F, TurretNames.counted(N, "turret_chekhov", 99F));
    }

    @Test
    void theFritzIsWholeWithAFuelOfTwoAndNoMore() {
        double full = N.turret("fritz", "-", null).hit().ntm();
        assertEquals(2, full, 1e-9);
        // diesel, kerosene, Nitan: NTM's damage a tick by the fuel's heat
        assertEquals(0.55, TurretNames.counted(N, "turret_fritz", 1.1F) / full, 1e-6);
        assertEquals(1, TurretNames.counted(N, "turret_fritz", 5.12F) / full, 1e-6);
        assertEquals(1, TurretNames.counted(N, "turret_fritz", 20F) / full, 1e-6);
    }

    @Test
    void whatCountsIsNeverMoreThanWhatArrived() {
        for (String turret : new String[] {"sentry", "sentry_damaged", "friendly", "chekhov", "jeremy", "richard", "fritz", "howard", "howard_damaged", "tauon", "maxwell", "arty", "himars"})
            for (float arrived : new float[] {0, 0.01F, 0.25F, 1.1F, 2, 2.5F, 20, 67.75F, 1000})
                assertTrue(TurretNames.counted(N, "turret_" + turret, arrived) <= arrived, turret + " " + arrived);
    }

    @Test
    void theDoorIsToldOfARoundTheOldTableHasNot() {
        SchemeFakes.Shot shell = new SchemeFakes.Shot(100F);
        Object hit = new Object(), made = new Object(), stranger = new Object();
        var reads = SchemeFakes.shots("t51");
        BalanceFinalBase.turretFired(shell, "turret_jeremy", "shell_w9", reads);
        BalanceFinalBase.turretSource(shell, hit);
        BalanceFinalBase.turretCarry(hit, made);
        for (Object source : new Object[] {hit, made}) assertEquals("turret_jeremy.shell_w9", BalanceFinalBase.turretFiredAs(source, reads));
        BalanceFinalBase.turretNotPlayer(hit);
        assertEquals("turret_jeremy.shell_w9", BalanceFinalBase.turretFiredAs(hit, reads), "a mob it went through first renames nothing");
        assertNull(BalanceFinalBase.turretFiredAs(stranger, reads));
        // another mod's turret is a turret's all the same, without a name
        SchemeFakes.Shot other = new SchemeFakes.Shot(5F);
        Object theirs = new Object();
        BalanceFinalBase.turretFired(other, "turret_of_another_mod", "p9_fmj", reads);
        BalanceFinalBase.turretSource(other, theirs);
        assertNull(BalanceFinalBase.turretFiredAs(theirs, reads));
        assertTrue(BalanceFinalBase.ofTurret(theirs));
    }
}
