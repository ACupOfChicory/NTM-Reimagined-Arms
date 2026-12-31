package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.host.AmmoShelf;

/** The universal ammo bag in AmmoLockBase: every round a gun takes is there without end, nothing is spent or given back. */
class UniversalBagTest {
    /** A round: how many of it an item loads, whether it has an item. */
    record Round(String name, int per, boolean item) {
    }

    static final class Stack {
        final Round round;
        int count;

        Stack(Round round, int count) {
            this.round = round;
            this.count = count;
        }
    }

    static final class Gun {
        boolean locked, fromBag;
        Round chosen, type;
        int amount;
    }

    static final Round A = new Round("a", 1, true), B = new Round("b", 5, true), C = new Round("c", 1, true), BARE = new Round("bare", 1, false);
    static final List<Round> TAKES = List.of(BARE, A, B, C);
    static final int CAPACITY = 12;

    /** The inventory's slots; the bag is there or not. What the core does to the player's items is counted. */
    final List<Stack> inv = new ArrayList<>();
    boolean bag;
    int touched;

    final AmmoShelf shelf = (AmmoShelf) Proxy.newProxyInstance(AmmoShelf.class.getClassLoader(), new Class<?>[] {AmmoShelf.class}, (self, m, a) -> switch (m.getName()) {
        case "locked" -> ((Gun) a[0]).locked;
        case "chosen" -> ((Gun) a[0]).chosen;
        case "unchoose" -> {
            ((Gun) a[0]).chosen = null;
            yield null;
        }
        case "fromBag" -> ((Gun) a[0]).fromBag;
        case "setFromBag" -> {
            ((Gun) a[0]).fromBag = (boolean) a[2];
            yield null;
        }
        case "accepted" -> TAKES;
        case "getAmount" -> ((Gun) a[1]).amount;
        case "setAmount" -> {
            ((Gun) a[1]).amount = (int) a[2];
            yield null;
        }
        case "getType" -> ((Gun) a[1]).type;
        case "setType" -> {
            ((Gun) a[1]).type = (Round) a[2];
            yield null;
        }
        case "getCapacity", "capacity" -> CAPACITY;
        case "ammoReloadCount" -> ((Round) a[0]).per;
        case "matchesAmmo" -> ((Stack) a[1]).round == a[0];
        case "ownCount" -> AmmoShelf.NOT_OWN;
        case "getContainerSize" -> inv.size();
        case "getItem" -> inv.get((int) a[1]);
        case "isEmpty" -> ((Stack) a[0]).count <= 0;
        case "getCount" -> ((Stack) a[0]).count;
        case "ammoBag" -> null;
        case "isInfiniteBag" -> false;
        case "universal" -> bag;
        case "hasItem" -> ((Round) a[0]).item;
        case "ammoStack" -> ((Round) a[0]).item ? new Stack((Round) a[0], 1) : null;
        case "copyWithCount" -> new Stack(((Stack) a[0]).round, (int) a[1]);
        case "inventory" -> inv;
        case "removeItem" -> {
            inv.get((int) a[1]).count -= (int) a[2];
            touched++;
            yield null;
        }
        case "add" -> {
            inv.add(new Stack(((Stack) a[1]).round, ((Stack) a[1]).count));
            ((Stack) a[1]).count = 0;
            touched++;
            yield null;
        }
        default -> throw new AssertionError(m.getName());
    });

    int count(Round r) {
        return AmmoLockBase.count(r, inv, shelf);
    }

    void reload(Gun gun, int limit) {
        assertTrue(AmmoLockBase.reload("mag", gun, inv, limit, shelf));
    }

    @Test
    void everyRoundWithAnItemIsThereWithoutEnd() {
        inv.add(new Stack(A, 3));
        assertEquals(3, count(A));
        assertEquals(0, count(B));
        bag = true;
        for (Round r : List.of(A, B, C)) assertEquals(AmmoLockBase.INFINITE, count(r), r.name);
        assertEquals(0, count(BARE), "no item: not offered");
    }

    @Test
    void theChosenRoundIsLoadedAndNothingIsSpent() {
        bag = true;
        inv.add(new Stack(A, 30));
        for (Round r : List.of(A, B, C)) {
            Gun gun = new Gun();
            gun.chosen = r;
            reload(gun, Integer.MAX_VALUE);
            assertSame(r, gun.type);
            assertEquals(CAPACITY, gun.amount, r.name);
            assertFalse(gun.fromBag);
            assertSame(r, gun.chosen, "the choice stays");
        }
        assertEquals(0, touched);
        assertEquals(30, inv.get(0).count);
    }

    @Test
    void oneByOneAsTheMagazineAsks() {
        bag = true;
        Gun gun = new Gun();
        gun.chosen = C;
        for (int n = 1; n <= 4; n++) {
            reload(gun, 1);
            assertEquals(n, gun.amount);
        }
        assertEquals(0, touched);
    }

    @Test
    void withNoChoiceTheLoadedRoundGoesOnAndAnEmptyGunTakesTheFirst() {
        bag = true;
        Gun gun = new Gun();
        gun.type = C;
        gun.amount = 4;
        assertSame(C, AmmoLockBase.topUp(TAKES, gun.type, inv, shelf));
        reload(gun, Integer.MAX_VALUE);
        assertSame(C, gun.type);
        assertEquals(CAPACITY, gun.amount);

        Gun empty = new Gun();
        reload(empty, Integer.MAX_VALUE);
        assertSame(A, empty.type, "the first one with an item");

        // what lies in the inventory goes first, as in NTM; it is not spent either
        inv.add(new Stack(B, 7));
        Gun found = new Gun();
        reload(found, Integer.MAX_VALUE);
        assertSame(B, found.type);
        assertEquals(7, inv.get(0).count);
    }

    @Test
    void aLockedGunKeepsItsRound() {
        bag = true;
        inv.add(new Stack(A, 7));
        Gun gun = new Gun();
        gun.locked = true;
        gun.type = C;
        gun.chosen = B;
        reload(gun, Integer.MAX_VALUE);
        assertSame(C, gun.type);
        assertEquals(CAPACITY, gun.amount);
    }

    @Test
    void anUnloadGivesNothingBack() {
        bag = true;
        AmmoLockBase.unload("player", A, 12, false, shelf);
        assertEquals(0, touched);
        bag = false;
        AmmoLockBase.unload("player", A, 12, false, shelf);
        assertEquals(1, touched, "without the bag as before");
        assertEquals(12, count(A));
    }

    @Test
    void withoutItNothingIsThere() {
        Gun gun = new Gun();
        gun.chosen = B;
        reload(gun, Integer.MAX_VALUE);
        assertEquals(0, gun.amount);
        assertNull(AmmoLockBase.topUp(TAKES, A, inv, shelf));
        assertNull(AmmoLockBase.pick(TAKES, null, gun, inv, shelf));
        inv.add(new Stack(B, 1));
        gun.chosen = B;
        reload(gun, Integer.MAX_VALUE);
        assertEquals(5, gun.amount, "one item of five rounds");
        assertEquals(0, inv.get(0).count);
    }
}
