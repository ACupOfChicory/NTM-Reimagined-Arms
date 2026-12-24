package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** The game's way with a worn piece's points (LivingEntity.collectEquipmentChanges), and the balance switched meanwhile. */
class ArmorPointsTest {
    /** a piece: its points, whether of a combat set (none by the balance) */
    private record Piece(int points, boolean combat) {
    }

    private static final Piece COMBAT = new Piece(5, true), IRON = new Piece(3, false);

    private boolean arms;

    private int list(Piece p) {
        return p == null || p.combat && arms ? 0 : p.points;
    }

    private final class Body implements ArmorPoints.Wearer {
        final Piece[] worn = new Piece[ArmorPoints.PLACES], last = new Piece[ArmorPoints.PLACES];
        final int[] points = new int[ArmorPoints.PLACES];

        void wear(Piece p) {
            Arrays.fill(worn, p);
        }

        // the old piece's go by its list now, the new one's come
        void tick() {
            for (int i = 0; i < worn.length; i++) if (worn[i] != last[i]) {
                if (list(last[i]) != 0) points[i] = 0;
                if (list(worn[i]) != 0) points[i] = list(worn[i]);
                last[i] = worn[i];
            }
        }

        int armor() {
            return Arrays.stream(points).sum();
        }

        @Override public void clear(int place) { points[place] = 0; }
        @Override public void put(int place) { points[place] = list(worn[place]); }
    }

    private void balance(boolean on, Body body, boolean again) {
        arms = on;
        if (again) ArmorPoints.again(body);
    }

    private Body dressed(boolean arms) {
        this.arms = arms;
        Body b = new Body();
        b.wear(COMBAT);
        b.tick();
        return b;
    }

    @Test void putOnBeforeTheBalanceAndTakenOffUnderIt() {
        Body b = dressed(false);
        assertEquals(20, b.armor());
        balance(true, b, true);
        assertEquals(0, b.armor(), "worn: as one put on now");
        b.wear(null);
        b.tick();
        assertEquals(0, b.armor());
        // without it a bare body keeps them
        b = dressed(false);
        balance(true, b, false);
        b.wear(null);
        b.tick();
        assertEquals(20, b.armor());
    }

    @Test void putOnUnderTheBalanceAndItIsSwitchedOff() {
        Body b = dressed(true);
        assertEquals(0, b.armor());
        balance(false, b, true);
        assertEquals(20, b.armor());
        b.wear(null);
        b.tick();
        assertEquals(0, b.armor());
        b = dressed(true);
        balance(false, b, false);
        assertEquals(0, b.armor(), "without it the set gives nothing till it is put on again");
    }

    @Test void takenOffInTheVeryTickOfTheChange() {
        // the game has not looked at the body yet
        Body b = dressed(false);
        b.wear(null);
        balance(true, b, true);
        b.tick();
        assertEquals(0, b.armor());
        // it has, by the new list
        b = dressed(false);
        b.wear(null);
        arms = true;
        b.tick();
        ArmorPoints.again(b);
        assertEquals(0, b.armor());
    }

    @Test void aSetOutsideTheTableKeepsItsPoints() {
        Body b = new Body();
        b.wear(IRON);
        b.tick();
        balance(true, b, true);
        assertEquals(12, b.armor());
        balance(false, b, true);
        assertEquals(12, b.armor());
    }

    @Test void aChangeIsToldOnce() {
        var p = new ArmorPoints();
        assertFalse(p.changed(true), "the first look is no change");
        assertFalse(p.changed(true));
        assertTrue(p.changed(false));
        assertFalse(p.changed(false));
        assertTrue(p.changed(true));
        p.forget();
        assertFalse(p.changed(false));
    }
}
