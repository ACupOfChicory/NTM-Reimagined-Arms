package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

// Worlds.entities is the server's: a level that is not a server's (a client's) is refused by name, not cast
class LevelEntitiesTest {
    @Test
    void notAServerLevelRefusedByName() {
        assertEquals("Worlds.entities: server levels only, not java.lang.Object",
                assertThrows(IllegalArgumentException.class, () -> LevelEntities.ofServer(new Object())).getMessage());
        assertEquals("Worlds.entities: server levels only, not null", assertThrows(IllegalArgumentException.class, () -> LevelEntities.ofServer(null)).getMessage());
    }
}
