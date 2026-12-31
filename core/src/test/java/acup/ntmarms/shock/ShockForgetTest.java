package acup.ntmarms.shock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// A shock ends with the body it hit. The game tells entities apart by their number, and a respawned player is given the
// dead one's, but only after the event that tells of the new body
class ShockForgetTest {
    /** One of the game's: the same as another of its number. */
    private static final class Living {
        int id;
        boolean alive = true;
        float slowed;

        Living(int id) {
            this.id = id;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Living l && l.id == id;
        }

        @Override
        public int hashCode() {
            return id;
        }
    }

    private static final class States extends ShockStates<Living> {
        long time = 1000;

        @Override
        protected boolean client(Living e) {
            return e == null;
        }

        @Override
        protected long time(Living e) {
            return time;
        }

        @Override
        protected boolean live(Living e) {
            return e.alive;
        }

        @Override
        protected void slow(Living e, float k) {
            e.slowed = k;
        }
    }

    @Test
    void theRespawnedOneIsNeitherShockedNorImmune() {
        States s = new States();
        Living old = new Living(7), other = new Living(8);
        s.start(old, s.time);
        s.start(other, s.time);
        s.time += 10;
        old.alive = false;
        // the game's respawn: a new body with a number of its own, the event, and then the old one's number
        Living fresh = new Living(99);
        s.forget(old);
        fresh.id = old.id;
        assertEquals(0F, s.strength(fresh), "its shots spread no wider");
        assertFalse(s.shocked(fresh));
        assertFalse(s.repeat(fresh), "a new shock takes");
        assertNull(s.immune(fresh, s.time));
        // a shock of its own is a whole one, and another's goes on
        s.start(fresh, s.time);
        assertEquals(1F, s.strength(fresh));
        s.tick();
        assertEquals(1F, fresh.slowed);
        assertEquals(1F, s.strength(other));
        assertTrue(s.repeat(other));
    }
}
