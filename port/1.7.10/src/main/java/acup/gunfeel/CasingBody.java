package acup.gunfeel;

import com.hbm.particle.SpentCasing;

/** NTM's spent casing with MixinCasingDraw on it. */
public interface CasingBody {
    SpentCasing gunfeel$config();

    /** its body is the mod's in the frame of that number (drawn already, or not to be seen): NTM does not draw it */
    void gunfeel$taken(long frame);
}
