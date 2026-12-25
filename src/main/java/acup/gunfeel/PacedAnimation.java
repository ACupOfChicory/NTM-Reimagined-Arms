package acup.gunfeel;

import com.hbm.render.anim.BusAnimation;

/** NTM's BusAnimation played faster (ShotPace, MixinPacedAnimation). */
public interface PacedAnimation {
    void gunfeel$pace(float pace);

    float gunfeel$pace();

    /** the share of NTM's time a bus of the animation takes; the kick's own is left alone, as the shot is as strong */
    static float of(BusAnimation animation, String bus) {
        return "RECOIL".equals(bus) ? 1F : of(animation);
    }

    static float of(BusAnimation animation) {
        return (Object) animation instanceof PacedAnimation paced ? paced.gunfeel$pace() : 1F;
    }
}
