package acup.ntmarms.scope;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HandPassesTest {
    private final HandPasses passes = new HandPasses();

    @Test
    void withoutAPackEveryDrawingShowsIt() {
        passes.game();
        assertTrue(passes.glass(false) && passes.here(false));
        passes.own();
        assertTrue(passes.glass(false) && passes.here(false));
    }

    @Test
    void underAPackNtmsDrawingShowsItAndTheGamesBeforeItDoesNotEndIt() {
        passes.own();
        for (int frame = 0; frame < 10; frame++) {
            assertTrue(passes.here(true));
            passes.game();
            assertTrue(passes.glass(true), "frame " + frame);
            assertFalse(passes.here(true), "frame " + frame);
            passes.own();
        }
    }

    @Test
    void underAPackWithTheGamesAloneThereIsNone() {
        passes.game();
        assertFalse(passes.glass(true), "NTM's was never there");
        passes.own();
        for (int i = 0; i < 3; i++) passes.game();
        assertFalse(passes.glass(true) || passes.here(true), "NTM's is gone");
        passes.own();
        assertTrue(passes.here(true), "and back");
    }
}
