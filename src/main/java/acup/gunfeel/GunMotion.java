package acup.gunfeel;

import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.anim.BusAnimationKeyframe.IType;

/** A bus of our own animation, key after key: NTM NEXT 1.0.5 has other names for the steps than Decentralized Edition. */
public final class GunMotion {
    private final AnimationSequence sequence = new AnimationSequence();

    /** there at once */
    public GunMotion set(double x, double y, double z) {
        return to(x, y, z, 0);
    }

    public GunMotion to(double x, double y, double z, int ms) {
        return to(x, y, z, ms, IType.LINEAR);
    }

    public GunMotion to(double x, double y, double z, int ms, IType ease) {
        //? if >=26 {
        sequence.to(x, y, z, ms, ease);
        //?} else {
        /*sequence.addPos(x, y, z, ms, ease);
        *///?}
        return this;
    }

    /** stays where it is */
    public GunMotion hold(int ms) {
        //? if >=26 {
        sequence.stay(ms);
        //?} else {
        /*sequence.hold(ms);
        *///?}
        return this;
    }

    public AnimationSequence bus() {
        return sequence;
    }
}
