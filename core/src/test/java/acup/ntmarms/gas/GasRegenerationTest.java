package acup.ntmarms.gas;

import static acup.ntmarms.gas.GasServerBaseTest.game;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gas.GasServerBaseTest.Game;
import acup.ntmarms.gas.GasServerBaseTest.Mob;
import acup.ntmarms.gas.GasServerBaseTest.Port;

// The regeneration effect at a mustard dose. The effect here is the game's: 1 HP each 50 >> amplifier ticks of its
// duration (each tick from level VI on), whoever is short of full health
class GasRegenerationTest {
    private static final int MINUTE = 1200;
    /** The levels of the effect tried: I, II, V, X (NTM's Awesome). */
    private static final int[] LEVELS = {1, 2, 5, 10};

    private static boolean heals(int duration, int level) {
        int every = 50 >> level - 1;
        return every <= 0 || duration % every == 0;
    }

    /** The game with one living in it, and the ticks at which the effect healed it. */
    private static final class Run {
        final Object level = new Object();
        final Mob mob = new Mob(100);
        final Game g = game(level, mob);
        final Port p = new Port(g);
        final List<Integer> healed = new ArrayList<>();
        int at;

        Run dose(float mustard) {
            if (mob.f.state == null) mob.f.state = new GasState();
            mob.f.state.dose[GasState.MUSTARD] = mustard;
            return this;
        }

        /** A tick of the effect with that much left. */
        void effect(int duration, int strength) {
            at++;
            g.time++;
            if (heals(duration, strength) && GasServerBase.regenerates(mob.body, 1F, g.world, p)) healed.add(at);
        }

        Run minute(int strength) {
            for (int left = MINUTE; left > 0; left--) effect(left, strength);
            return this;
        }
    }

    @Test
    void cleanItHealsAsTheGameDoes() {
        int[] hp = {24, 48, 400, 1200};
        for (int i = 0; i < LEVELS.length; i++) assertEquals(hp[i], new Run().minute(LEVELS[i]).healed.size(), "level " + LEVELS[i]);
        // a dose under the first level, and another gas's, are no matter
        for (int i = 0; i < LEVELS.length; i++) assertEquals(hp[i], new Run().dose(Math.nextDown(GasRules.MUSTARD_L1)).minute(LEVELS[i]).healed.size(), "level " + LEVELS[i]);
        Run chlorine = new Run().dose(0F);
        chlorine.mob.f.state.dose[GasState.CHLORINE] = 9F;
        assertEquals(1200, chlorine.minute(10).healed.size());
    }

    @Test
    void atADoseEveryLevelHealsAsTheFirst() {
        for (float dose : new float[] {GasRules.MUSTARD_L1, GasRules.MUSTARD_L2, GasRules.MUSTARD_L3}) for (int level = 1; level <= 10; level++)
            assertEquals(60 * GasRules.MUSTARD_REGENERATION, new Run().dose(dose).minute(level).healed.size(), 1e-3F, "level " + level + " at " + dose);
        assertEquals(new Run().minute(1).healed, new Run().dose(GasRules.MUSTARD_L1).minute(1).healed, "the first level's heals are the same, tick by tick");
    }

    // the mustard's own damage beside it, done by the gases' tick: 0.2, 0.4 and 0.7 a second
    @Test
    void theThreeLevelsOfTheDoseWithTheirDamage() {
        float[] doses = {2.5F, 6F, 10F}, net = {12F, 0F, -18F};
        for (int d = 0; d < 3; d++) for (int level : LEVELS) {
            Run r = new Run().dose(doses[d]);
            GasServerBase.joined(r.level, r.mob.body, r.p);
            for (int left = MINUTE; left > 0; left--) {
                r.dose(doses[d]);
                GasServerBase.tick(r.level, r.g.world, r.g, r.p);
                r.effect(left, level);
            }
            float hurt = 0F;
            for (String s : r.g.log) if (s.startsWith("hurtServer 100 ")) hurt += Float.parseFloat(s.split(" ")[2]);
            assertEquals(net[d], r.healed.size() - hurt, 0.5F, "level " + level + " at " + doses[d] + ": healed " + r.healed.size() + ", hurt " + hurt);
            GasServerBase.forget(r.level);
        }
    }

    // a set of armour that gives its effect anew each tick leaves the duration standing, and the game heals every tick when
    // that is one it heals at (150: for each of the levels)
    @Test
    void givenAnewEachTickItHealsNoMore() {
        for (int level : LEVELS) {
            Run r = new Run().dose(3F);
            for (int t = 0; t < MINUTE; t++) r.effect(150, level);
            assertEquals(24, r.healed.size(), "level " + level);
        }
        // and one that changes its level each tick
        Run r = new Run().dose(3F);
        IntUnaryOperator turn = t -> LEVELS[t % 4];
        for (int t = 0; t < MINUTE; t++) r.effect(100 + t, turn.applyAsInt(t));
        assertTrue(r.healed.size() <= 24 && r.healed.size() >= 23, "healed " + r.healed.size());
    }

    // the dose comes and goes: what the effect healed without it counts, and coming back starts nothing over
    @Test
    void inAndOutOfTheDoseIsNoHealMore() {
        for (IntPredicate in : List.<IntPredicate>of(t -> t % 2 == 0, t -> t % 60 < 50, t -> t % 100 < 60, t -> t > 300)) for (int level : LEVELS) {
            Run r = new Run();
            for (int t = 1; t <= MINUTE; t++) {
                r.dose(in.test(t) ? 3F : 0F);
                r.effect(MINUTE - t, level);
            }
            // each heal in the dose is due 50 ticks after the one before it, whether that one was in the dose or not
            int due = 0;
            for (int t : r.healed) {
                if (in.test(t)) assertTrue(t >= due, "level " + level + ": " + t + " before " + due);
                due = (in.test(t) && due > 0 ? due : t) + 50;
            }
            if (level == 1) assertEquals(24, r.healed.size(), "the first level heals on through it");
        }
    }

    @Test
    void aPauseSavesNothingUp() {
        Run r = new Run().dose(3F).minute(10);
        int before = r.healed.size();
        // ten minutes at full health: the game asks for no heal
        r.at += 10 * MINUTE;
        r.g.time += 10 * MINUTE;
        r.minute(10);
        assertEquals(24, r.healed.size() - before);
    }

    @Test
    void theLimitIsEachOnesOwn() {
        Object level = new Object();
        Mob a = new Mob(100), b = new Mob(101);
        Game g = game(level, a, b);
        Port p = new Port(g);
        int[] hp = new int[2];
        for (Mob m : List.of(a, b)) {
            m.f.state = new GasState();
            m.f.state.dose[GasState.MUSTARD] = 3F;
        }
        for (int t = 0; t < MINUTE; t++) {
            g.time++;
            if (GasServerBase.regenerates(a.body, 1F, g.world, p)) hp[0]++;
            if (GasServerBase.regenerates(b.body, 1F, g.world, p)) hp[1]++;
        }
        assertEquals(24, hp[0]);
        assertEquals(24, hp[1]);
    }

    @Test
    void naturalHealingStaysShut() {
        Run r = new Run().dose(3F);
        assertTrue(GasServerBase.noRegen(r.mob.body, r.p));
        r.dose(1.9F);
        assertFalse(GasServerBase.noRegen(r.mob.body, r.p));
    }

    // (1.21.1 runs the effects there too: its copy of a dose is not this one's to ask)
    @Test
    void aClientIsNotAsked() {
        Run r = new Run().dose(3F);
        r.g.client = true;
        assertEquals(1200, r.minute(10).healed.size());
        r.g.client = false;
        r.effect(100, 10);
        assertEquals(1201, r.healed.size(), "nothing was counted there");
    }
}
