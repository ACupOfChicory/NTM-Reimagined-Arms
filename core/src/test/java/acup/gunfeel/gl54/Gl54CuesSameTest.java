package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

// 26.2's GL-54 decisions as they were (main b297018, word for word on stand-ins of NTM's animation cue and gun state):
// Gl54Orchestra's flash, case and reload sound at a tick of the animation and the case's place hip-fired or aimed,
// Gl54Gun.reloadFrac's phase, GrenadeMagazine's HUD line, the wheel's choice and the server's check of its contents;
// against core's Gl54Casing.cues and eyeOffset(aiming), Gl54Hud.phase, GunMag.hudText and swapsFor, MagLogic.selectable.
class Gl54CuesSameTest {
    enum GunAnimation { RELOAD, RELOAD_END, CYCLE, CYCLE_DRY, EQUIP, INSPECT, JAMMED }

    enum GunState { IDLE, RELOADING, DRAWING, COOLDOWN, JAMMED }

    static final class Old {
        static final double[] HIP_ORIGIN = {1.625, -1.76, -0.72}, HIP_SCALE = {0.5, 0.5, 0.5};
        static final double[] AIM_ORIGIN = {1.125, -0.7496, 0.0}, AIM_SCALE = {0.5, 0.3451, 0.3451};

        // the orchestra's calls in order: F flash, E case, R reload sound
        static String orchestra(GunAnimation type, int timer, Gl54Casing casing) {
            StringBuilder log = new StringBuilder();
            if (type == GunAnimation.CYCLE) {
                if (timer == 0) log.append('F');
                if (casing.present() && timer == casing.tick()) log.append('E');
            }
            if (type == GunAnimation.RELOAD && timer == 0) {
                log.append('R');
            }
            return log.toString();
        }

        static double[] at(Gl54Casing c, boolean aiming) {
            return c.eyeOffset(aiming ? AIM_ORIGIN : HIP_ORIGIN, aiming ? AIM_SCALE : HIP_SCALE);
        }

        static int phase(GunAnimation cue, GunState state) {
            return cue == GunAnimation.RELOAD && state == GunState.RELOADING ? Gl54Hud.PHASE_BEGIN
                    : cue == GunAnimation.RELOAD_END && state == GunState.DRAWING ? Gl54Hud.PHASE_END : Gl54Hud.PHASE_NONE;
        }

        static String hud(GunMag g, int capacity) {
            return g.mag().size() + (g.hasChamber() ? "+1" : "") + " / " + capacity;
        }

        static boolean swaps(GunMag g, List<String> contents) {
            return !g.mag().equals(contents);
        }

        // the server's select: false where it returned before the gun's state was read
        static boolean selectable(List<String> contents) {
            return !(contents.isEmpty() || contents.size() > MagContents.CAPACITY);
        }
    }

    static String now(GunAnimation type, int timer, Gl54Casing casing) {
        int cues = Gl54Casing.cues(type == GunAnimation.CYCLE, type == GunAnimation.RELOAD, timer, casing.present(), casing.tick());
        StringBuilder log = new StringBuilder();
        if ((cues & Gl54Casing.CUE_FLASH) != 0) log.append('F');
        if ((cues & Gl54Casing.CUE_EJECT) != 0) log.append('E');
        if ((cues & Gl54Casing.CUE_RELOAD) != 0) log.append('R');
        return log.toString();
    }

    static final class MagContents {
        static final int CAPACITY = MagLogic.CAPACITY;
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
                    for (int timer = -2; timer <= 15; timer++) {
                        String old = Old.orchestra(type, timer, c);
                        assertEquals(old, now(type, timer, c), type + " " + timer + " " + present + " " + tick);
                        if (!old.isEmpty()) asked++;
                    }
                for (boolean aiming : new boolean[] {false, true})
                    assertArrayEquals(Old.at(c, aiming), c.eyeOffset(aiming), 0.0, present + " " + tick + " " + aiming);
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

    @Test
    void magazineAsBefore() {
        SplittableRandom r = new SplittableRandom(8);
        String[] keys = {"he", "frag", "ap", "smoke", "inc"};
        for (int i = 0; i < 20_000; i++) {
            List<String> mag = rounds(r, keys, r.nextInt(0, 10)), want = rounds(r, keys, r.nextInt(0, 12));
            String chamber = r.nextInt(3) == 0 ? "" : keys[r.nextInt(keys.length)];
            GunMag g = new GunMag(mag, chamber, List.of(), r.nextBoolean(), r.nextBoolean());
            int cap = r.nextInt(0, 12);
            assertEquals(Old.hud(g, cap), g.hudText(cap));
            List<String> contents = r.nextInt(4) == 0 ? List.copyOf(mag) : want;
            assertEquals(Old.swaps(g, contents), g.swapsFor(contents));
            assertEquals(Old.selectable(contents), MagLogic.selectable(contents), contents.toString());
        }
    }

    static List<String> rounds(SplittableRandom r, String[] keys, int n) {
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(keys[r.nextInt(keys.length)]);
        return out;
    }
}
