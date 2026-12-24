package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.BusAnimationSequence;
import com.hbm.render.anim.HbmAnimations;

/** The gun's animation for core (GunAnimState): NTM's relevant animation in slot 0, the arm editor's preview time. */
public final class NtmAnimState implements GunAnimState {
    private static final PlayingName NAME = new PlayingName();

    @Override
    public boolean playing() {
        return HbmAnimations.getRelevantAnim(0) != null;
    }

    @Override
    public @Nullable String type() {
        GunAnimation type = HbmAnimations.getGunAnimation(0);
        String ntm = type == null ? null : type.name();
        return previewing() ? ntm : NAME.of(HbmAnimations.getRelevantAnim(0), ntm);
    }

    // NTM is about to start an animation of the gun in the hand (MixinHbmAnimations)
    public static void started(@Nullable GunAnimation type) {
        NAME.started(type == null ? null : type.name(), HbmAnimations.getRelevantAnim(0));
    }

    @Override
    public float millis() {
        if (Wiring.checks().armPreview()) return Wiring.checks().armPreviewMillis();
        HbmAnimations.Animation anim = HbmAnimations.getRelevantAnim(0);
        if (anim == null) return 0F;
        // in the time of NTM's own animation, which the hands' keys are written in
        return (com.hbm.util.GameTime.now() - anim.startMillis) / PacedAnimation.of(anim.animation);
    }

    @Override
    public long startMillis() {
        HbmAnimations.Animation anim = HbmAnimations.getRelevantAnim(0);
        return anim == null ? 0L : anim.startMillis;
    }

    @Override
    public long now() {
        return com.hbm.util.GameTime.now();
    }

    @Override
    public boolean previewing() {
        return Wiring.checks().armPreview();
    }

    @Override
    public boolean hasBus(String bus) {
        return seq(bus) != null;
    }

    @Override
    public int busTime(String bus) {
        BusAnimationSequence seq = seq(bus);
        return seq == null ? 0 : Math.round(seq.getTotalTime() / pace(bus));
    }

    @Override
    public double @Nullable [] busAt(String bus, int ms) {
        BusAnimationSequence seq = seq(bus);
        return seq == null ? null : seq.getTransformation(Math.round(ms * pace(bus)));
    }

    @Override
    public double @Nullable [] busNow(String bus) {
        return HbmAnimations.getRelevantTransformation(bus);
    }

    private static float pace(String bus) {
        HbmAnimations.Animation anim = HbmAnimations.getRelevantAnim(0);
        return anim == null ? 1F : PacedAnimation.of(anim.animation, bus);
    }

    private static @Nullable BusAnimationSequence seq(String bus) {
        HbmAnimations.Animation anim = HbmAnimations.getRelevantAnim(0);
        return anim == null ? null : anim.animation.getBus(bus);
    }
}
