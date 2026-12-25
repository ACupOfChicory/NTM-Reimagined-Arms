package acup.gunfeel;

//? if >=26 {
import java.util.ArrayList;

import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.anim.BusAnimationKeyframe;

import acup.gunfeel.mixin.AnimationSequenceAccess;
//?}
import com.hbm.render.anim.BusAnimation;

/** NTM's BusAnimation played faster (ShotPace, MixinPacedAnimation). */
public interface PacedAnimation {
    void gunfeel$pace(float pace);

    float gunfeel$pace();

    /** the share of NTM's time a bus of the animation takes */
    static float of(BusAnimation animation, String bus) {
        return ShotPace.bus(bus, of(animation));
    }

    static float of(BusAnimation animation) {
        return (Object) animation instanceof PacedAnimation paced ? paced.gunfeel$pace() : 1F;
    }

    /** The animation at this pace: DE makes one for every shot and it is changed itself, NTM NEXT's may be everyone's. */
    static BusAnimation at(BusAnimation animation, float pace) {
        if (!((Object) animation instanceof PacedAnimation)) return animation;
        //? if >=26 {
        BusAnimation out = new BusAnimation();
        animation.forEachBus((name, bus) -> out.addBus(name, faster(bus, ShotPace.bus(name, pace))));
        //?} else {
        /*BusAnimation out = animation;
        *///?}
        ((PacedAnimation) (Object) out).gunfeel$pace(pace);
        return out;
    }

    //? if >=26 {
    private static AnimationSequence faster(AnimationSequence bus, float pace) {
        if (pace == 1F) return bus;
        AnimationSequenceAccess ntm = (AnimationSequenceAccess) (Object) bus;
        return faster(ntm.gunfeel$keys(), pace).pivot(ntm.gunfeel$pivotX(), ntm.gunfeel$pivotY(), ntm.gunfeel$pivotZ());
    }

    static AnimationSequence faster(ArrayList<BusAnimationKeyframe>[] channels, float pace) {
        AnimationSequence out = new AnimationSequence();
        for (int channel = 0; channel < channels.length; channel++) {
            ArrayList<BusAnimationKeyframe> keys = channels[channel];
            if (keys == null) continue;
            int[] lengths = ShotPace.lengths(keys.stream().mapToInt(k -> k.authoredDuration).toArray(), pace);
            for (int i = 0; i < lengths.length; i++) out.key(channel, key(keys.get(i), lengths[i], pace));
        }
        return out;
    }

    private static BusAnimationKeyframe key(BusAnimationKeyframe ntm, int length, float pace) {
        BusAnimationKeyframe k = new BusAnimationKeyframe(ntm.value, length, ntm.interpolationType, ntm.easingType);
        // a curve's handles stand at times of the animation
        k.leftX = ntm.leftX * pace;
        k.leftY = ntm.leftY;
        k.leftType = ntm.leftType;
        k.rightX = ntm.rightX * pace;
        k.rightY = ntm.rightY;
        k.rightType = ntm.rightType;
        k.amplitude = ntm.amplitude;
        k.period = ntm.period * pace;
        k.back = ntm.back;
        return k;
    }
    //?}
}
