package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.hbm.items.weapon.sedna.GunBaseNTItem.GunState;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

// Gl54Gun.reloading against the copy of e9f4c44's reloadFrac (no less than 0 for a reload), on every cue and gun state NTM has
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
            assertEquals(old(cue, t, state, e) >= 0F, Gl54Gun.reloading(cue, t, state, e), cue + " " + state + " " + t + " " + e);
        assertEquals(28, Gl54Gun.RELOAD_BEGIN);
        assertEquals(12, Gl54Gun.RELOAD_END);
        assertEquals(10, Gl54Gun.RELOAD_EMPTY_POST);
    }
}
