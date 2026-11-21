package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.BotVoice;

// A call-out off the game (AiVoiceBase.say): its sound once, at the very end, when it was said; none when kept back.
class AiVoiceSayTest {
    private final Object level = new Object();
    private static final UUID ID = new UUID(12345L, 67890L);

    private static AiBotBase bot() {
        Body b = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "x" -> 4.0;
            case "z" -> -2.0;
            case "uuid" -> ID;
            case "id" -> 7;
            default -> throw new AssertionError(m.getName());
        });
        return new AiBotBaseTest.NoLevelBot(b);
    }

    @AfterEach
    void forget() {
        AiVoiceBase.forget(level);
    }

    @Test
    void aLineSaidSoundsOnceAfterAllElse() {
        AiBotBase bot = bot();
        List<String> heard = new ArrayList<>();
        int said0 = AiVoiceBase.total();
        BotVoice voice = (l, by, v, line, range, volume, pitch) -> {
            // the end of say: the line counted, its time kept, the sign given
            heard.add(line + " " + v + " " + pitch + " said at " + bot.saidAt + " counted " + (AiVoiceBase.total() - said0) + " sign " + bot.gesture);
            assertSame(level, l);
            assertSame(bot.body, by);
            assertEquals(AiVoiceBase.RANGE, range);
            assertEquals(AiVoiceBase.VOLUME, volume);
        };
        assertTrue(AiVoiceBase.say(level, bot, AiVoiceBase.Line.CONTACT, 1000, true, voice));
        int own = ID.hashCode();
        assertEquals(List.of("CONTACT " + AiVoiceBase.voice(own) + " " + AiVoiceBase.pitch(own) + " said at 1000 counted 1 sign " + PoseAction.SIGNAL_POINT), heard);
        // the same mob again at once: kept back, no sound
        int kept = AiVoiceBase.kept;
        assertFalse(AiVoiceBase.say(level, bot, AiVoiceBase.Line.RELOADING, 1001, true, voice));
        assertEquals(kept + 1, AiVoiceBase.kept);
        assertEquals(1, heard.size());
        // the setting off: nothing at all, not even kept back
        assertFalse(AiVoiceBase.say(level, bot, AiVoiceBase.Line.MAN_DOWN, 5000, false, voice));
        assertEquals(kept + 1, AiVoiceBase.kept);
        assertEquals(1, heard.size());
    }

    @Test
    void aVoicesPitchStaysWithinItsSpan() {
        for (int own = -500; own < 500; own++) {
            float p = AiVoiceBase.pitch(own * 7919);
            assertTrue(p >= 0.94F && p < 1.06F, "pitch " + p);
        }
    }
}
