package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

// 26.2's GL-54 decisions as they were (main b297018, word for word on stand-ins of NTM's animation cue and gun state):
// Gl54Orchestra's flash and case at a tick of the animation and the case's place hip-fired or aimed,
// Gl54Gun.reloadFrac's phase;
// against core's Gl54Casing.cues, Gl54Hud.phase.
// The one sound the reload began with is three now (Gl54Reload): their ticks are written out here.
class Gl54CuesSameTest {
    enum GunAnimation { RELOAD, RELOAD_END, CYCLE, CYCLE_DRY, EQUIP, INSPECT, JAMMED }

    enum GunState { IDLE, RELOADING, DRAWING, COOLDOWN, JAMMED }

    static final class Old {
        // the orchestra's calls in order: F flash, E case; the reload's sounds: O magazine out, I in, H handle
        static String orchestra(GunAnimation type, boolean wasEmpty, int timer, Gl54Casing casing) {
            StringBuilder log = new StringBuilder();
            if (type == GunAnimation.CYCLE) {
                if (timer == 0) log.append('F');
                if (casing.present() && timer == casing.tick()) log.append('E');
            }
            if (type == GunAnimation.RELOAD && timer == 5) log.append('O');
            if (type == GunAnimation.RELOAD && timer == 21) log.append('I');
            if ((type == GunAnimation.RELOAD_END || type == GunAnimation.JAMMED) && wasEmpty && timer == 8) log.append('H');
            return log.toString();
        }

        static int phase(GunAnimation cue, GunState state) {
            return cue == GunAnimation.RELOAD && state == GunState.RELOADING ? Gl54Hud.PHASE_BEGIN
                    : cue == GunAnimation.RELOAD_END && state == GunState.DRAWING ? Gl54Hud.PHASE_END : Gl54Hud.PHASE_NONE;
        }
    }

    static String now(GunAnimation type, boolean wasEmpty, int timer, Gl54Casing casing) {
        boolean end = type == GunAnimation.RELOAD_END || type == GunAnimation.JAMMED;
        int cues = Gl54Casing.cues(type == GunAnimation.CYCLE, type == GunAnimation.RELOAD, end && wasEmpty, timer, casing.present(), casing.tick());
        StringBuilder log = new StringBuilder();
        if ((cues & Gl54Casing.CUE_FLASH) != 0) log.append('F');
        if ((cues & Gl54Casing.CUE_EJECT) != 0) log.append('E');
        if ((cues & Gl54Casing.CUE_MAG_OUT) != 0) log.append('O');
        if ((cues & Gl54Casing.CUE_MAG_IN) != 0) log.append('I');
        if ((cues & Gl54Casing.CUE_HANDLE) != 0) log.append('H');
        return log.toString();
    }

    static Gl54Casing casing(boolean present, int tick, SplittableRandom r) {
        double[] v = new double[15];
        for (int i = 0; i < v.length; i++) v[i] = r.nextDouble(-2, 2);
        return new Gl54Casing(present, tick, v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], v[13], v[14],
                (float) r.nextDouble(-90, 90), (float) r.nextDouble(-90, 90));
    }

    @Test
    void orchestraAsBefore() {
        SplittableRandom r = new SplittableRandom(54);
        int asked = 0;
        for (boolean present : new boolean[] {false, true})
            for (int tick = -1; tick <= 12; tick++) {
                Gl54Casing c = casing(present, tick, r);
                for (GunAnimation type : GunAnimation.values())
                    for (boolean wasEmpty : new boolean[] {false, true})
                        for (int timer = -2; timer <= 30; timer++) {
                            String old = Old.orchestra(type, wasEmpty, timer, c);
                            assertEquals(old, now(type, wasEmpty, timer, c), type + " " + wasEmpty + " " + timer + " " + present + " " + tick);
                            if (!old.isEmpty()) asked++;
                        }
            }
        assertEquals(true, asked > 50, "" + asked);
    }

    @Test
    void phaseAsBefore() {
        for (GunAnimation cue : GunAnimation.values())
            for (GunState state : GunState.values())
                assertEquals(Old.phase(cue, state), Gl54Hud.phase(cue == GunAnimation.RELOAD, state == GunState.RELOADING,
                        cue == GunAnimation.RELOAD_END, state == GunState.DRAWING), cue + " " + state);
    }
}
