package acup.gunfeel.ammo.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.util.MovementInput;

/** The confused player's input on 1.7.10, whose sneaking has slowed it already. */
class RubberClientTest {
    private static MovementInput in(float forward, float strafe, boolean jump, boolean sneak) {
        MovementInput in = new MovementInput();
        in.moveForward = forward;
        in.moveStrafe = strafe;
        in.jump = jump;
        in.sneak = sneak;
        return in;
    }

    @Test
    void jumpingSneaksAndIsSlowed() {
        MovementInput in = in(1F, -1F, true, false);
        RubberClient.swap(in, false);
        assertEquals(-0.3F, in.moveForward, 1e-6F);
        assertEquals(0.3F, in.moveStrafe, 1e-6F);
        assertTrue(in.sneak);
        assertFalse(in.jump);
    }

    @Test
    void sneakingJumpsAtFullPace() {
        MovementInput in = in(0.3F, 0F, false, true);
        RubberClient.swap(in, false);
        assertEquals(-1F, in.moveForward, 1e-6F);
        assertFalse(in.sneak);
        assertTrue(in.jump);
    }

    @Test
    void ridingKeepsJumpAndSneak() {
        MovementInput in = in(1F, 0F, true, false);
        RubberClient.swap(in, true);
        assertEquals(-1F, in.moveForward, 1e-6F);
        assertTrue(in.jump);
        assertFalse(in.sneak);
    }
}
