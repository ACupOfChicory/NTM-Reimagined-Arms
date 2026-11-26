package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

// G1: Gl54Gun.reloadFrac (now Gl54Hud.reloadFrac in core after the phase) against the copy of e9f4c44's, on every cue and
// gun state NTM has, bit for bit
class Gl54GunFacadeTest {
    static float old(GunAnimation cue, int ticks, GunState state, boolean wasEmpty) {
        int total = 28 + 12 + (wasEmpty ? 10 : 0);
        float t;
        if (cue == GunAnimation.RELOAD && state == GunState.RELOADING) t = ticks;
        else if (cue == GunAnimation.RELOAD_END && state == GunState.DRAWING) t = 28 + ticks;
        else return -1F;
        return Math.min(Math.max(t / total, 0F), 1F) >= 1F ? -1F : Math.max(t / total, 0F);
    }

    @Test
    void everyCueAndStateAsBefore() {
        GunAnimation[] cues = GunAnimation.values();
        GunAnimation[] withNull = java.util.Arrays.copyOf(cues, cues.length + 1);
        GunState[] states = GunState.values();
        GunState[] statesNull = java.util.Arrays.copyOf(states, states.length + 1);
        for (GunAnimation cue : withNull) for (GunState state : statesNull) for (int t = -60; t <= 120; t++) for (boolean e : new boolean[] {false, true})
            assertEquals(Float.floatToRawIntBits(old(cue, t, state, e)), Float.floatToRawIntBits(Gl54Gun.reloadFrac(cue, t, state, e)),
                    cue + " " + state + " " + t + " " + e);
        assertEquals(28, Gl54Gun.RELOAD_BEGIN);
        assertEquals(12, Gl54Gun.RELOAD_END);
        assertEquals(10, Gl54Gun.RELOAD_EMPTY_POST);
    }
}
