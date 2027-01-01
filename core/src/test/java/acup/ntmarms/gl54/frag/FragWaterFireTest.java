package acup.ntmarms.gl54.frag;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.GameRandom;
import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.host.ExplosiveShots;
import acup.ntmarms.host.FragWorld;
import acup.ntmarms.host.RayHit;
import acup.ntmarms.host.WorldView;

// The incendiary's fire lies on a dry floor only: with liquid between the burst and the floor there is none, neither on
// the bottom nor on the liquid.
class FragWaterFireTest {
    static final Object LEVEL = "level";

    record Hit(double x, double y, double z) {
    }

    // where the fire was laid by an incendiary going off at y = 70: the floor at floorY, liquid over it up to liquidY
    // (no more than floorY: none)
    static List<String> fire(double floorY, double liquidY, double burstY) {
        List<String> laid = new ArrayList<>();
        GameRandom dice = proxy(GameRandom.class, (name, a) -> 54L);
        WorldView view = proxy(WorldView.class, (name, a) -> switch (name) {
            case "random" -> dice;
            case "clip" -> {
                RayHit out = (RayHit) a[9];
                double from = (double) a[1], to = (double) a[4], y = floorY;
                boolean liquid = (int) a[7] == WorldView.FLUID_ANY && liquidY > floorY;
                // a ray that begins in the liquid meets it where it begins, as the game's does
                if (liquid) y = Math.min(liquidY, from - 0.001 * (from - to));
                out.block = from >= y && to <= y;
                out.x = (double) a[0];
                out.y = y;
                out.z = (double) a[2];
                yield out.block;
            }
            // every cell is air with something flammable beside it
            case "state" -> 0;
            case "air" -> true;
            default -> throw new AssertionError(name);
        });
        FragWorld game = proxy(FragWorld.class, (name, a) -> switch (name) {
            case "kind" -> GrenadeKind.INCENDIARY;
            case "serverLevel" -> LEVEL;
            case "motion" -> {
                ((double[]) a[1])[1] = -1;
                yield null;
            }
            case "location" -> {
                Hit h = (Hit) a[0];
                ((double[]) a[1])[0] = h.x();
                ((double[]) a[1])[1] = h.y();
                ((double[]) a[1])[2] = h.z();
                yield null;
            }
            case "entityHit" -> false;
            case "owner", "source" -> null;
            case "near" -> List.of();
            case "id" -> 1;
            case "clip" -> "nothing";
            case "miss", "serverPlayer", "mobGriefing", "flammable" -> true;
            case "lingering" -> {
                laid.add("flames at " + a[2]);
                yield null;
            }
            case "fire" -> {
                laid.add("block at " + a[2]);
                yield null;
            }
            case "sound", "send", "watch", "discard" -> null;
            default -> throw new AssertionError(name);
        });
        ExplosiveShots shots = proxy(ExplosiveShots.class, (name, a) -> {
            throw new AssertionError(name);
        });
        assertTrue(FragBursts.onImpact("grenade", new Hit(0.5, burstY, 0.5), false, game, shots, l -> view));
        return laid;
    }

    interface Answer {
        Object of(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (o, m, a) -> answer.of(m.getName(), a));
    }

    @Test
    void aDryFloorBurns() {
        List<String> laid = fire(66, 0, 70);
        assertEquals("flames at 66.0", laid.get(0));
        assertTrue(laid.stream().anyMatch(s -> s.startsWith("block at ")), laid.toString());
    }

    @Test
    void nothingBurnsUnderOrOnLiquid() {
        // in the air over a pond, on its surface (the surface fuze), and in it
        for (double burst : new double[] {70, 68.9, 67}) assertEquals(List.of(), fire(66, 68.9, burst), "burst at " + burst);
    }

    @Test
    void aFloorOutOfReachIsNotLit() {
        assertEquals(List.of(), fire(60, 0, 70));
        assertEquals(List.of(), fire(60, 68, 70));
    }
}
