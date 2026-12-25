package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// The casings' bodies drawn before the water and their smoke where NTM has it, from one state a frame.
class NtmCasingsTest {
    private final Object group = new Object(), state = new Object();

    @BeforeEach
    void frame() {
        NtmCasings.forget();
    }

    @Test
    void theStateIsTakenOnceAFrame() {
        NtmCasings.bodies(group, state, () -> assertFalse(NtmCasings.smokeOnly(state), "the bodies are drawn now"));
        assertNotSame(state, NtmCasings.state(new Object(), Object::new), "another group's is its own");
        assertSame(state, NtmCasings.state(group, () -> {
            throw new AssertionError("taken twice: the smoke would move twice");
        }));
        assertTrue(NtmCasings.smokeOnly(state), "NTM's own draw leaves the bodies out");
        assertNotSame(state, NtmCasings.state(group, Object::new), "a second draw of the frame takes its own");
    }

    @Test
    void aFrameWithoutTheEarlyDrawIsNtms() {
        Object theirs = NtmCasings.state(group, () -> state);
        assertSame(state, theirs);
        assertFalse(NtmCasings.smokeOnly(state));
        NtmCasings.bodies(group, state, () -> {});
        NtmCasings.forget();
        assertNotSame(state, NtmCasings.state(group, Object::new), "nothing goes over into the next frame");
        assertFalse(NtmCasings.smokeOnly(state));
    }

    // the bodies did not come out: NTM draws all of the same state
    @Test
    void aFailureLeavesTheCasingsWhole() {
        assertThrows(IllegalStateException.class, () -> NtmCasings.bodies(group, state, () -> {
            throw new IllegalStateException();
        }));
        assertSame(state, NtmCasings.state(group, Object::new));
        assertFalse(NtmCasings.smokeOnly(state));
    }

    // before the smoke copies the depth (SmokeRender.afterOpaque, a normal listener of the same stage)
    @Test
    void itComesFirstOfItsStage() throws Exception {
        assertEquals(EventPriority.HIGHEST, NtmCasings.class.getMethod("stage", RenderLevelStageEvent.class).getAnnotation(SubscribeEvent.class).priority());
    }
}
