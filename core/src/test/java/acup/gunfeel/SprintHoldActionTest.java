package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

// A press held back by the sprint delay comes back as what it was: a key's own action, or a click on a receiver
class SprintHoldActionTest {
    private enum Key { FIRST, SECOND }

    private final UUID id = new UUID(1, 2);
    private final SprintHold<String, Key> hold = new SprintHold<>();
    private final SprintHold.State<String, Key> s = hold.tick(id);
    private final List<String> fired = new ArrayList<>();
    private boolean held = true;

    private final SprintHold.Retry<String, Key, String, String> retry = new SprintHold.Retry<>() {
        public String gun(String stack) { return stack; }
        public String validGun(String stack) { return stack; }
        public boolean held(String stack, int index, Key key) { return held; }
        public boolean idle(String stack, int index) { return true; }
        public void fire(String stack, String player, String gun, int index, int receiver, SprintHold.State<String, Key> state) {
            assertNull(state.key);
            fired.add(state.action == null ? "receiver " + receiver : "action " + state.action);
        }
    };

    private void press(Key key, boolean own) {
        s.time = 0.1F;
        hold.pressing(key);
        hold.gun(s, "gun");
        hold.index(s, 0);
        assertFalse(own ? hold.allowAction(s) : hold.allowClick(s, 0));
        hold.pressing(null);
    }

    private void retry(float time) {
        s.time = time;
        hold.retry(s, "gun", "player", retry);
    }

    @Test
    void anActionComesBackOnceAsTheAction() {
        press(Key.SECOND, true);
        retry(0.05F);
        assertEquals(List.of(), fired);
        retry(0F);
        retry(0F);
        assertEquals(List.of("action SECOND"), fired);
    }

    @Test
    void theLastPressIsTheOneKept() {
        press(Key.SECOND, true);
        press(Key.FIRST, false);
        retry(0F);
        press(Key.FIRST, false);
        press(Key.SECOND, true);
        retry(0F);
        assertEquals(List.of("receiver 0", "action SECOND"), fired);
    }

    @Test
    void aKeyLetGoIsForgotten() {
        press(Key.SECOND, true);
        held = false;
        retry(0F);
        held = true;
        retry(0F);
        assertEquals(List.of(), fired);
    }
}
