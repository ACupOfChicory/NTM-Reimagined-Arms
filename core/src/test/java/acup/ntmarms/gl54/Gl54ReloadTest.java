package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gl54.Gl54Reload.Key;
import acup.ntmarms.gl54.Gl54Reload.Track;

class Gl54ReloadTest {
    static final List<List<Track>> ALL = List.of(Gl54Reload.begin(true), Gl54Reload.begin(false), Gl54Reload.end(false), Gl54Reload.end(true));

    static int length(List<Track> tracks) {
        return tracks.stream().mapToInt(Track::end).max().orElse(0);
    }

    static Track track(List<Track> tracks, String part) {
        return tracks.stream().filter(t -> t.part().equals(part)).findFirst().orElseThrow();
    }

    static void sameMove(Key a, Key b) {
        for (int i = 0; i < 6; i++) assertEquals(a.axis(i), b.axis(i), "axis " + i);
    }

    // the swap at 1.4 s, the shot at 2.0 s, of an empty gun at 2.5 s: the animation neither is cut nor waits
    @Test
    void theReloadsTimesAreFilled() {
        assertEquals(1400, length(Gl54Reload.begin(true)));
        assertEquals(1400, length(Gl54Reload.begin(false)));
        assertEquals(2000, 1400 + length(Gl54Reload.end(false)));
        assertEquals(2500, 1400 + length(Gl54Reload.end(true)));
        for (List<Track> tracks : ALL) for (Track t : tracks) {
            assertEquals(0, t.keys().get(0).at(), t.part());
            for (int i = 1; i < t.keys().size(); i++) assertTrue(t.keys().get(i).at() > t.keys().get(i - 1).at(), t.part() + " key " + i);
        }
    }

    // each animation takes the gun over where the one before leaves it, and leaves it at rest
    @Test
    void noJumpBetweenTheAnimations() {
        Key rest = new Key(0, Gl54Reload.Ease.LINEAR, 0, 0, 0, 0, 0, 0);
        for (boolean inserted : new boolean[] {true, false}) {
            List<Track> begin = Gl54Reload.begin(inserted);
            sameMove(rest, track(begin, "Gun").keys().get(0));
            List<Key> gun = track(begin, "Gun").keys(), mag = track(begin, "Magazine").keys();
            sameMove(rest, mag.get(mag.size() - 1));
            for (boolean empty : new boolean[] {true, false}) {
                sameMove(gun.get(gun.size() - 1), track(Gl54Reload.end(empty), "Gun").keys().get(0));
                for (Track t : Gl54Reload.end(empty)) sameMove(rest, t.keys().get(t.keys().size() - 1));
            }
        }
        sameMove(rest, track(Gl54Reload.begin(true), "Magazine").keys().get(0));
    }

    // the hand's path of an empty gun is told from the other by the handle's bus
    @Test
    void onlyAnEmptyGunIsCocked() {
        assertTrue(Gl54Reload.end(true).stream().anyMatch(t -> t.part().equals("ChargingHandle") && t.moves(2)));
        assertFalse(Gl54Reload.end(false).stream().anyMatch(t -> t.part().equals("ChargingHandle")));
        for (boolean inserted : new boolean[] {true, false})
            assertFalse(Gl54Reload.begin(inserted).stream().anyMatch(t -> t.part().equals("ChargingHandle")));
    }

    @Test
    void theMagazineIsSeenWhenThereIsOne() {
        assertFalse(Gl54Reload.magazineShown(false, false, false), "a new gun has none");
        assertTrue(Gl54Reload.magazineShown(true, false, false));
        assertTrue(Gl54Reload.magazineShown(false, true, false), "the hand brings the first");
        assertTrue(Gl54Reload.magazineShown(false, false, true), "the gun's data may come a moment after the swap");
    }

    @Test
    void theGrenadeOnTopIsTheOldMagazinesThenTheNewOnes() {
        GunMag left = new GunMag(List.of("ap", "he"), "he", List.of(), true, false);
        GunMag spent = new GunMag(List.of(), "", List.of(), true, false);
        List<String> next = List.of("smoke", "he");
        assertEquals("ap", Gl54Reload.grenadeShown(true, 500, left, next));
        assertNull(Gl54Reload.grenadeShown(true, 500, spent, next), "an empty magazine is seen empty");
        assertEquals("smoke", Gl54Reload.grenadeShown(true, 1100, left, next));
        assertEquals("smoke", Gl54Reload.grenadeShown(true, 1100, spent, next));
        assertNull(Gl54Reload.grenadeShown(true, 1100, left, List.of()));
        assertNull(Gl54Reload.grenadeShown(true, 100, left, next), "in the gun it is not seen");
        assertNull(Gl54Reload.grenadeShown(true, 1350, left, next));
        assertNull(Gl54Reload.grenadeShown(false, 1100, left, next));
        // the change is while the magazine is away below
        for (Key k : track(Gl54Reload.begin(true), "Magazine").keys())
            if (k.at() == Gl54Reload.AWAY || k.at() == Gl54Reload.AWAY_TO) assertEquals(-3.4, k.y());
        assertTrue(Gl54Reload.CHANGED > Gl54Reload.AWAY && Gl54Reload.CHANGED < Gl54Reload.AWAY_TO);
    }

    // each sound's click falls on the frame its part goes or is home, within the tick the server can choose
    @Test
    void theSoundsAreHeardWithTheParts() {
        List<Key> mag = track(Gl54Reload.begin(true), "Magazine").keys(), handle = track(Gl54Reload.end(true), "ChargingHandle").keys();
        int goes = 0, home = 0, shut = handle.get(handle.size() - 1).at();
        for (Key k : mag) if (k.y() == 0 && k.at() < 700) goes = k.at();
        for (Key k : mag) if (home == 0 && k.y() == 0 && k.at() > 700) home = k.at();
        assertEquals(goes, Gl54Reload.SOUND_OUT * 50 + 160, 25);
        assertEquals(home, Gl54Reload.SOUND_IN * 50 + 220, 25);
        assertEquals(shut, Gl54Reload.SOUND_HANDLE * 50 + 260, 25);
    }

    static String sounds(boolean reload, boolean cocked) {
        StringBuilder out = new StringBuilder();
        for (int t = 0; t <= 40; t++) {
            int c = Gl54Casing.cues(false, reload, cocked, t, true, 2);
            if (c != 0) out.append(c).append('@').append(t).append(' ');
        }
        return out.toString().trim();
    }

    // the handle only after an empty gun's reload; each once, by the animation that plays now: one cut short asks for no more
    @Test
    void eachSoundOnce() {
        assertEquals(Gl54Casing.CUE_MAG_OUT + "@5 " + Gl54Casing.CUE_MAG_IN + "@21", sounds(true, false));
        assertEquals(Gl54Casing.CUE_HANDLE + "@8", sounds(false, true));
        assertEquals("", sounds(false, false));
    }
}
