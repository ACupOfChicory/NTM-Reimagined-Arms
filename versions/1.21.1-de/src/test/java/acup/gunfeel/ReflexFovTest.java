package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.Test;

// The GL-54's aim ring is put on the glass by the world's field of view as it is drawn, zoomed by the aim (ReflexMath.
// handSlope: 46.9 of 70), and the hand's: not by the setting, which the ring, only there when aimed, is never drawn at.
class ReflexFovTest {
    @Test
    void theAimRingTakesTheFieldsOfViewDrawn() throws IOException {
        Set<String> calls = ClientClasses.calls("acup/gunfeel/gl54/ReflexDraw");
        assertFalse(calls.contains("Options.fov()Lnet/minecraft/client/OptionInstance;"), "the field of view of the options");
        assertTrue(calls.contains("Tracers.worldFov()F"), "the world's field of view");
        assertTrue(calls.contains("Tracers.hudFov(Lnet/minecraft/client/Camera;)F"), "the hand's field of view");
    }
}
