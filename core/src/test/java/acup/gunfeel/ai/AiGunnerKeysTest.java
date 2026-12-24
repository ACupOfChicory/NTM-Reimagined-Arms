package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.GameRandom;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGuns;

// The keys of an AI mob's gun, kept down in the gun's item (NTM), when no mind works it: a mob saved with its trigger
// down comes back with a new gunner that holds nothing (AiAdapter.adapt), one shot dead is ticked on till its body is
// gone (AiBotsBase.died). Dropped, the gun fires no more, nor once as the trigger comes up. And its clock: one tick a
// game tick, whoever ticks it.
class AiGunnerKeysTest {
    /** NTM's gun as far as its keys go: a shot a tick while the trigger is down, one more as a mob lets it go (a charged gun) */
    private static final class Gun {
        boolean primary, reload, held = true;
        int shots;

        void tick() {
            if (primary) shots++;
        }
    }

    private final Gun gun = new Gun();
    private final Body body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
        if (m.getName().equals("random")) return new GameRandom() {
            @Override public long nextLong() { throw new AssertionError(); }
            @Override public int nextInt(int bound) { throw new AssertionError(); }
            @Override public double nextDouble() { throw new AssertionError(); }
            @Override public boolean nextBoolean() { throw new AssertionError(); }
            @Override public float nextFloat() { throw new AssertionError(); }
            @Override public double nextGaussian() { throw new AssertionError(); }
        };
        throw new AssertionError(m.getName());
    });

    /** a version's guns: the item's keys; quiet, it lets them go without the release's action, as 26.2 and 1.21.1 do */
    private NtmGuns guns(boolean quiet) {
        return (NtmGuns) Proxy.newProxyInstance(NtmGuns.class.getClassLoader(), new Class<?>[] {NtmGuns.class}, (p, m, a) -> switch (m.getName()) {
            case "isGun" -> gun.held;
            case "key" -> {
                boolean down = (Boolean) a[3];
                if ((Integer) a[2] == NtmGuns.PRIMARY) {
                    if (gun.primary && !down) gun.shots++;
                    gun.primary = down;
                } else gun.reload = down;
                yield null;
            }
            case "letGo" -> {
                assertTrue(gun.held, "no gun in the hand");
                if (!quiet) yield java.lang.reflect.InvocationHandler.invokeDefault(p, m, a);
                gun.primary = gun.reload = false;
                yield null;
            }
            default -> throw new AssertionError(m.getName());
        });
    }

    private final class Gunner extends AiGunnerBase {
        Gunner() {
            super(AiGunnerKeysTest.this.body, new AiAmmo(0));
        }

        @Override boolean swims() { throw new AssertionError(); }
        @Override boolean lobsOnly() { throw new AssertionError(); }
        @Override void traceLine(boolean shoot, boolean friend) { throw new AssertionError(); }
        @Override void countSuppressHold() { throw new AssertionError(); }
        @Override boolean recoilLying() { throw new AssertionError(); }
        @Override void leanEye(double[] out) { throw new AssertionError(); }
        @Override float @Nullable [] rubberDrift() { throw new AssertionError(); }
        @Override boolean proneBlocks() { throw new AssertionError(); }
    }

    @Test
    void aNewGunnerOnAGunSavedWithItsKeysDownFiresNothing() {
        gun.primary = gun.reload = true;
        // the new gunner knows of no key held
        Gunner g = new Gunner();
        assertFalse(g.held || g.reloadHeld);
        g.dropKeys(guns(true));
        for (int i = 0; i < 50; i++) gun.tick();
        assertEquals(0, gun.shots);
        assertFalse(gun.primary || gun.reload);
    }

    @Test
    void oneDownInABurstWantsAndHoldsNothingMore() {
        Gunner g = new Gunner();
        g.wantFire = g.wantReload = g.held = g.reloadHeld = true;
        gun.primary = gun.reload = true;
        g.dropKeys(guns(true));
        assertFalse(g.wantFire || g.wantReload || g.held || g.reloadHeld);
        for (int i = 0; i < 20; i++) gun.tick();
        assertEquals(0, gun.shots);
        // no gun in its hand: nothing asked of it
        gun.held = false;
        g.dropKeys(guns(true));
    }

    @Test
    void itsGunIsTickedOnceAGameTickWhoeverTicksIt() {
        Gunner g = new Gunner();
        gun.primary = true;
        for (long t = 500; t < 520; t++)
            // the mod's own tick, NTM's goal, another mod
            for (int who = 0; who < 3; who++) if (g.clock(t)) gun.tick();
        assertEquals(20, gun.shots);
    }

    @Test
    void aVersionWithNoQuietWayLetsThemGoAsAMobDoes() {
        Gunner g = new Gunner();
        gun.primary = gun.reload = true;
        g.dropKeys(guns(false));
        assertFalse(gun.primary || gun.reload);
        int once = gun.shots;
        for (int i = 0; i < 20; i++) gun.tick();
        assertEquals(once, gun.shots);
    }
}
