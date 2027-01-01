package acup.ntmarms.gl54.frag;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.host.ExplosiveShots;
import acup.ntmarms.host.FragWorld;
import acup.ntmarms.host.WorldView;

// A burst among creatures, with a wall across the world at wallX (from wallY down) that the fragments do not pass.
class FragBurstsTest {
    record Man(double x, double y, double z) {
    }

    record Hurt(Object who, float damage, float threshold, float piercing) {
    }

    final List<Hurt> hurts = new ArrayList<>();
    final List<Object> lit = new ArrayList<>();
    final List<Float> worn = new ArrayList<>();
    List<Man> near = List.of();
    double wallX = Double.POSITIVE_INFINITY, wallY;
    // a pane stands there until so many rays have struck it
    int pane;
    int clips, sent;

    interface Answer {
        Object of(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (o, m, a) -> answer.of(m.getName(), a));
    }

    final FragWorld game = proxy(FragWorld.class, (name, a) -> switch (name) {
        case "near" -> near;
        case "box" -> {
            Man m = (Man) a[0];
            double[] b = {m.x - 0.3, m.y, m.z - 0.3, m.x + 0.3, m.y + 1.8, m.z + 0.3};
            System.arraycopy(b, 0, (double[]) a[1], (int) a[2], 6);
            yield null;
        }
        case "source" -> "source";
        case "clip" -> {
            clips++;
            double fx = (double) a[1], fy = (double) a[2], fz = (double) a[3], tx = (double) a[4], ty = (double) a[5], tz = (double) a[6];
            double t = (wallX - fx) / (tx - fx);
            yield fx < wallX && tx > wallX && fy + (ty - fy) * t < wallY ? new double[] {wallX, fy + (ty - fy) * t, fz + (tz - fz) * t} : "miss";
        }
        case "miss" -> a[0].equals("miss");
        case "location" -> {
            System.arraycopy((double[]) a[0], 0, (double[]) a[1], 0, 3);
            yield null;
        }
        case "blockHit" -> {
            worn.add((float) a[3]);
            if (pane > 0 && --pane == 0) {
                wallX = Double.POSITIVE_INFINITY;
                yield 2;
            }
            yield 0;
        }
        case "ignite" -> lit.add(a[0]);
        case "sound", "watch" -> null;
        case "send" -> {
            sent++;
            yield null;
        }
        default -> throw new AssertionError(name);
    });
    final ExplosiveShots shots = proxy(ExplosiveShots.class, (name, a) -> switch (name) {
        case "alive" -> true;
        case "attack" -> hurts.add(new Hurt(a[0], (float) a[2], (float) a[6], (float) a[7]));
        default -> throw new AssertionError(name);
    });
    // no floor within the incendiary's reach
    final WorldView view = proxy(WorldView.class, (name, a) -> {
        if (name.equals("clip")) return false;
        throw new AssertionError(name);
    });

    void burst(FragSpec spec, long seed) {
        hurts.clear();
        lit.clear();
        worn.clear();
        clips = 0;
        FragBursts.burst(spec, "level", "owner", null, 0, 71.2, 0, 1, 0, 0, seed, game, shots, l -> view);
    }

    @Test
    void oneHurtACreatureHoweverManyFragments() {
        near = List.of(new Man(2, 70, 0), new Man(0, 70, 1.5), new Man(-1, 70, 1), new Man(0, 70, 20));
        for (long seed = 0; seed < 50; seed++) {
            burst(FragSpec.AIRBURST, seed);
            assertEquals(3, hurts.size(), "the far one is not hurt");
            for (Hurt h : hurts) assertTrue(h.damage > 0 && h.damage <= 23F, h.toString());
            assertTrue(lit.isEmpty());
        }
        assertEquals(50, sent);
    }

    // it costs the rays and the looks at those near, and not one more
    @Test
    void itIsCheap() {
        near = List.of(new Man(2, 70, 0), new Man(0, 70, 1.5), new Man(0, 70, 20));
        burst(FragSpec.AIRBURST, 5);
        assertEquals(FragSpec.RAYS + 2 * FragSpread.POINTS, clips);
    }

    @Test
    void aWallHidesAndHalfAWallHalfHides() {
        near = List.of(new Man(2, 70, 0));
        wallX = 1;
        wallY = 100;
        for (long seed = 0; seed < 20; seed++) {
            burst(FragSpec.AIRBURST, seed);
            assertEquals(List.of(), hurts);
        }
        // the head alone over it
        wallY = 71.25;
        double sum = 0;
        for (long seed = 0; seed < 400; seed++) {
            burst(FragSpec.AIRBURST, seed);
            for (Hurt h : hurts) sum += h.damage;
        }
        assertTrue(sum / 400 > 8 && sum / 400 < 22.9, "over the wall " + sum / 400);
    }

    @Test
    void aPaneTheRaysBreakCoversNobody() {
        near = List.of(new Man(2, 70, 0));
        wallX = 1;
        wallY = 100;
        pane = 3;
        burst(FragSpec.AIRBURST, 9);
        assertEquals(1, hurts.size());
        for (float w : worn) assertEquals(FragSpec.AIRBURST.wear(), w);
    }

    @Test
    void oneItStrikesTakesTheWhole() {
        // its skin is where it burst
        near = List.of(new Man(0.3, 70, 0));
        for (FragSpec s : List.of(FragSpec.AIRBURST, FragSpec.AP, FragSpec.INCENDIARY)) for (long seed = 0; seed < 50; seed++) {
            burst(s, seed);
            assertEquals(List.of(new Hurt(near.get(0), s.damage(), s.threshold(), s.piercing())), hurts);
            assertEquals(s == FragSpec.INCENDIARY ? near : List.of(), lit);
        }
    }

    @Test
    void onlyItsOwnKindsBurst() {
        assertFalse(FragBursts.burst(GrenadeKind.HE, "grenade", 0, 0, 0, 1, 0, 0, game, shots, l -> view));
        assertFalse(FragBursts.burst(null, "grenade", 0, 0, 0, 1, 0, 0, game, shots, l -> view));
    }
}
