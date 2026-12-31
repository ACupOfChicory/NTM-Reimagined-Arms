package acup.ntmarms.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

// A line's sound: ntmarms:ai.voice.v<n>.<id> (the voice's core in AiVoiceBaseTest).
class AiVoiceTest {
    @Test
    void aLineSoundsInItsVoice() {
        assertEquals("ntmarms:ai.voice.v1.frag_out", AiVoice.sound(0, AiVoiceBase.Line.FRAG_OUT).toString());
    }
}
