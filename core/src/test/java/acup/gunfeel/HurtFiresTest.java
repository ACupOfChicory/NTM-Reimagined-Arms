package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.HurtDoorBase.By;
import acup.gunfeel.HurtFires.Behind;
import acup.gunfeel.host.Body;

/** Whose a player's burning is: NTM tells only how long it has left. */
class HurtFiresTest {
    private static final int FIRE = 0, BALE = 2;
    private static final UUID ID = new UUID(1, 2);

    private static Body body(boolean player) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "equals" -> p == a[0];
            case "hashCode" -> System.identityHashCode(p);
            case "player" -> player;
            case "toString" -> "body";
            default -> throw new AssertionError(m.getName());
        });
    }

    private final Body burnt = body(true), shooter = body(true), zombie = body(false);

    private static int[] left(int fire, int bale) {
        return new int[] {fire, 0, bale, 0};
    }

    // one tick of NTM's: what it finds, each a tick shorter after it
    private static void tick(int fire, int bale, long now) {
        HurtFires.before(ID, left(fire, bale), now);
        HurtFires.after(ID, left(Math.max(0, fire - 1), Math.max(0, bale - 1)), now);
    }

    @AfterEach
    void forget() {
        HurtFires.forget();
    }

    @Test
    void aBurningIsWhoseHitHasLitIt() {
        HurtFires.touch(ID, Behind.of(shooter), 10);
        tick(100, 0, 11);
        assertEquals(new Behind(By.PLAYER, shooter), HurtFires.lit(ID, FIRE));
        assertNull(HurtFires.lit(ID, BALE));
        // it burns on by itself; another's plain bullet does not take it over
        HurtFires.touch(ID, Behind.of(zombie), 12);
        tick(99, 0, 12);
        assertEquals(By.PLAYER, HurtFires.lit(ID, FIRE).by());
        // another's fire does, of its own kind alone
        HurtFires.touch(ID, Behind.TURRET, 13);
        tick(98, 200, 13);
        assertEquals(By.PLAYER, HurtFires.lit(ID, FIRE).by());
        assertEquals(By.TURRET, HurtFires.lit(ID, BALE).by());
    }

    @Test
    void lavaIsNobodys() {
        tick(100, 0, 5);
        assertNull(HurtFires.lit(ID, FIRE));
        // long after a hit
        HurtFires.touch(ID, Behind.of(shooter), 10);
        tick(98, 0, 10);
        tick(120, 0, 20);
        assertNull(HurtFires.lit(ID, FIRE));
        // lit by one, then kept on by the lava
        HurtFires.touch(ID, Behind.of(shooter), 21);
        tick(150, 0, 21);
        assertEquals(By.PLAYER, HurtFires.lit(ID, FIRE).by());
        tick(200, 0, 30);
        assertNull(HurtFires.lit(ID, FIRE));
    }

    @Test
    void aBurningPutOutIsForgotten() {
        HurtFires.touch(ID, Behind.of(shooter), 1);
        tick(1, 0, 1);
        assertNull(HurtFires.lit(ID, FIRE));
        HurtFires.touch(ID, Behind.of(shooter), 2);
        tick(50, 0, 2);
        HurtFires.sweep(100);
        assertEquals(By.PLAYER, HurtFires.lit(ID, FIRE).by());
        HurtFires.sweep(300);
        assertNull(HurtFires.lit(ID, FIRE));
    }

    @Test
    void onesOwnIsOnesOwn() {
        assertEquals(By.SELF, Behind.of(burnt).to(burnt));
        assertEquals(By.PLAYER, Behind.of(shooter).to(burnt));
        assertEquals(By.MOB, Behind.of(zombie).to(burnt));
        assertEquals(By.TURRET, Behind.TURRET.to(burnt));
    }

    @Test
    void aPuddleIsTheFirstTolds() {
        Object fire = new Object(), stray = new Object();
        HurtFires.puddle(fire, null);
        assertNull(HurtFires.puddleOf(fire));
        HurtFires.puddle(fire, Behind.of(shooter));
        HurtFires.puddle(fire, Behind.THING);
        assertEquals(By.PLAYER, HurtFires.puddleOf(fire).by());
        assertNull(HurtFires.puddleOf(stray));
    }
}
