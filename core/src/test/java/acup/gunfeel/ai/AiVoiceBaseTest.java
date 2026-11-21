package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.AiVoiceBase.Heard;
import acup.gunfeel.ai.AiVoiceBase.Line;
import acup.gunfeel.ai.AiVoiceBase.Said;

// AI mobs' call-outs: not too often, not over one another, an urgent one over that; a voice of its own each.
class AiVoiceBaseTest {
    static final long NEVER = Long.MIN_VALUE / 2;
    /** a mob's squad, and another's */
    static final Object ME = new Object(), OTHER = new Object();

    @Test
    void oneMobNotTooOften() {
        ArrayDeque<Said> r = new ArrayDeque<>();
        assertTrue(AiVoiceBase.allowed(r, NEVER, 0, 0, Line.RELOADING, 1000, ME));
        assertFalse(AiVoiceBase.allowed(r, 1000, 0, 0, Line.CONTACT, 1000 + AiVoiceBase.BOT_GAP - 1, ME));
        assertTrue(AiVoiceBase.allowed(r, 1000, 0, 0, Line.CONTACT, 1000 + AiVoiceBase.BOT_GAP, ME));
        // a grenade, seen or its own, it says however lately it spoke
        assertTrue(AiVoiceBase.allowed(r, 1000, 0, 0, Line.GRENADE, 1001, ME));
        assertTrue(AiVoiceBase.allowed(r, 1000, 0, 0, Line.FRAG_OUT, 1001, ME));
    }

    @Test
    void noTwoNearAtOnce() {
        ArrayDeque<Said> r = new ArrayDeque<>();
        r.add(new Said(0, 0, Line.RELOADING, 1000, OTHER));
        assertFalse(AiVoiceBase.allowed(r, NEVER, 3, 0, Line.CONTACT, 1010, ME));
        // farther off, or later, it may
        assertTrue(AiVoiceBase.allowed(r, NEVER, AiVoiceBase.CHATTER_NEAR + 1, 0, Line.CONTACT, 1010, ME));
        assertTrue(AiVoiceBase.allowed(r, NEVER, 3, 0, Line.CONTACT, 1000 + AiVoiceBase.CHATTER, ME));
        assertTrue(AiVoiceBase.allowed(r, NEVER, 3, 0, Line.MAN_DOWN, 1010, ME));
    }

    @Test
    void theSameLineNotAgainNear() {
        ArrayDeque<Said> r = new ArrayDeque<>();
        r.add(new Said(0, 0, Line.RELOADING, 1000, OTHER));
        assertFalse(AiVoiceBase.allowed(r, NEVER, 12, 0, Line.RELOADING, 1100, ME));
        assertTrue(AiVoiceBase.allowed(r, NEVER, AiVoiceBase.LINE_NEAR + 1, 0, Line.RELOADING, 1100, ME));
        assertTrue(AiVoiceBase.allowed(r, NEVER, 12, 0, Line.RELOADING, 1000 + AiVoiceBase.LINE_GAP, ME));
        r.clear();
        r.add(new Said(0, 0, Line.GRENADE, 1000, OTHER));
        assertFalse(AiVoiceBase.allowed(r, NEVER, 12, 0, Line.GRENADE, 1000 + AiVoiceBase.URGENT_GAP - 1, ME));
        assertTrue(AiVoiceBase.allowed(r, NEVER, 12, 0, Line.GRENADE, 1000 + AiVoiceBase.URGENT_GAP, ME));
    }

    @Test
    void oldLinesAreLetGo() {
        ArrayDeque<Said> r = new ArrayDeque<>();
        r.add(new Said(0, 0, Line.CONTACT, 1000, OTHER));
        // LINE_GAP itself: still kept
        AiVoiceBase.allowed(r, NEVER, 0, 0, Line.CONTACT, 1000 + AiVoiceBase.LINE_GAP, ME);
        assertEquals(1, r.size());
        AiVoiceBase.allowed(r, NEVER, 0, 0, Line.CONTACT, 1000 + AiVoiceBase.LINE_GAP + 1, ME);
        assertTrue(r.isEmpty());
    }

    @Test
    void everyVoiceIsUsedAndAMobKeepsItsOwn() {
        int[] n = new int[AiVoiceBase.VOICES];
        for (int id = 0; id < 300; id++) {
            int v = AiVoiceBase.voice(id);
            assertEquals(v, AiVoiceBase.voice(id));
            n[v]++;
        }
        for (int v = 0; v < AiVoiceBase.VOICES; v++) assertTrue(n[v] > 60, "voice " + v + ": " + n[v]);
    }

    @Test
    void theMostASecondIsCountedBySquad() {
        Object a = new Object(), b = new Object();
        // a: three within a second; b: two, a second apart
        List<Heard> h = List.of(new Heard(0, a), new Heard(5, b), new Heard(10, a), new Heard(19, a), new Heard(25, b), new Heard(40, a));
        assertEquals(3, AiVoiceBase.mostASecond(h));
        assertEquals(1, AiVoiceBase.mostASecond(List.of(new Heard(0, a), new Heard(AiVoiceBase.SECOND, a), new Heard(0, b))));
        assertEquals(0, AiVoiceBase.mostASecond(List.of()));
    }

    @Test
    void aSquadSaysTwoLinesASecondAtMostUrgentOrNot() {
        ArrayDeque<Said> r = new ArrayDeque<>();
        r.add(new Said(0, 0, Line.MAN_DOWN, 1000, ME));
        r.add(new Said(20, 0, Line.FRAG_OUT, 1005, ME));
        assertFalse(AiVoiceBase.allowed(r, NEVER, 40, 0, Line.GRENADE, 1010, ME));
        assertTrue(AiVoiceBase.allowed(r, NEVER, 40, 0, Line.GRENADE, 1010, OTHER));
        assertTrue(AiVoiceBase.allowed(r, NEVER, 40, 0, Line.GRENADE, 1000 + AiVoiceBase.SECOND, ME));
    }
}
