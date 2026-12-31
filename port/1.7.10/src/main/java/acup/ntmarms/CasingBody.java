package acup.ntmarms;

import com.hbm.particle.SpentCasing;

/** NTM's spent casing with MixinCasingDraw on it. */
public interface CasingBody {
    SpentCasing ntmarms$config();

    /** its body is the mod's in the frame of that number (drawn already, or not to be seen): NTM does not draw it */
    void ntmarms$taken(long frame);
}
