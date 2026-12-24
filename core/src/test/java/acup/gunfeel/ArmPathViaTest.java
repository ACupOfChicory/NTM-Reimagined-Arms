package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

// Path keys passed through without stopping ("*"): a path without them gives the very numbers it gave before they
// existed; through one the hand goes at one speed, on both sides of it, and is on its point at its time.
class ArmPathViaTest {
    // ArmTimeline.pathState's arithmetic as it was before the passed keys
    private static float[] before(List<ArmRig.PathKey> k, float t, ArmTimeline.KeyPoint point) {
        ArmRig.PathKey a = k.get(0), b = a;
        float u = 0F;
        if (t >= k.get(k.size() - 1).ms()) a = b = k.get(k.size() - 1);
        else if (t > a.ms()) {
            for (int j = 1; j < k.size(); j++) {
                if (t < k.get(j).ms()) {
                    a = k.get(j - 1);
                    b = k.get(j);
                    u = (t - a.ms()) / Math.max(b.ms() - a.ms(), 1F);
                    break;
                }
            }
        }
        float s = u * u * (3F - 2F * u);
        float[] pa = point.of(a), pb = point.of(b);
        if (pa == null && pb == null) return null;
        if (pa == null) return new float[] {s, pb[0], pb[1], pb[2], pb[3], pb[4], pb[5], pb[6] * s, pb[7] * s, pb[8] * s, pb[9] * s, pb[10] * s, pb[11], pb[12], pb[13]};
        if (pb == null) return new float[] {1F - s, pa[0], pa[1], pa[2], pa[3], pa[4], pa[5], pa[6] * (1F - s), pa[7] * (1F - s), pa[8] * (1F - s), pa[9] * (1F - s), pa[10] * (1F - s), pa[11], pa[12], pa[13]};
        float[] out = new float[15];
        out[0] = 1F;
        for (int j = 0; j < 14; j++) out[j + 1] = pa[j] + (pb[j] - pa[j]) * s;
        return out;
    }

    // a key's numbers with the parts moving: they depend on the key and on the time
    private static float[] moving(ArmRig.PathKey key, float t) {
        if (key.part() == null) return null;
        var r = new Random(key.part().hashCode() * 31L + Arrays.hashCode(key.at()));
        float[] out = new float[14];
        for (int j = 0; j < 14; j++) out[j] = (r.nextFloat() - .5F) * 6F + (float) Math.sin(t / 300F + r.nextFloat() * 6F);
        out[9] = key.contact() > 0 ? 1F : 0F;
        return out;
    }

    @Test
    void everyPathOfTheJarGivesTheNumbersItGave() throws Exception {
        var p = ArmReplayTest.jar();
        int paths = 0;
        for (String name : p.stringPropertyNames()) {
            if (!name.endsWith(".armLeftPath") && !name.endsWith(".armRightPath")) continue;
            String times = p.getProperty(name.substring(0, name.lastIndexOf('.')) + ".armPathTimes", "");
            for (var e : ArmRig.pathKeys(p.getProperty(name), times).entrySet()) {
                // the paths written since with a passed key have no "before"
                if (e.getValue().stream().anyMatch(ArmRig.PathKey::via)) continue;
                paths++;
                float end = e.getValue().getLast().ms() + 50F;
                for (float t = -20F; t <= end; t += 3.7F) {
                    float at = t;
                    ArmTimeline.KeyPoint point = key -> moving(key, at);
                    assertArrayEquals(before(e.getValue(), t, point), ArmTimeline.along(e.getValue(), t, point), 0F, name + " " + e.getKey() + " t=" + t);
                }
            }
        }
        assertTrue(paths > 20, "paths " + paths);
    }

    private static final float[] GRIP = {.4F, -1.1F, 2.3F};

    // the hand's point as ArmPoses takes it: from the grip to the path's point by the path's weight
    private static float[] hand(List<ArmRig.PathKey> keys, float t) {
        float[] s = ArmTimeline.along(keys, t, key -> key.part() == null ? null
                : new float[] {key.at()[0], key.at()[1], key.at()[2], 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, 0});
        if (s == null) return GRIP;
        float[] out = new float[3];
        for (int j = 0; j < 3; j++) out[j] = GRIP[j] + (s[j + 1] - GRIP[j]) * s[0];
        return out;
    }

    private static float[] speed(List<ArmRig.PathKey> keys, float from, float to) {
        float[] a = hand(keys, from), b = hand(keys, to), out = new float[3];
        for (int j = 0; j < 3; j++) out[j] = (b[j] - a[j]) / (to - from);
        return out;
    }

    private static float length(float[] v) {
        return (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    private static List<ArmRig.PathKey> keys(String s) {
        return ArmRig.pathKeys("RELOAD " + s, "").get("RELOAD");
    }

    @Test
    void theHandGoesThroughAPassedKeyAtOneSpeed() {
        // between two parts, next to the grip on either side and on both, and two passed keys in a row
        for (String s : List.of("0:Gun@0,0,0 300:Gun@2,1,0* 500:Gun@2,4,1", "0:grip 250:Gun@-2,-1,0* 400:Gun@-3,3,1 700:grip",
                "0:Gun@1,0,0 200:Gun@3,3,0* 600:grip", "0:grip 150:Gun@-2,0,1* 300:Gun@-2,3,2* 700:Gun@0,5,5")) {
            var keys = keys(s);
            for (int i = 1; i < keys.size() - 1; i++) {
                var k = keys.get(i);
                float[] in = speed(keys, k.ms() - 1F, k.ms()), out = speed(keys, k.ms(), k.ms() + 1F);
                float jump = length(new float[] {out[0] - in[0], out[1] - in[1], out[2] - in[2]});
                if (k.via()) {
                    assertArrayEquals(k.at(), hand(keys, k.ms()), 1e-4F, s + " key " + i);
                    assertTrue(length(out) > .004F, s + " key " + i + " stops: " + length(out));
                    assertTrue(jump < .15F * length(out), s + " key " + i + " kink " + jump + " of " + length(out));
                } else assertTrue(length(out) < 5e-4F, s + " key " + i + " does not stop: " + length(out));
            }
            // nowhere does it jump: no 1 ms step much longer than the ones beside it
            for (float t = 1F; t < keys.getLast().ms() + 20F; t++) {
                float jump = Math.abs(length(speed(keys, t, t + 1F)) - length(speed(keys, t - 1F, t)));
                assertTrue(jump < 2e-3F, s + " t=" + t + " speed jumps by " + jump);
            }
        }
    }

    // the editor's button marks the key and takes the mark off, and the game reads it
    @Test
    void theEditorsButtonMarksTheKey() {
        var opened = Grips.snapshot();
        String gun = "gunfeel:via_probe";
        try {
            var e = new ArmEditor(gun, ArmClips.clips(List.of("RELOAD")));
            e.page = ArmEditor.Page.KEY;
            e.keyView = ArmEditor.KeyView.WHERE;
            e.hand = 1;
            e.track = ArmEditor.Track.PATH;
            assertTrue(e.press("key.add"));
            assertNull(e.action("key.via"), "the grip is a stop");
            while (e.keysOf(ArmEditor.Track.PATH).pathEntry(e.keysOf(ArmEditor.Track.PATH).keys().getFirst()).grip()) assertTrue(e.press("key.part.next"));
            for (boolean via : new boolean[] {true, false}) {
                assertTrue(e.press("key.via"));
                Config.select(gun);
                assertEquals(via, ArmRig.pathKeys(Config.armLeftPath, "").get("RELOAD").getFirst().via(), Config.armLeftPath);
            }
        } finally {
            Grips.restoreUnsaved(opened);
            Config.select(null);
        }
    }

    // a hand holding a still part does not stir, whatever is passed before and after
    @Test
    void aHandOnAStillPartStaysStill() {
        var keys = keys("0:grip 200:Gun@3,3,0* 400:Gun@1,2,3 800:Gun@1,2,3 1000:Gun@-1,0,3* 1300:grip");
        for (float t = 400F; t <= 800F; t += 5F) assertArrayEquals(new float[] {1, 2, 3}, hand(keys, t), 1e-5F, "t=" + t);
    }

    @Test
    void thePathsEndsAreStops() {
        var marked = keys("100:Gun@0,0,0* 300:Gun@2,1,0*");
        var plain = keys("100:Gun@0,0,0 300:Gun@2,1,0");
        for (float t = 50F; t < 350F; t += 5F) assertArrayEquals(hand(plain, t), hand(marked, t), 0F, "t=" + t);
    }

    @Test
    void theMarkIsReadAndWritten() {
        String s = "RELOAD 0:grip 150:Gun#last!3@1,2,3/0,1,0>~0.5,0,0^20* 300:Gun@1,2,3* 400:Gun@1,2,3";
        assertEquals(List.of(false, true, true, false), ArmRig.pathKeys(s, "").get("RELOAD").stream().map(ArmRig.PathKey::via).toList());
        var doc = ArmRig.path(s);
        assertEquals(s, doc.write());
        var e = doc.forAnimation("RELOAD").entries.get(1);
        assertEquals(20F, e.roll);
        e.roll = 30F;
        assertEquals("150:Gun#last!3@1,2,3/0,1,0>~0.5,0,0^30*", e.text());
        e.via = false;
        assertEquals("150:Gun#last!3@1,2,3/0,1,0>~0.5,0,0^30", e.text());
    }
}
