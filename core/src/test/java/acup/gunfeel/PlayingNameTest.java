package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

// NTM's client as it is told of animations: the name changes at once, the animation only when the gun has one
class PlayingNameTest {
    private final PlayingName names = new PlayingName();
    private Object playing;
    private String ntm;

    private void told(String cue, boolean has) {
        names.started(cue, playing);
        ntm = cue;
        if (has) playing = new Object();
    }

    private String name() {
        return names.of(playing, ntm);
    }

    @Test
    void aReloadGoesOnUnderItsNameWhenTheGunHasNoEnd() {
        told("RELOAD", true);
        assertEquals("RELOAD", name());
        told("RELOAD_END", false);
        assertEquals("RELOAD", name());
        told("JAMMED", false);
        assertEquals("RELOAD", name());
    }

    @Test
    void nobodyAskedBetweenTheTwo() {
        told("RELOAD", true);
        told("RELOAD_END", false);
        assertEquals("RELOAD", name());
    }

    @Test
    void anEndOfItsOwnAndTheShotAfterIt() {
        told("RELOAD", true);
        told("RELOAD_CYCLE", true);
        assertEquals("RELOAD_CYCLE", name());
        told("RELOAD_END", true);
        assertEquals("RELOAD_END", name());
        told("CYCLE", true);
        assertEquals("CYCLE", name());
        told("CYCLE", true);
        assertEquals("CYCLE", name());
    }

    @Test
    void theNextAnimationAfterOneTheGunLacks() {
        told("RELOAD", true);
        told("RELOAD_END", false);
        playing = null; // played out
        assertEquals("RELOAD_END", name(), "none plays: NTM's word");
        told("INSPECT", true);
        assertEquals("INSPECT", name());
    }

    @Test
    void anAnimationItWasNotToldOfHasNtmsName() {
        playing = new Object();
        ntm = "EQUIP";
        assertEquals("EQUIP", name());
    }
}
