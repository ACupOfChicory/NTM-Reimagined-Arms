package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What a hit is to a turret, counted by core, is what 26.2's TurretHits counted: its code is kept here as it was. */
class TurretHitsSameTest {
    /** 26.2's TurretHits before the move */
    private static final class Old {
        private record Through(int shot, long tick) {
        }

        final Map<Object, Through> through = new WeakHashMap<>();

        static boolean named(String namespace, String path) {
            return namespace.equals("hbm") && path.startsWith("turret_") && TurretNames.known(path);
        }

        static double whole(@Nullable String name) {
            return name == null || !HurtDoorBase.on() ? 0 : TurretHealth.whole(HurtNumbers.get(), name);
        }

        boolean stopped(Object turret, int id, long now) {
            Through before = through.get(turret);
            return before != null && before.shot == id && before.tick == now;
        }

        boolean through(Object turret, int id, long tick) {
            Through now = new Through(id, tick);
            return !now.equals(through.put(turret, now));
        }

        static double direct(float damage, @Nullable Object impact, Object heat, Object heat40) {
            if (impact == null) return damage;
            return impact == heat || impact == heat40 ? damage * TurretHealth.JET : 0;
        }

        static double blow(double damage, float scale) {
            double swing = scale;
            return damage * (0.2 + 0.8 * swing * swing);
        }

        static void lands(@Nullable String name, Runnable impact) {
            if (name == null) impact.run();
            else HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.turret(name, true), true, 1, null, HurtFires.Behind.TURRET), impact);
        }
    }

    private boolean on = true;

    @BeforeEach
    void open() {
        HurtDoorBase.open(() -> on);
        assertTrue(HurtDoorBase.on());
    }

    @AfterEach
    void shut() {
        HurtDoorBase.open(null);
    }

    @Test
    void whichHaveHealth() {
        int stand = 0;
        for (String name : new String[] {null, "turret_chekhov", "turret_sentry", "turret_sentry_damaged", "turret_friendly", "turret_jeremy", "turret_richard", "turret_howard",
                "turret_howard_damaged", "turret_tauon", "turret_maxwell", "turret_fritz", "turret_arty", "turret_himars", "turret_other", "turret_", "sentry", "chekhov"}) {
            for (String from : new String[] {"hbm", "minecraft"}) if (name != null) assertEquals(Old.named(from, name), TurretHitsBase.named(from, name), name);
            for (boolean open : new boolean[] {true, false}) {
                on = open;
                assertEquals(Old.whole(name), TurretHitsBase.whole(name), name);
                if (TurretHitsBase.whole(name) > 0) stand++;
            }
        }
        assertTrue(stand > 5, stand + " stand");
    }

    @Test
    void oneShotIsOneHit() {
        Old old = new Old();
        Object[] turrets = {new Object(), new Object(), new Object()};
        Random r = new Random(1710);
        int again = 0;
        for (int i = 0; i < 20_000; i++) {
            Object turret = turrets[r.nextInt(3)];
            int id = r.nextInt(2);
            long now = i / 8;
            boolean stopped = old.stopped(turret, id, now);
            assertEquals(stopped, TurretHitsBase.wentThrough(turret, id, now));
            if (stopped) again++;
            if (r.nextBoolean()) assertEquals(old.through(turret, id, now), TurretHitsBase.goesThrough(turret, id, now));
        }
        assertTrue(again > 500, again + " again");
    }

    @Test
    void whatComesToIt() {
        Object heat = "heat", heat40 = "heat of 40 mm";
        for (float damage : new float[] {0F, 0.1F, 7.3F, 150F}) {
            for (Object impact : new Object[] {null, heat, heat40, "another"})
                assertEquals(Old.direct(damage, impact, heat, heat40), TurretHitsBase.direct(damage, impact != null, impact == heat || impact == heat40));
            for (float swing = 0F; swing <= 1F; swing += 0.05F) assertEquals(Old.blow(damage, swing), TurretHitsBase.blow(damage, swing));
        }
        for (String shot : new String[] {null, "turret_arty.arty_he", "turret_himars.himars_small"}) {
            var was = new HurtDoorBase.Strike[1];
            var is = new HurtDoorBase.Strike[1];
            Old.lands(shot, () -> was[0] = HurtDoorBase.strikeNow());
            TurretHitsBase.lands(shot, () -> is[0] = HurtDoorBase.strikeNow());
            assertEquals(shot == null, is[0] == null);
            if (shot == null) continue;
            assertEquals(was[0].what(), is[0].what());
            assertEquals(was[0].behind(), is[0].behind());
            assertTrue(is[0].attack() && is[0].share() == 1);
        }
        var rounds = new HashSet<String>();
        TurretHitsBase.round(rounds, null);
        TurretHitsBase.round(rounds, "turret_arty.arty_he");
        assertEquals(java.util.Set.of("arty_he"), rounds);
    }

    /** 1.7.10's hand: the first blow is whole, one at once after it a fifth and a little, one half a second later whole again */
    @Test
    void aHandWithoutARestOfItsOwn() {
        Object by = new Object();
        assertEquals(1, TurretHitsBase.swing(by, 100, 10));
        assertEquals(0.05, TurretHitsBase.swing(by, 100, 10), 1e-9);
        assertEquals(0.55, TurretHitsBase.swing(by, 105, 10), 1e-9);
        assertEquals(1, TurretHitsBase.swing(by, 115, 10));
        assertEquals(1, TurretHitsBase.swing(new Object(), 115, 10));
        // another world's clock
        assertEquals(1, TurretHitsBase.swing(by, 3, 10));
    }
}
