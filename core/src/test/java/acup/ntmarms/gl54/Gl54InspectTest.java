package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gl54.Gl54Reload.Key;
import acup.ntmarms.gl54.Gl54Reload.Track;

class Gl54InspectTest {
    static List<Key> keys(String part) {
        return Gl54Inspect.tracks().stream().filter(t -> t.part().equals(part)).findFirst().orElseThrow().keys();
    }

    @Test
    void itBeginsAndEndsAtRest() {
        for (Track t : Gl54Inspect.tracks()) {
            List<Key> k = t.keys();
            assertEquals(0, k.get(0).at(), t.part());
            assertTrue(t.end() <= Gl54Inspect.MS, t.part());
            for (int axis = 0; axis < 6; axis++) {
                assertEquals(0, k.get(0).axis(axis), t.part());
                assertEquals(0, k.get(k.size() - 1).axis(axis), t.part());
            }
            for (int i = 1; i < k.size(); i++) assertTrue(k.get(i).at() > k.get(i - 1).at(), t.part() + " key " + i);
        }
    }

    // the bolt goes with its handle, and nothing of the gun's turns in it but the magazine in the hand
    @Test
    void theBoltGoesWithTheHandle() {
        assertEquals(keys("ChargingHandle"), keys("BoltCarrier"));
        for (Key k : keys("BoltCarrier")) assertTrue(k.x() == 0 && k.y() == 0 && k.rx() == 0 && k.ry() == 0 && k.rz() == 0);
        assertEquals(Gl54Reload.STROKE, keys("BoltCarrier").stream().mapToDouble(Key::z).min().orElseThrow());
    }

    // the clicks are heard as the magazine goes, is home, and the handle is, within the tick the server can choose
    @Test
    void theSoundsAreHeardWithTheParts() {
        List<Key> mag = keys("Magazine"), handle = keys("BoltCarrier");
        assertEquals(Gl54Inspect.OUT, mag.get(1).at());
        assertEquals(Gl54Inspect.HOME, mag.get(mag.size() - 1).at());
        assertEquals(Gl54Inspect.SHUT, handle.get(handle.size() - 1).at());
        assertEquals(Gl54Inspect.OUT + 30, Gl54Inspect.SOUND_OUT * 50 + 160, 25);
        assertEquals(Gl54Inspect.HOME, Gl54Inspect.SOUND_IN * 50 + 220, 25);
        assertEquals(Gl54Inspect.SHUT, Gl54Inspect.SOUND_HANDLE * 50 + 260, 25);
        int asked = 0;
        for (int t = 0; t <= Gl54Inspect.TICKS; t++) if (Gl54Inspect.cues(t) != 0) asked++;
        assertEquals(3, asked);
    }

    @Test
    void theGrenadeIsSeenWhileTheMagazineIsOut() {
        for (int t = 0; t <= Gl54Inspect.MS; t += 10) assertEquals(t >= 1690 && t < 2840, Gl54Inspect.grenadesShown(t), "at " + t);
    }
}
