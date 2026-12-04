package acup.gunfeel.nuke;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WastePassTest {
    @Test
    void marksOnlyThePassAndOnlyWhileItGoesOff() {
        Object pass = new Object(), other = new Object();
        boolean[] seen = new boolean[3];
        WastePass.run(pass, () -> {
            seen[0] = WastePass.is(pass);
            seen[1] = WastePass.is(other);
            seen[2] = WastePass.is(null);
        });
        assertTrue(seen[0]);
        assertFalse(seen[1]);
        assertFalse(seen[2]);
        assertFalse(WastePass.is(pass));
        assertThrows(IllegalStateException.class, () -> WastePass.run(pass, () -> { throw new IllegalStateException(); }));
        assertFalse(WastePass.is(pass), "cleared after it throws");
    }
}
