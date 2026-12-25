package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class AimReturnsTest {
    // as Minecraft's entities are equal
    private record Player(int id, Object body) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Player p && p.id == id;
        }

        @Override
        public int hashCode() {
            return id;
        }
    }

    @Test
    void thePressOfADeadPlayerIsNotTheNextOnes() {
        var players = AimReturns.<Player>perPlayer();
        Player dead = new Player(1, new Object()), alive = new Player(1, new Object());
        assertEquals(dead, alive);
        players.put(dead, new AimReturn());
        assertNull(players.get(alive));
    }
}
