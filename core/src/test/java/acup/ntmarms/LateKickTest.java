package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// The model's kick is the shot's, not the moment's the gun is drawn again: a shot fired in third person (or with the
// interface hidden, F1) has kicked by the time the player is back in first person.
class LateKickTest {
    static final Object GUN = "gun", OTHER = "other gun";
    static final Recoil BACK = Spring.parse("5,0.05,0.25,0.2");
    static final long MS = 1_000_000L;

    final ShotWatch<Object> watch = new ShotWatch<>();
    long now = 7_000_000 * MS, stamp;

    @BeforeEach
    void noKicks() {
        ModelKick.at(Long.MAX_VALUE / 2, new float[5]);
        assertTrue(ModelKick.idle());
    }

    // a frame of the game `ms` after the last, the gun in hand; drawn: in first person
    void frame(double ms, boolean drawn) {
        now += (long) (ms * MS);
        watch.frame(GUN, stamp, now);
        if (!drawn) return;
        // the hands come some milliseconds after the frame began
        long hands = now + 4 * MS;
        long age = watch.age(GUN, stamp, hands);
        if (age >= 0) ModelKick.add(hands - age, 1F, 1F, 1F, new Random(1), BACK, BACK, BACK, BACK, BACK);
    }

    void shoot() {
        stamp += 50;
    }

    // how far back the gun is pushed right now
    float back() {
        float[] sum = new float[5];
        ModelKick.at(now + 4 * MS, sum);
        return sum[4];
    }

    @Test
    void aShotInFirstPersonKicksFromItsBeginningAtAnyFrameRate() {
        for (double ms : new double[] {2, 7, 16.7, 50, 100, 200}) {
            noKicks();
            for (int i = 0; i < 5; i++) frame(ms, true);
            assertTrue(ModelKick.idle());
            shoot();
            frame(ms, true);
            assertEquals(1, ModelKick.shots());
            assertEquals(BACK.at(0F), back(), 0F, "the kick begins with the frame, " + ms + " ms a frame");
            frame(ms, true);
            assertEquals(ms / 1000 >= BACK.length() ? 0F : BACK.at((float) (ms / 1000)), back(), 1e-4F);
        }
    }

    @Test
    void backInFirstPersonAnOldShotDoesNotKick() {
        frame(16, true);
        for (int i = 0; i < 3; i++) {
            shoot();
            frame(16, false);
        }
        // the game goes on a while before the player is back
        for (int i = 0; i < 125; i++) frame(16, false);
        frame(16, true);
        assertEquals(0F, back(), "a shot of two seconds ago");
        assertTrue(ModelKick.idle());
    }

    @Test
    void backAtOnceTheRestOfTheKickPlays() {
        frame(16, true);
        shoot();
        frame(16, false);
        for (int i = 0; i < 5; i++) frame(20, false);
        frame(20, true);
        // noticed as its frame began, 124 ms before these hands
        assertEquals(BACK.at(0.124F), back(), 1e-4F);
        assertNotEquals(0F, back());
        // once
        frame(1000, true);
        assertTrue(back() == 0F && ModelKick.idle());
    }

    @Test
    void aGunTakenInHandDoesNotKickForWhatItFiredBefore() {
        stamp = 5000;
        frame(16, true);
        assertTrue(ModelKick.idle());
        // a gun drawn but not in hand any more (a slot changed): its new shot kicks as it is seen
        assertEquals(-1L, watch.age(OTHER, 100, now));
        assertEquals(0L, watch.age(OTHER, 150, now));
        assertEquals(-1L, watch.age(OTHER, 150, now));
    }
}
