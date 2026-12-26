package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.MagShelf;

/** The universal ammo bag and the GL-54: a full magazine of every kind without end, none taken and none given back. */
class UniversalMagazinesTest {
    /** The slots' contents (null: no magazine), one magazine in each; the only calls let through are reads and the gun's own. */
    final List<List<String>> slots = new ArrayList<>(Arrays.asList(null, List.of("he", "he", "ap"), full("smoke"), null));
    boolean bag = true, locked;
    GunMag gun = GunMag.NONE;

    final MagShelf shelf = (MagShelf) Proxy.newProxyInstance(MagShelf.class.getClassLoader(), new Class<?>[] {MagShelf.class}, (self, m, a) -> switch (m.getName()) {
        case "gunMag" -> gun;
        case "setGunMag" -> {
            gun = (GunMag) a[1];
            yield null;
        }
        case "locked" -> locked;
        case "getCapacity" -> MagLogic.CAPACITY;
        case "getContainerSize" -> slots.size();
        case "getItem" -> a[1];
        case "contents" -> slots.get((int) a[0]);
        case "getCount" -> slots.get((int) a[0]) == null ? 0 : 1;
        case "universal" -> bag;
        default -> throw new AssertionError(m.getName());
    });

    static List<String> full(String kind) {
        return Collections.nCopies(MagLogic.CAPACITY, kind);
    }

    List<MagLogic.Entry> entries() {
        return MagLogic.entries(MagReload.magazines(slots, shelf), MagReload.counts(slots, shelf));
    }

    @Test
    void theWheelHasAFullMagazineOfEveryKind() {
        List<MagLogic.Entry> all = entries();
        for (GrenadeKind k : GrenadeKind.values()) assertTrue(all.contains(new MagLogic.Entry(full(k.key), MagLogic.INFINITE)), k.key);
        assertTrue(all.contains(new MagLogic.Entry(slots.get(1), MagLogic.INFINITE)), "a mixed one that lies there");
        assertEquals(GrenadeKind.values().length + 1, all.size(), "the smoke of the slot is the bag's");
        bag = false;
        assertEquals(List.of(new MagLogic.Entry(full("smoke"), 1), new MagLogic.Entry(slots.get(1), 1)), entries());
    }

    @Test
    void everyKindIsLoadedAndNothingMoves() {
        for (GrenadeKind k : GrenadeKind.values()) {
            gun = gun.withWant(full(k.key)).withFresh(false);
            assertTrue(MagReload.canReload("mag", "gun", slots, shelf), k.key);
            MagReload.reloadAction("mag", "gun", slots, shelf);
            assertEquals(full(k.key).size(), gun.mag().size() + (gun.chamber().equals(k.key) && gun.mag().size() < 8 ? 1 : 0), k.key);
            assertTrue(gun.mag().stream().allMatch(k.key::equals), k.key);
            assertEquals(MagLogic.INFINITE, MagReload.count(full(k.key), slots, shelf));
        }
        assertEquals(Arrays.asList(null, List.of("he", "he", "ap"), full("smoke"), null), slots);
    }

    @Test
    void afterAShotTheSameKindIsThereAgain() {
        gun = gun.withWant(full("ap"));
        MagReload.reloadAction("mag", "gun", slots, shelf);
        gun = gun.withFresh(false);
        gun = gun.afterShot().afterShot();
        assertEquals(full("ap"), MagReload.wanted("gun", slots, shelf));
        assertTrue(MagReload.canReload("mag", "gun", slots, shelf));
        MagReload.reloadAction("mag", "gun", slots, shelf);
        gun = gun.withFresh(false);
        assertEquals(full("ap"), gun.mag());
        assertFalse(MagReload.canReload("mag", "gun", slots, shelf), "full of it already");
    }

    @Test
    void theHudShowsNoEnd() {
        assertEquals("∞", Gl54Hud.model(GunMag.NONE, MagLogic.INFINITE, -1F).small());
        assertEquals("0000", Gl54Hud.model(GunMag.NONE, 0, -1F).small());
    }
}
