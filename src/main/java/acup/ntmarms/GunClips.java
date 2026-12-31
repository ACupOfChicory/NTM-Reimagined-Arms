package acup.ntmarms;

import com.hbm.render.anim.BusAnimation;
import com.hbm.render.anim.BusAnimationKeyframe.IType;

/**
 * The gun animations of our own. Every bus must be one NTM's drawing of that gun knows: from 1.0.5 on it refuses a clip
 * with any other as the animation starts (GunClips26Test).
 */
public final class GunClips {
    private GunClips() {
    }

    /** The G3's inspection with the magazine thrown up at {@code r} ms (MagazineInspect): put over NTM's own. */
    public static BusAnimation magazineInspect(BusAnimation ntm, int r) {
        int pull = (r - MagazineInspect.PREPARE) / 2;
        return ntm
                .addBus("MAG", new GunMotion().hold(MagazineInspect.PREPARE)
                        .to(0, -1, 0, pull)
                        .to(2, -1, 0, r - MagazineInspect.PREPARE - pull)
                        .to(2, 8, 0, 350, IType.SIN_DOWN)
                        .to(2, -1, 0, 350, IType.SIN_UP)
                        .to(2, -1, 0, 50).hold(100)
                        .to(0, -1, 0, 150, IType.SIN_FULL)
                        .to(0, 0, 0, 150, IType.SIN_UP).hold(200).bus())
                .addBus("SPEEN", new GunMotion().hold(r).to(0, 360, 360, 700).bus())
                .addBus("LIFT", new GunMotion().hold(r + 1150)
                        .to(-2, 0, 0, 100, IType.SIN_DOWN).to(0, 0, 0, 100, IType.SIN_FULL).bus());
    }

    // Sexy / Heretic inspect: the bottle waits below the screen while the left hand lets go of the gun and
    // drops, then comes up as NTM has it; the gulps and the effects come as much later
    // NTM's bottle starts and ends at y -8, a little of it still on screen: 3 lower here; at the end the
    // animation waits while the hand goes back to the gun after the bottle is gone
    public static final int SEXY_BOTTLE_WAIT_MS = 250;
    private static final int SEXY_HAND_BACK_MS = 250;

    public static BusAnimation bottleInspect() {
        int w = SEXY_BOTTLE_WAIT_MS;
        return new BusAnimation()
                .addBus("BOTTLE", new GunMotion()
                        .set(8.0, -11.0, -2.0)
                        .hold(w)
                        .to(6.0, -4.0, -2.0, 500, IType.SIN_DOWN)
                        .to(3.0, -3.0, -5.0, 500, IType.SIN_FULL)
                        .to(3.0, -2.0, -5.0, 1000)
                        .to(4.0, -6.0, -2.0, 750, IType.SIN_FULL)
                        .to(6.0, -11.0, -2.0, 500, IType.SIN_UP)
                        .hold(SEXY_HAND_BACK_MS).bus())
                .addBus("SIP", new GunMotion()
                        .set(25.0, 0.0, 0.0)
                        .hold(500 + w)
                        .to(-90.0, 0.0, 0.0, 500, IType.SIN_FULL)
                        .to(-110.0, 0.0, 0.0, 1000)
                        .to(25.0, 0.0, 0.0, 750, IType.SIN_FULL).bus());
    }

    // Target Pistol: NTM draws the slide back at 250 ms, while the hand is on its way to the magazine, and holds it there by
    // itself. Here the hand that has brought the magazine draws it, at 1400, and lets go as NTM's closing sound plays, at 1500,
    // when the round goes in (its BULLET bus). The length, the sounds and the moment the gun is loaded are NTM's.
    public static final int STAR_F_SLIDE_MS = 1400;

    public static BusAnimation starFReload(BusAnimation ntm) {
        return ntm.addBus("SLIDE", new GunMotion().hold(STAR_F_SLIDE_MS).to(0, 0, -1, 90, IType.SIN_FULL).hold(10).to(0, 0, 0, 75, IType.SIN_UP).bus());
    }
}
