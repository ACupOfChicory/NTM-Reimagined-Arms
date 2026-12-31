package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.anim.BusAnimationKeyframe;
import com.hbm.render.anim.BusAnimationKeyframe.EType;
import com.hbm.render.anim.BusAnimationKeyframe.IType;

// NTM NEXT's bus made anew of shorter keys (PacedAnimation): the same motion, only sooner.
class PacedClipTest {
    private static final float PACE = 0.5F;

    @SuppressWarnings("unchecked")
    private static AnimationSequence faster(AnimationSequence bus, float pace) throws Exception {
        // as the mod reads them (AnimationSequenceAccess): the field has to be there under this name
        var keys = AnimationSequence.class.getDeclaredField("keys");
        keys.setAccessible(true);
        return PacedAnimation.faster((ArrayList<BusAnimationKeyframe>[]) keys.get(bus), pace);
    }

    private static void sameMotion(AnimationSequence ntm) throws Exception {
        AnimationSequence fast = faster(ntm, PACE);
        assertEquals(ntm.getDuration() * PACE, fast.getDuration(), 1e-6);
        double least = Double.MAX_VALUE, most = -Double.MAX_VALUE;
        for (int t = 0; t <= ntm.getDuration() + 100; t += 2) for (int channel = 0; channel < 9; channel++) {
            double was = ntm.getValue(channel, t);
            assertEquals(was, fast.getValue(channel, Math.round(t * PACE)), 1e-6, "channel " + channel + " at " + t);
            if (channel == 2) {
                least = Math.min(least, was);
                most = Math.max(most, was);
            }
        }
        assertTrue(most - least > 0.5, "nothing moved");
    }

    @Test
    void straightAndRoundedKeys() throws Exception {
        sameMotion(new AnimationSequence().to(0, 0, 0, 200).to(0, 0.5, -1, 100, IType.SIN_DOWN).stay(50).to(0, 0, 0, 150, IType.SIN_FULL)
                .key(3, new BusAnimationKeyframe(30, 300)).key(7, new BusAnimationKeyframe(2, 100)));
    }

    // a curve's handles stand at times of the clip, not of the key
    @Test
    void curvesKeepTheirShape() throws Exception {
        BusAnimationKeyframe a = new BusAnimationKeyframe(0, 100, IType.BEZIER), b = new BusAnimationKeyframe(2, 200, IType.BACK, EType.EASE_OUT),
                c = new BusAnimationKeyframe(-1, 200, IType.LINEAR);
        a.rightX = 160;
        a.rightY = 0.5;
        b.leftX = 220;
        b.leftY = 2.5;
        b.back = 1.7;
        sameMotion(new AnimationSequence().key(2, a).key(2, b).key(2, c));
    }

    @Test
    void manyShortKeysEndWithTheOthers() throws Exception {
        AnimationSequence ntm = new AnimationSequence();
        for (int i = 0; i < 33; i++) ntm.key(2, new BusAnimationKeyframe(i, 15));
        assertEquals(Math.round(33 * 15 * 0.7F), faster(ntm, 0.7F).getDuration());
    }
}
